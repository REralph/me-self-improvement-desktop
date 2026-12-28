package com.example.a2desktop

import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.StandardOpenOption

/**
 * One ME at a time (2026-12-14: a second copy was opened while the first was closing, and its phone and Kindle links failed because their ports were still taken).
 * The first copy holds a lock on a file in the data folder and listens, on this PC only (loopback), for "show"; a later one asks it to come to the front and ends.
 * A copy that is closing stops listening first, so the next one waits for the lock instead of handing over to a window that is going away.
 */
internal class SingleInstance(private val dir: File) : AutoCloseable {
    /** What to do when a second copy asks (on the listening thread). */
    @Volatile var onShow: () -> Unit = {}

    private var channel: FileChannel? = null
    private var lock: FileLock? = null
    private var server: ServerSocket? = null
    private val portFile get() = File(dir, "instance.port")

    /** True: this copy is to run. False: another one is open and has been asked to show itself. Waits up to [waitMs] for one that is closing, then runs anyway. */
    fun claim(waitMs: Long = WAIT_MS, sleep: (Long) -> Unit = Thread::sleep): Boolean {
        val file = runCatching {
            dir.mkdirs()
            FileChannel.open(File(dir, "instance.lock").toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
        }.getOrNull() ?: return true // a folder that can't be written to must not stop ME from opening
        var waited = 0L
        while (true) {
            val held = runCatching { file.tryLock() }.getOrNull()
            if (held != null) {
                channel = file
                lock = held
                listen()
                return true
            }
            val shown = askToShow()
            if (shown || waited >= waitMs) {
                file.close()
                return !shown
            }
            sleep(STEP_MS)
            waited += STEP_MS
        }
    }

    private fun listen() {
        val open = runCatching { ServerSocket(0, 4, InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
        server = open
        runCatching { portFile.writeText(open.localPort.toString()) }
        Thread({
            while (!open.isClosed) {
                runCatching {
                    open.accept().use { socket ->
                        socket.soTimeout = ANSWER_MS
                        if (socket.getInputStream().bufferedReader().readLine() == SHOW) {
                            onShow()
                            socket.getOutputStream().write("$SHOWN\n".toByteArray())
                        }
                    }
                }
            }
        }, "mimi-single").apply { isDaemon = true }.start()
    }

    /** Asks the copy that holds the lock to come to the front; true if it answered. */
    private fun askToShow(): Boolean = runCatching {
        val port = portFile.readText().trim().toInt()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), ANSWER_MS)
            socket.soTimeout = ANSWER_MS
            socket.getOutputStream().write("$SHOW\n".toByteArray())
            socket.getInputStream().bufferedReader().readLine() == SHOWN
        }
    }.getOrDefault(false)

    /** No more answering (the window is closing). The lock stays until the program has gone. */
    fun stopListening() {
        val open = server ?: return
        server = null
        runCatching { portFile.delete() }
        runCatching { open.close() }
    }

    override fun close() {
        stopListening()
        runCatching { lock?.release() }
        runCatching { channel?.close() }
        lock = null
        channel = null
    }

    companion object {
        const val WAIT_MS = 10_000L
        const val STEP_MS = 250L
        private const val ANSWER_MS = 700
        private const val SHOW = "show"
        private const val SHOWN = "shown"
    }
}
