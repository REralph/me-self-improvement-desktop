package com.example.a2desktop.link

import com.example.a2desktop.diag.AppLog
import java.io.BufferedInputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Listens for the phone's PUSH (2026-12-07) on TCP port [LINK_PUSH_PORT]: the way the link still works when this PC cannot open a connection to the phone — a VPN running on the PC blocks the
 * PC's own connections to the home network (Windows answers "permission denied" at once), although the phone's UDP "I'm here" (see [HelloListener]) still arrives, and a connection the phone opens is expected to.
 * The phone then connects here instead: it hands over its data ([LinkPush.snapshot]) and what became of the changes it was given the time before, and is answered with the changes made on this
 * PC that are waiting for it ([LinkPushReply]). What to do with a push is [onPush]'s business ([LinkController.acceptPush]); this class only decides whether a request counts.
 *
 * It is a deliberately tiny HTTP/1.1 server, like the phone's own (the two files hold the same rules, mirrored): `GET /v1/ping` (no key; says which pairing key this PC holds, as a one-way
 * fingerprint, so the phone can tell its own PC from another and never sends a wrong key to a stranger) and `POST /v1/push` (signed and encrypted like every request of the link, see
 * [LinkCrypto]). Defence on top of the pairing key: a connection from outside the home network is dropped without an answer; a request must be fresh (within
 * [LinkCrypto.MAX_CLOCK_SKEW_MILLIS]), signed with this PC's key and use a never-seen nonce — and that is checked BEFORE the body is read, so a stranger never gets a large body accepted; a burst of
 * wrong requests locks the endpoint for a minute; a few connections at a time, each with a deadline. The sender's address is never written to the log. If the port is taken (a second copy of
 * ME) there is simply no listening here and the link works as it did before.
 */
