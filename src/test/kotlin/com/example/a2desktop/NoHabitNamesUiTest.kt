package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2desktop.data.CustomSupplementStore
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.VitaminStore
import com.example.a2desktop.data.VitalityStore
import com.example.a2desktop.data.sampleSnapshot
import com.example.a2desktop.link.LinkHabit
import com.example.a2desktop.link.LinkHabitLog
import com.example.a2desktop.logic.ROTATION_CYCLE
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.LocalDevMode
import com.example.a2desktop.ui.VitalityCard
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** A habit is told apart by its emoji alone: no habit's name may be drawn on the Vitality card or in its windows (2026-12-24, "I do not want to see the text anywhere"). Made-up names, each ending in "Zq". */
@OptIn(ExperimentalComposeUiApi::class)
class NoHabitNamesUiTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun habit(id: Long, emoji: String, name: String, streak: Boolean = false, bad: Boolean = false) = LinkHabit(
        breaksStreakOfHabitId = if (bad) 1L else null,
        id = id, emoji = emoji, name = name, nickname = name, colorArgb = -1, isStreakHabit = streak, linkedToCalendar = true,
        showInInformation = true, sortOrder = id.toInt(), displayValues = listOf("LAST_TIME", "TOTAL"), totalPeriodMonths = null,
    )

    /** Two bad habits logged again and again (today too), a good one, a streak and one never done. */
    private fun store(): DesktopStore {
        fun days(vararg back: Int) = back.map { today.minusDays(it.toLong()).toEpochDay() }.sorted()
        return DesktopStore(today).also {
            it.applySnapshot(
                sampleSnapshot(today).copy(
                    habits = listOf(
                        habit(1, "🔥", "Streak Zq", streak = true), habit(2, "🍕", "Takeaway Zq", bad = true), habit(3, "🍟", "Junk Zq", bad = true),
                        habit(4, "📖", "Reading Zq"), habit(5, "🎲", "Dice Zq"),
                    ),
                    habitLogs = listOf(LinkHabitLog(2, days(0, 2, 4, 6, 9)), LinkHabitLog(3, days(0, 3, 5, 8)), LinkHabitLog(4, days(0, 1, 2))),
                    workouts = emptyList(),
                ),
            )
        }
    }

    private class Screen(val scene: ImageComposeScene, val dev: DevMode) {
        private var time = 0L
        fun settle(frames: Int = 6) = (1..frames).map { time += 50_000_000; scene.render(time) }.last()
        fun click(id: String) {
            val at: Offset = assertNotNull(dev.groups[id], "group $id is on screen").bounds.center
            time += 100_000_000
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.render(time)
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            settle()
        }

        /** Everything written on screen, and every name reference mode would list. */
        fun words(): List<String> = scene.texts() + dev.groups.values.map { it.name }
    }

    private fun screen(): Screen {
        val store = store()
        val vitality = VitalityStore(null)
        store.habits.first { it.emoji == "📖" }.let { vitality.setHabitPoints(it, 10, store.habits) }
        val vitamins = VitaminStore(null).also { it.ensureStarted(today.minusDays(20)) }
        val dev = DevMode().also { it.enabled = true }
        val scene = ImageComposeScene(width = 500, height = 4200, density = Density(1f)) {
            A2Theme {
                CompositionLocalProvider(LocalDevMode provides dev) {
                    Box(Modifier.background(Color(0xFF101014)).padding(20.dp).width(460.dp)) {
                        VitalityCard(store, vitamins, CustomSupplementStore(null), vitality, vitamins.zincPlan(today), emptySet(), today, onPick = {}, animate = false)
                    }
                }
            }
        }
        return Screen(scene, dev).also { it.settle() }
    }

    private fun Screen.assertNoNames(where: String) {
        // The made-up names, and the words the monthly rules call their own kinds by: those are built in, so no habit's name would give them away.
        val banned = ROTATION_CYCLE.map { it.word }.distinct() + "Zq"
        val shown = words().filter { text -> banned.any { text.contains(it, ignoreCase = true) } }
        assertTrue(shown.isEmpty(), "$where shows a habit's name: $shown")
    }

    @Test fun theCardAndItsWindowsShowHabitsByEmojiAlone() {
        val s = screen()
        assertTrue(s.words().any { it.startsWith("Bad habits") && "🍕" in it }, "the bad habits are on the card, so their lines are checked: ${s.words()}")
        s.assertNoNames("the card")
        s.settle(2).encodeToData(EncodedImageFormat.PNG)?.let { File("build/test-shots").also { d -> d.mkdirs() }.resolve("vitality-emoji-only.png").writeBytes(it.bytes) }
        if ("1.15.16" in s.dev.groups) {
            s.click("1.15.16")
            s.assertNoNames("More information")
        }
        s.click("1.15.4")
        assertTrue("1.15.5" in s.dev.groups, "the settings window opened")
        s.assertNoNames("the settings window")
    }
}
