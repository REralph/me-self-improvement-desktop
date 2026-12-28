package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job

/**
 * Midnight on the Calendar (2026-12-21: "I want everything on the left side column to be updated when it reaches the new day. And at the top, we can have the day being in full"): with ME open through midnight, the date
 * at the top (now the full day, "Thursday 15th October(10)  2026") and the cards in the left column go on to the new day at 00:00, not at 03:00, and what is ticked just after midnight lands on the new day.
 */
@OptIn(ExperimentalComposeUiApi::class)
class MidnightUiTest {
    private val wednesday = LocalDate.of(2026, 10, 14)
    private val thursday = LocalDate.of(2026, 10, 15)

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
        fun frames(n: Int = 8) = repeat(n) { time += 50_000_000; scene.render(time).close() }
        fun where(id: String): Rect? = dev.groups[id]?.bounds
        fun at(id: String): Rect = assertNotNull(where(id), "number $id is on screen (have ${dev.groups.keys.sorted()})")
        fun click(at: Offset) {
            time += 100_000_000
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.render(time).close()
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            scene.render(time + 16_000_000).close()
            time += 16_000_000
            scene.sendPointerEvent(PointerEventType.Move, Offset(2f, 2f))
        }

        /** What the date in the page header says (PC1.1.4): the text on the screen where that part is. */
        fun headerDate(): String {
            val spot = at("1.1.4").center
            var found = ""
            fun walk(node: SemanticsNode) {
                if (node.boundsInRoot.contains(spot)) node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.let { found = it.text }
                node.children.forEach(::walk)
            }
            scene.semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
            return found
        }
    }

    /** A record that began on the 5th, with the evenings of the 11th and 13th ticked, so that both the 14th and the 15th have something on them. */
    private fun skinStore(): SkinCareStore {
        val file = File(Files.createTempDirectory("a2-midnight-skin").toFile(), "skincare.json")
        val day = { date: Int -> LocalDate.of(2026, 10, date).toEpochDay() }
        file.writeText(
            """{"startedOn":${day(5)},"confirmFrom":${day(5)},"eveningsDone":[${day(11)},${day(13)}],""" +
                """"eveningKinds":{"${day(11)}":"CALM","${day(13)}":"BRIGHTEN"},"chosenKinds":{"${day(12)}":"BRIGHTEN"}}""",
        )
        return SkinCareStore(file)
    }

    @Test fun atMidnightTheDateAtTheTopAndTheLeftColumnGoOnToTheNewDayAtOnceAndATickAfterMidnightLandsOnIt() {
        val skin = skinStore()
        val store = DesktopStore(wednesday)
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = wednesday.toEpochDay(), deviceName = "Phone"))
        store.refreshToday(LocalDateTime.of(2026, 10, 14, 23, 59, 30))
        val dir = Files.createTempDirectory("a2-midnight-app").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode().also { it.enabled = true }
        val scene = ImageComposeScene(width = 1360, height = 900, density = Density(1f)) { A2Theme { A2App(store, link, skinCare = skin, dev = dev) } }
        val r = Rig(scene, dev)
        try {
            r.frames(14)
            assertEquals(wednesday, store.careToday, "a minute before midnight the cards are on the 14th")
            assertEquals("Wednesday 14th October(10)  2026", r.headerDate(), "and the date at the top names it, in full")
            assertNotNull(r.where("1.5.5"), "tonight's tick is there (the 14th's evening)")

            // Midnight, and a few seconds after it, with no one touching anything.
            store.refreshToday(LocalDateTime.of(2026, 10, 15, 0, 0, 5))
            r.frames(10)
            assertEquals(thursday, store.today)
            assertEquals(thursday, store.careToday, "the care day is the calendar day: it does not wait for 03:00")
            assertEquals("Thursday 15th October(10)  2026", r.headerDate(), "the date at the top has gone on to Thursday, in full and with only its first letter a capital")

            // The Skin care card is on the new day: tonight's tick is the 15th's evening, and pressing it lands there, not on the 14th.
            assertFalse(skin.log.doneOn(thursday) || skin.log.doneOn(wednesday))
            r.click(r.at("1.5.5").center)
            r.frames(10)
            assertTrue(skin.log.doneOn(thursday), "the tick went on the new day, the 15th")
            assertFalse(skin.log.doneOn(wednesday), "and not on the evening before")
        } finally {
            scene.close()
        }
    }
}