class PushListener(
    /** The keys derived from this PC's pairing key, or null while there is no pairing. */
    private val keys: () -> LinkCrypto.Keys?,
    /** Called, off the window's thread, with a push that has passed every check and the address it came from; what it returns is the (encrypted) answer. */
    private val onPush: (push: LinkPush, from: String) -> LinkPushReply,
    private val port: Int = LINK_PUSH_PORT,
    private val clock: () -> Long = System::currentTimeMillis,
) : AutoCloseable {
    @Volatile private var server: ServerSocket? = null
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val seenNonces = LinkedHashMap<String, Long>()
    private var failureWindowStart = 0L
    private var failures = 0
    @Volatile private var lockedUntil = 0L
    private val workers = ThreadPoolExecutor(0, MAX_CONNECTIONS, 30, TimeUnit.SECONDS, SynchronousQueue()) { task -> Thread(task, "mimi-push").apply { isDaemon = true } }

    /** Starts listening; returns the port bound, or null if it could not be (the port is taken). */
    @Synchronized
    fun start(): Int? {
        server?.let { return it.localPort }
        val fresh = ServerSocket()
        val bound = try {
            fresh.also { it.bind(InetSocketAddress(port)) } // no SO_REUSEADDR: on Windows that would let another program share the port
        } catch (e: Exception) {
            runCatching { fresh.close() } // never leave a half-made socket behind
            AppLog.warn("link", "push listener could not start", "why" to (e::class.simpleName ?: "error"))
            return null
        }
        server = bound
        Thread({ acceptLoop(bound) }, "mimi-push-accept").apply { isDaemon = true }.start()
        AppLog.info("link", "push listener started")
        return bound.localPort
    }

    private fun acceptLoop(bound: ServerSocket) {
        while (!bound.isClosed) {
            val client = try {
                bound.accept()
            } catch (_: Exception) {
                if (bound.isClosed) return
                try { Thread.sleep(200) } catch (_: InterruptedException) { return } // never a busy loop on a repeating error
                continue
            }
            try {
                workers.execute { runCatching { serve(client) }; runCatching { client.close() } }
            } catch (_: RejectedExecutionException) {
                runCatching { client.close() } // all the places are taken: this one is turned away
            }
        }
    }

    /** One connection: reads one request, answers it, and is done. */
    internal fun serve(client: Socket) {
        client.soTimeout = READ_TIMEOUT_MILLIS
        val remote = client.inetAddress
        if (!isHomeNetwork(remote)) return // not on the home network: no answer at all
        val deadline = System.nanoTime() + CONNECTION_DEADLINE_NANOS

        val head = readHead(client, deadline) ?: return respond(client, 400, "Bad Request")
        val (method, path, headers) = head
        when (path) {
            "/v1/ping" -> {
                if (method != "GET") return respond(client, 405, "Method Not Allowed")
                // "kid" is a public fingerprint of the pairing key (see LinkCrypto.keyId), as on the phone: it lets the phone recognise its own PC without sending a wrong key to any other.
                val kid = keys()?.let(LinkCrypto::keyId)
                val reply = if (kid != null) """{"app":"mimi-pc","protocol":$LINK_PROTOCOL_VERSION,"kid":"$kid"}""" else """{"app":"mimi-pc","protocol":$LINK_PROTOCOL_VERSION}"""
                respond(client, 200, "OK", reply.toByteArray(), "application/json")
            }
            LINK_PUSH_PATH -> {
                if (method != "POST") return respond(client, 405, "Method Not Allowed")
                val auth = authenticate(client, method, path, headers) ?: return // answered already
                val body = readBody(client, headers, deadline) ?: return respond(client, 400, "Bad Request")
                val plain = try {
                    LinkCrypto.decryptRequest(auth.keys, method, path, auth.time, auth.nonce, body)
                } catch (_: Exception) {
                    // Signed with the right key but the body doesn't verify: damaged or tampered with.
                    return rejectUnauthorized(client, "the push data couldn't be verified")
                }
                val push = try {
                    json.decodeFromString<LinkPush>(String(plain, Charsets.UTF_8))
                } catch (_: Exception) {
                    return respond(client, 400, "Bad Request")
                }
                val reply = try {
                    onPush(push, remote.hostAddress ?: "unknown")
                } catch (e: Exception) {
                    CrashLog.record("Handling the phone's push failed", e)
                    return respond(client, 500, "Internal Server Error")
                }
                val sealed = LinkCrypto.encryptResponse(auth.keys, path, auth.nonce, json.encodeToString(reply).toByteArray())
                respond(client, 200, "OK", sealed, "application/octet-stream")
            }
            else -> respond(client, 404, "Not Found")
        }
    }

    private class Authenticated(val keys: LinkCrypto.Keys, val nonce: String, val time: Long)

    /** Checks the signed headers of a request. Answers 429/401 itself and returns null when the request must not go any further. */
    private fun authenticate(client: Socket, method: String, path: String, headers: Map<String, String>): Authenticated? {
        val now = clock()
        if (now < lockedUntil) {
            respond(client, 429, "Too Many Requests")
            return null
        }
        val k = keys()
        val time = headers["x-a2-time"]?.toLongOrNull()
        val nonce = headers["x-a2-nonce"]?.takeIf { it.length in 1..MAX_NONCE_CHARS }
        val signature = headers["x-a2-auth"]
        val reason = when {
            k == null || time == null || nonce == null || signature == null -> "missing or malformed credentials"
            abs(now - time) > LinkCrypto.MAX_CLOCK_SKEW_MILLIS -> "request too old or the clocks differ"
            !LinkCrypto.verify(k, method, path, time, nonce, signature) -> "wrong pairing key"
            !rememberNonce(nonce, now) -> "repeated request"
            else -> null
        }
        if (reason != null || k == null || nonce == null || time == null) {
            rejectUnauthorized(client, reason ?: "rejected")
            return null
        }
        return Authenticated(k, nonce, time)
    }

    private fun rejectUnauthorized(client: Socket, reason: String) {
        registerFailure(clock())
        AppLog.warn("link", "push rejected", "why" to reason)
        respond(client, 401, "Unauthorized")
    }

    @Synchronized
    private fun rememberNonce(nonce: String, now: Long): Boolean {
        val cutoff = now - 2 * LinkCrypto.MAX_CLOCK_SKEW_MILLIS
        seenNonces.entries.removeAll { it.value < cutoff }
        if (nonce in seenNonces) return false
        if (seenNonces.size >= MAX_NONCES) seenNonces.remove(seenNonces.keys.first())
        seenNonces[nonce] = now
        return true
    }

    @Synchronized
    private fun registerFailure(now: Long) {
        if (now - failureWindowStart > 60_000) {
            failureWindowStart = now
            failures = 0
        }
        if (++failures >= MAX_FAILURES_PER_MINUTE) lockedUntil = now + 60_000
    }

    private data class Head(val method: String, val path: String, val headers: Map<String, String>)

    private fun readHead(client: Socket, deadline: Long): Head? {
        val input = client.getInputStream()
        val head = StringBuilder()
        var last4 = 0
        while (head.length < MAX_HEAD_BYTES) {
            if (System.nanoTime() > deadline) return null
            val b = input.read()
            if (b < 0) return null
            head.append(b.toChar())
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break // \r\n\r\n
        }
        if (last4 != 0x0D0A0D0A) return null
        val lines = head.toString().split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: return null
        if (requestLine.size != 3) return null
        val headers = lines.drop(1).filter { ':' in it }.associate { line ->
            line.substringBefore(':').trim().lowercase() to line.substringAfter(':').trim()
        }
        return Head(requestLine[0], requestLine[1].substringBefore('?'), headers)
    }

    /** Exactly Content-Length bytes (within [MAX_BODY_BYTES]), or null. */
    private fun readBody(client: Socket, headers: Map<String, String>, deadline: Long): ByteArray? {
        val length = headers["content-length"]?.toIntOrNull()?.takeIf { it in 1..MAX_BODY_BYTES } ?: return null
        val input = BufferedInputStream(client.getInputStream(), 8192)
        val buffer = ByteArray(length)
        var read = 0
        while (read < length) {
            if (System.nanoTime() > deadline) return null
            val n = input.read(buffer, read, length - read)
            if (n < 0) return null
            read += n
        }
        return buffer
    }

    private fun respond(client: Socket, code: Int, reason: String, body: ByteArray = ByteArray(0), contentType: String = "text/plain") {
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        try {
            client.getOutputStream().apply {
                write(head.toByteArray())
                write(body)
                flush()
            }
        } catch (_: IOException) {
            // the phone went away before the answer arrived: nothing to do
        }
    }

    override fun close() {
        runCatching { server?.close() }
        server = null
        workers.shutdownNow()
    }

    companion object {
        private const val MAX_CONNECTIONS = 4
        private const val READ_TIMEOUT_MILLIS = 8_000
        private const val CONNECTION_DEADLINE_NANOS = 30_000_000_000L
        private const val MAX_HEAD_BYTES = 8192

        /** A snapshot is gzipped and sealed: tens of kilobytes. Eight megabytes is far more than any real one, and still a fixed bound. */
        private const val MAX_BODY_BYTES = 8 * 1024 * 1024
        private const val MAX_FAILURES_PER_MINUTE = 10
        private const val MAX_NONCE_CHARS = 64
        private const val MAX_NONCES = 4_000

        /** Private (192.168/16, 10/8, 172.16/12), link-local or loopback IPv4 — the home network. */
        fun isHomeNetwork(address: InetAddress): Boolean =
            address is Inet4Address && (address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress)
    }
}
