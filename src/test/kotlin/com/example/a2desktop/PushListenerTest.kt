package com.example.a2desktop

import com.example.a2desktop.data.sampleSnapshot
import com.example.a2desktop.link.LINK_PUSH_PATH
import com.example.a2desktop.link.LinkCrypto
import com.example.a2desktop.link.LinkPush
import com.example.a2desktop.link.LinkPushReply
import com.example.a2desktop.link.LinkPushResult
import com.example.a2desktop.link.LinkPushedChange
import com.example.a2desktop.link.PushListener
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The PC's door for the phone's push (PushListener): which requests count, and which are turned away. Over real sockets on this machine, with requests built by hand the way the phone builds
 * them (the phone's own code is run against this one in the interop test).
 */
class PushListenerTest {
    private val key = LinkCrypto.normalizePairingKey("ABCD-EFGH-JKLM-NPQR-STUV")!!
    private val keys = LinkCrypto.deriveKeys(key)
    private val otherKeys = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey("WXYZ-2345-6789-ABCD-EFGH")!!)
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private var now = 1_800_000_000_000L
    private val received = CopyOnWriteArrayList<Pair<LinkPush, String>>()
    private var reply = LinkPushReply(listOf(LinkPushedChange("c1", "/v1/event", """{"title":"Optician","dateEpochDay":20760}""")))
    private val listeners = mutableListOf<PushListener>()
    private val snapshot = sampleSnapshot(LocalDate.of(2026, 12, 7)).copy(deviceName = "Pushing Phone")

    @AfterTest fun closeAll() = listeners.forEach { it.close() }

    private fun listener(
        keys: LinkCrypto.Keys? = this.keys,
        onPush: (LinkPush, String) -> LinkPushReply = { push, from -> received += push to from; reply },
        port: Int = 0,
    ): Pair<PushListener, Int> {
        val l = PushListener(keys = { keys }, onPush = onPush, port = port, clock = { now }).also { listeners += it }
        return l to assertNotNull(l.start())
    }

    private class Http(val code: Int, val body: ByteArray)

    /** A plain HTTP/1.1 request over a socket, answered by whatever listens on [port]. */
    private fun http(port: Int, method: String, path: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, contentLength: Int? = body?.size): Http =
        Socket("127.0.0.1", port).use { s ->
            s.soTimeout = 10_000
            val head = StringBuilder("$method $path HTTP/1.1\r\nHost: test\r\n")
            headers.forEach { (name, value) -> head.append(name).append(": ").append(value).append("\r\n") }
            if (contentLength != null) head.append("Content-Length: ").append(contentLength).append("\r\n")
            head.append("Connection: close\r\n\r\n")
            s.getOutputStream().apply { write(head.toString().toByteArray()); body?.let { write(it) }; flush() }
            val all = s.getInputStream().readBytes()
            val text = String(all, Charsets.ISO_8859_1)
            val split = text.indexOf("\r\n\r\n")
            Http(text.substring(0, text.indexOf("\r\n")).split(' ')[1].toInt(), all.copyOfRange(split + 4, all.size))
        }

    private class Sent(val http: Http, val nonce: String)

    /** One push built the way the phone builds it; the arguments say how it is wrong, when it is. */
    private fun push(
        port: Int,
        content: LinkPush = LinkPush(snapshot),
        signedWith: LinkCrypto.Keys = keys,
        sealedWith: LinkCrypto.Keys = signedWith,
        time: Long = now,
        nonce: String = LinkCrypto.newNonce(),
        sealNonce: String = nonce,
        plain: ByteArray = json.encodeToString(content).toByteArray(),
        contentLength: Int? = null,
    ): Sent {
        val body = LinkCrypto.encryptRequest(sealedWith, "POST", LINK_PUSH_PATH, time, sealNonce, plain)
        val headers = mapOf("X-A2-Time" to "$time", "X-A2-Nonce" to nonce, "X-A2-Auth" to LinkCrypto.sign(signedWith, "POST", LINK_PUSH_PATH, time, nonce))
        return Sent(http(port, "POST", LINK_PUSH_PATH, headers, body, contentLength ?: body.size), nonce)
    }

    private fun Sent.readReply(): LinkPushReply =
        json.decodeFromString(String(LinkCrypto.decryptResponse(keys, LINK_PUSH_PATH, nonce, http.body), Charsets.UTF_8))

    // ---- a good push ----

    @Test fun aSignedAndSealedPushIsPassedOnAndAnsweredWithTheChangesWaiting() {
        val (_, port) = listener()
        val sent = push(port, LinkPush(snapshot, listOf(LinkPushResult("c0", true))))
        assertEquals(200, sent.http.code)
        assertEquals(reply, sent.readReply(), "the answer is sealed for this request and says what is waiting")
        val (got, from) = received.single()
        assertEquals("Pushing Phone", got.snapshot.deviceName)
        assertEquals(listOf(LinkPushResult("c0", true)), got.results)
        assertEquals("127.0.0.1", from)
    }

    @Test fun theAnswerCannotBeReadWithAnotherKeyOrPassedOffAsTheAnswerToAnotherRequest() {
        val (_, port) = listener()
        val sent = push(port)
        assertFailsWith { LinkCrypto.decryptResponse(otherKeys, LINK_PUSH_PATH, sent.nonce, sent.http.body) }
        assertFailsWith { LinkCrypto.decryptResponse(keys, LINK_PUSH_PATH, LinkCrypto.newNonce(), sent.http.body) }
    }

    private fun assertFailsWith(block: () -> Unit) {
        val failed = runCatching(block).isFailure
        assertTrue(failed, "should have been refused")
    }

    // ---- ping ----

    @Test fun aPingShowsAFingerprintOfTheKeyAndNothingElseAboutThePc() {
        val (_, port) = listener()
        val answer = http(port, "GET", "/v1/ping")
        assertEquals(200, answer.code)
        val text = String(answer.body)
        assertTrue("\"mimi-pc\"" in text && "\"kid\":\"${LinkCrypto.keyId(keys)}\"" in text, text)
        assertEquals(LinkCrypto.keyId(keys).length, 16)
        assertFalse(key in text, "the key is never in it")
    }

    @Test fun aPcWithNoPairingAnswersAPingWithoutAFingerprintAndRefusesEveryPush() {
        val (_, port) = listener(keys = null)
        val text = String(http(port, "GET", "/v1/ping").body)
        assertTrue("\"kid\"" !in text, text)
        assertEquals(401, push(port).http.code)
        assertTrue(received.isEmpty())
    }

    // ---- what is turned away ----

    @Test fun aPushSignedWithAnotherKeyIsRefusedAndNeverPassedOn() {
        val (_, port) = listener()
        assertEquals(401, push(port, signedWith = otherKeys).http.code)
        assertTrue(received.isEmpty())
    }

    @Test fun aPushThatIsTooOldOrFromTheFutureIsRefused() {
        val (_, port) = listener()
        assertEquals(401, push(port, time = now - LinkCrypto.MAX_CLOCK_SKEW_MILLIS - 1).http.code)
        assertEquals(401, push(port, time = now + LinkCrypto.MAX_CLOCK_SKEW_MILLIS + 1).http.code)
        assertEquals(200, push(port, time = now - LinkCrypto.MAX_CLOCK_SKEW_MILLIS + 1_000).http.code, "a little skew is fine")
        assertEquals(1, received.size)
    }

    @Test fun theSameRequestSentTwiceIsOnlyAnsweredOnce() {
        val (_, port) = listener()
        val nonce = LinkCrypto.newNonce()
        assertEquals(200, push(port, nonce = nonce).http.code)
        assertEquals(401, push(port, nonce = nonce).http.code, "a copy of it replayed by someone else does nothing")
        assertEquals(1, received.size)
    }

    @Test fun aRequestWithoutItsHeadersIsRefused() {
        val (_, port) = listener()
        assertEquals(401, http(port, "POST", LINK_PUSH_PATH, emptyMap(), ByteArray(64)).code)
        assertEquals(401, http(port, "POST", LINK_PUSH_PATH, mapOf("X-A2-Time" to "$now"), ByteArray(64)).code)
        assertEquals(401, http(port, "POST", LINK_PUSH_PATH, mapOf("X-A2-Time" to "soon", "X-A2-Nonce" to "n", "X-A2-Auth" to "zz"), ByteArray(64)).code)
        assertTrue(received.isEmpty())
    }

    @Test fun aBodySealedForAnotherRequestOrWithAnotherKeyIsRefusedEvenWithGoodHeaders() {
        val (_, port) = listener()
        assertEquals(401, push(port, sealNonce = LinkCrypto.newNonce()).http.code, "the body belongs to a different request")
        assertEquals(401, push(port, sealedWith = otherKeys).http.code, "the body was sealed with another key")
        assertTrue(received.isEmpty())
    }

    @Test fun aBodyThatIsNotAPushIsRefusedAsBadRequest() {
        val (_, port) = listener()
        assertEquals(400, push(port, plain = """{"hello":"world"}""".toByteArray()).http.code)
        assertEquals(400, push(port, plain = "not json at all".toByteArray()).http.code)
        assertTrue(received.isEmpty())
    }

    /** The headers of a properly signed push request (a fresh nonce each time). */
    private fun signedHeaders(): Map<String, String> {
        val nonce = LinkCrypto.newNonce()
        return mapOf("X-A2-Time" to "$now", "X-A2-Nonce" to nonce, "X-A2-Auth" to LinkCrypto.sign(keys, "POST", LINK_PUSH_PATH, now, nonce))
    }

    @Test fun aBodyOfTheWrongSizeIsRefusedWithoutBeingReadOrWaitedFor() {
        val (_, port) = listener()
        assertEquals(400, http(port, "POST", LINK_PUSH_PATH, signedHeaders(), body = null, contentLength = 9_000_000).code, "far bigger than any push")
        assertEquals(400, http(port, "POST", LINK_PUSH_PATH, signedHeaders(), body = ByteArray(10), contentLength = null).code, "no length at all")
        assertEquals(400, http(port, "POST", LINK_PUSH_PATH, signedHeaders(), body = null, contentLength = 0).code, "an empty body")
        assertTrue(received.isEmpty())
    }

    @Test fun aStrangerIsNeverGivenALargeBodyToHold() {
        // The signature is checked before the body is read: a request that fails it is answered at once, whatever size it claims.
        val (_, port) = listener()
        val started = System.nanoTime()
        val answer = http(port, "POST", LINK_PUSH_PATH, mapOf("X-A2-Time" to "$now", "X-A2-Nonce" to "n1", "X-A2-Auth" to "00"), body = null, contentLength = 5_000_000)
        assertEquals(401, answer.code)
        assertTrue((System.nanoTime() - started) < 3_000_000_000L, "answered at once, not after waiting for five megabytes")
    }

    @Test fun theWrongMethodOrPathIsRefused() {
        val (_, port) = listener()
        assertEquals(405, http(port, "GET", LINK_PUSH_PATH).code)
        assertEquals(405, http(port, "POST", "/v1/ping", body = ByteArray(4)).code)
        assertEquals(404, http(port, "GET", "/v1/snapshot").code)
        assertEquals(404, http(port, "GET", "/").code)
        assertTrue(received.isEmpty())
    }

    @Test fun tenWrongRequestsInAMinuteLockTheDoorForAMinute() {
        val (_, port) = listener()
        repeat(10) { assertEquals(401, push(port, signedWith = otherKeys).http.code) }
        assertEquals(429, push(port).http.code, "even the right key waits")
        assertTrue(received.isEmpty())
        now += 61_000
        assertEquals(200, push(port).http.code, "and after the minute the right key is heard again")
        assertEquals(1, received.size)
    }

    // ---- where it comes from ----

    @Test fun onlyTheHomeNetworkIsListenedTo() {
        assertTrue(PushListener.isHomeNetwork(InetAddress.getByName("192.168.0.16")))
        assertTrue(PushListener.isHomeNetwork(InetAddress.getByName("10.0.0.7")))
        assertTrue(PushListener.isHomeNetwork(InetAddress.getByName("172.16.5.5")))
        assertTrue(PushListener.isHomeNetwork(InetAddress.getByName("169.254.1.2")))
        assertTrue(PushListener.isHomeNetwork(InetAddress.getByName("127.0.0.1")))
        assertFalse(PushListener.isHomeNetwork(InetAddress.getByName("8.8.8.8")))
        assertFalse(PushListener.isHomeNetwork(InetAddress.getByName("172.32.0.1")))
        assertFalse(PushListener.isHomeNetwork(InetAddress.getByName("fe80::1")))
        assertFalse(PushListener.isHomeNetwork(InetAddress.getByName("::1")))
    }

    /** A connection that claims to come from [from] and sends [request]; whatever the listener answers lands in [written]. */
    private class FakeClient(private val from: InetAddress, request: ByteArray) : Socket() {
        val written = java.io.ByteArrayOutputStream()
        private val input = java.io.ByteArrayInputStream(request)
        override fun getInetAddress(): InetAddress = from
        override fun getInputStream(): java.io.InputStream = input
        override fun getOutputStream(): java.io.OutputStream = written
        override fun setSoTimeout(timeout: Int) {}
    }

    @Test fun aConnectionFromOutsideTheHomeNetworkIsNotAnsweredAtAll() {
        val (listener, _) = listener()
        val ping = "GET /v1/ping HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray()
        val outside = FakeClient(InetAddress.getByName("8.8.8.8"), ping)
        listener.serve(outside)
        assertEquals(0, outside.written.size(), "not even a refusal: it is as if nothing were there")
        val inside = FakeClient(InetAddress.getByName("192.168.0.9"), ping)
        listener.serve(inside)
        assertTrue(String(inside.written.toByteArray()).startsWith("HTTP/1.1 200"), "the same request from the home network is answered")
    }

    // ---- when something goes wrong inside ----

    @Test fun aFailureHandlingAPushIsAnErrorAnswerAndTheDoorStaysOpen() {
        var fail = true
        val (_, port) = listener(onPush = { push, from -> if (fail) error("boom") else { received += push to from; reply } })
        assertEquals(500, push(port).http.code)
        fail = false
        assertEquals(200, push(port).http.code, "the next push is handled as usual")
    }

    @Test fun aSilentConnectionDoesNotHoldUpTheOthers() {
        val (_, port) = listener()
        Socket("127.0.0.1", port).use { silent ->
            silent.getOutputStream().write("POST /v1/push HTTP/1.1\r\n".toByteArray()) // starts a request and never finishes it
            assertEquals(200, push(port).http.code)
        }
        assertEquals(1, received.size)
    }

    // ---- starting and stopping ----

    @Test fun aSecondListenerOnTheSamePortCannotStartAndSaysSo() {
        val (_, port) = listener()
        val second = PushListener(keys = { keys }, onPush = { _, _ -> LinkPushReply() }, port = port).also { listeners += it }
        assertNull(second.start(), "the port is taken, so there is no listening here — and nothing breaks")
    }

    @Test fun aClosedListenerAnswersNothingAndItsPortCanBeUsedAgain() {
        val (l, port) = listener()
        l.close()
        val refused = runCatching { Socket("127.0.0.1", port).use { } }.isFailure
        assertTrue(refused, "nothing listens after close")
        ServerSocket(port).close() // the port is free again
    }

    @Test fun theAnswerIsExactlyTheJsonOfTheReplyAfterDecrypting() {
        reply = LinkPushReply(listOf(LinkPushedChange("c1", "/v1/habit", """{"habitId":6,"dateEpochDay":20753,"logged":true}"""), LinkPushedChange("c2", "/v1/task", """{"name":"x","dueEpochDay":1}""")))
        val (_, port) = listener()
        val sent = push(port)
        assertContentEquals(
            json.encodeToString(reply).toByteArray(),
            LinkCrypto.decryptResponse(keys, LINK_PUSH_PATH, sent.nonce, sent.http.body),
        )
    }
}
