package com.example.a2desktop

import com.example.a2desktop.diag.AppLifecycle
import com.example.a2desktop.diag.AppLog
import com.example.a2desktop.diag.ExitGuard
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** One ME at a time, and a close that doesn't hang (2026-12-14: a 2 s freeze while closing, and a second copy opened in the meantime). */
class SingleInstanceTest {
    private lateinit var dir: File

    @BeforeTest fun folder() {
        dir = Files.createTempDirectory("a2-single").toFile()
        AppLog.dirOverride = dir
        AppLog.enabled = true
    }

    @AfterTest fun putBack() {
        AppLog.dirOverride = null
    }

    private fun lines(): String = AppLog.file.takeIf { it.exists() }?.readText().orEmpty()

    @Test fun aSecondCopyAsksTheFirstToComeForwardAndDoesNotRun() {
        val first = SingleInstance(dir)
        val asked = CountDownLatch(1)
        first.use {
            assertTrue(first.claim(), "the first runs")
            first.onShow = { asked.countDown() }
            assertFalse(SingleInstance(dir).claim(sleep = { throw AssertionError("an open copy answers at once") }), "the second ends")
            assertTrue(asked.await(5, TimeUnit.SECONDS), "and the first was asked to show itself")
        }
    }

    @Test fun aCopyOpenedWhileTheLastOneIsClosingWaitsForItAndThenRuns() {
        val closing = SingleInstance(dir)
        assertTrue(closing.claim())
        closing.stopListening() // the window has gone; the program has not ended yet
        var waits = 0
        val next = SingleInstance(dir)
        next.use {
            assertTrue(next.claim(sleep = { if (++waits == 3) closing.close() }))
            assertEquals(3, waits, "it waited until the old one had gone")
        }
    }

    @Test fun whatAKilledCopyLeftBehindDoesNotStopTheNextOneAndNorDoesOneThatNeverAnswers() {
        File(dir, "instance.lock").writeText("")
        File(dir, "instance.port").writeText("1")
        SingleInstance(dir).use { assertTrue(it.claim(waitMs = 0)) }

        val silent = SingleInstance(dir)
        silent.use {
            assertTrue(silent.claim())
            silent.stopListening()
            var slept = 0L
            assertTrue(SingleInstance(dir).claim(waitMs = 500, sleep = { slept += it }), "after the wait it opens anyway")
            assertEquals(500L, slept)
        }
    }

    @Test fun aSlowCloseIsWrittenDownAsACleanExitAndTheProgramIsEnded() {
        AppLifecycle.start("test")
        val order = mutableListOf<String>()
        val guard = ExitGuard.armForClose(sleep = { order += "waited $it" }, finish = { order += "finish"; AppLifecycle.stop() }, halt = { order += "halt" })
        guard.join(5_000)
        assertEquals(listOf("waited 1500", "finish", "halt"), order)
        assertTrue(guard.isDaemon, "the guard itself must never keep a closing program alive")
        AppLifecycle.stop() // the shutdown hook says it too
        assertEquals(1, Regex("INFO exit clean").findAll(lines()).count(), "written once:\n${lines()}")
        assertTrue(lines().contains("INFO exit closing was slow, ended it waited_s=1.5"), lines())
        assertFalse(File(dir, "running.marker").exists(), "so the next start has nothing to report")
    }

    @Test fun closingTheWindowHidesItAndStartsTheGuardAndTheDemoHasNoSingleCopyRule() {
        val main = File("src/main/kotlin/com/example/a2desktop/Main.kt").readText()
        val close = main.substringAfter("val close: () -> Unit = {").substringBefore("Window(")
        listOf("isVisible = false", "stopListening()", "armForClose()", "exitApplication()").forEach { assertTrue(it in close, "$it is part of closing:\n$close") }
        assertTrue("onCloseRequest = close" in main && "onClose = close" in main, "both the taskbar and the red button close that way")
        assertTrue("val single = if (demo) null else SingleInstance(AppLog.dir)" in main)
        assertTrue(main.indexOf("single.claim()") < main.indexOf("AppLifecycle.start("), "a copy that ends at once writes no start and no marker")
    }
}
