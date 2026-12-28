package com.example.a2desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2desktop.data.DailyWeather
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.Place
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.data.WeatherResult
import com.example.a2desktop.data.WeatherService
import com.example.a2desktop.data.WeatherStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.SeasonalUv
import com.example.a2desktop.logic.SkinCareLog
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.logic.planRoutine
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.LocalDevMode
import com.example.a2desktop.ui.SKIN_AHEAD_ROWS
import com.example.a2desktop.ui.SKIN_HISTORY_ROW_DP
import com.example.a2desktop.ui.SKIN_WHEEL_AHEAD
import com.example.a2desktop.ui.restDates
import com.example.a2desktop.ui.skinComing
import com.example.a2desktop.ui.skinDayName
import com.example.a2desktop.ui.skinSinceLastUsed
import java.time.YearMonth
import com.example.a2desktop.ui.SKIN_SLIDER_DP
import com.example.a2desktop.ui.SKIN_SLIDER_OPEN
import com.example.a2desktop.ui.SKIN_SMALL_ROWS
import com.example.a2desktop.ui.SkinCareCard
import com.example.a2desktop.ui.skinHistory
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The Skin care card's earlier evenings (2026-12-21, "give it a button on the side of the box that I can click on, and slide up and down to see previous skin-care routine dates, even when the box is in the small
 * mode … I'm not able to see if I've ticked it off"): the rows the list is made of, and the real card drawn, opened, scrolled and pressed.
 */
class SkinHistoryTest {
    private val today = LocalDate.of(2026, 10, 15) // a Thursday

    // ---- the rows ----

    @Test fun theRowsAreTheEveningsBeforeTheDayPickedOldestFirst() {
        val start = today.minusDays(9)
        val routine = planRoutine(today, start, 3, SkinCareLog(), WorkSchedule.EMPTY)
        val rows = skinHistory(routine, SkinCareLog(), today, today)
        assertEquals(9, rows.size, "from the day the routine began to yesterday")
        assertEquals(start, rows.first().date)
        assertEquals(today.minusDays(1), rows.last().date)
        assertEquals(rows.map { it.date }.sorted(), rows.map { it.date }, "oldest first, so the newest is at the bottom next to the day's own row")
        assertEquals(4, skinHistory(routine, SkinCareLog(), start.plusDays(4), today).size, "before an earlier day picked: only the evenings before that one")
        assertTrue(skinHistory(routine, SkinCareLog(), start, today).isEmpty(), "nothing before the routine began")
        assertTrue(skinHistory(routine, SkinCareLog(), today.plusDays(2), today).let { it.last().date == today.plusDays(1) && it.any { row -> row.date == today } }, "and a day still to come has the evenings up to it, including tonight")
    }

    @Test fun eachRowSaysWhatWasUsedAndWhetherItWasTickedAndAnUntickedOneIsMarkedMissed() {
        val start = today.minusDays(9)
        val log = SkinCareLog(
            eveningsDone = setOf(today.minusDays(4), today.minusDays(2)),
            eveningKinds = mapOf(today.minusDays(4) to EveningKind.CALM, today.minusDays(2) to EveningKind.BRIGHTEN),
            chosenKinds = mapOf(today.minusDays(3) to EveningKind.BRIGHTEN, today.minusDays(1) to EveningKind.REST),
        )
        val routine = planRoutine(today, start, 0, log, WorkSchedule.EMPTY, SeasonalUv, confirmFrom = start)
        val rows = skinHistory(routine, log, today, today).associateBy { it.date }
        val ticked = rows.getValue(today.minusDays(4))
        assertTrue(ticked.done && !ticked.missed && ticked.kind == EveningKind.CALM, "ticked: what was used, done")
        assertEquals(EveningKind.BRIGHTEN, rows.getValue(today.minusDays(2)).kind, "a recorded evening shows what was recorded")
        val forgotten = rows.getValue(today.minusDays(3))
        assertTrue(!forgotten.done && forgotten.missed && forgotten.kind == EveningKind.BRIGHTEN && !forgotten.rest, "an evening with a product on it that nobody ticked: not done, missed, and it keeps the product so it can be put back")
        assertEquals(forgotten.kind, forgotten.planned, "and a tick records that product")
        val rest = rows.getValue(today.minusDays(1))
        assertTrue(rest.rest && !rest.done && !rest.tickable, "a rest night is a row that says Rest, with no tick to press")
    }

    @Test fun anEveningStillToComeHasNoTickAndTonightIsNotShownAsMissed() {
        val start = today.minusDays(4)
        val routine = planRoutine(today, start, 5, SkinCareLog(), WorkSchedule.EMPTY, SeasonalUv, confirmFrom = start)
        val rows = skinHistory(routine, SkinCareLog(), today.plusDays(4), today)
        val coming = rows.filter { it.date.isAfter(today) }
        assertTrue(coming.size == 3 && coming.none { it.tickable || it.missed }, "the evenings still to come can't be ticked yet, nor are they missed: $coming")
        val tonight = rows.single { it.date == today }
        assertTrue(!tonight.missed && (tonight.rest || tonight.tickable), "tonight can be ticked (if there is anything on) and isn't missed for not being ticked yet: $tonight")
        val past = rows.filter { it.date.isBefore(today) && !it.rest }
        assertTrue(past.isNotEmpty() && past.all { it.tickable && it.missed }, "a past evening nobody ticked is missed, with its tick: $past")
    }

    // ---- the real card ----

    @BeforeTest fun startMinimised() {
        before = System.getProperty("a2desktop.cards")
        System.setProperty("a2desktop.cards", "minimised") // the small mode
    }

    @AfterTest fun putTheSwitchBack() {
        if (before == null) System.clearProperty("a2desktop.cards") else System.setProperty("a2desktop.cards", before!!)
    }

    private var before: String? = null

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
        fun frames(n: Int = 6): Bitmap {
            repeat(n) { time += 50_000_000; scene.render(time).close() }
            time += 50_000_000
            return scene.render(time).let { Bitmap.makeFromImage(it).also { _ -> it.close() } }
        }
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
            scene.sendPointerEvent(PointerEventType.Move, Offset(2f, 2f)) // the pointer goes away: no hover or tooltip left behind
        }
        fun wheel(at: Offset, notches: Float) {
            time += 50_000_000
            // With the time on them, as a real turn has: a scrolling list goes by it to tell one gesture from the next.
            scene.sendPointerEvent(PointerEventType.Move, at, timeMillis = time / 1_000_000)
            scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, notches), timeMillis = time / 1_000_000)
            scene.render(time).close()
        }
        /** A press at [from], moved to [to] while held, and let go: sliding something with the mouse. */
        fun slide(from: Offset, to: Offset) {
            time += 100_000_000
            scene.sendPointerEvent(PointerEventType.Move, from)
            scene.sendPointerEvent(PointerEventType.Press, from, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            frames(2)
            for (i in 1..8) {
                scene.sendPointerEvent(PointerEventType.Move, from + (to - from) * (i / 8f), buttons = PointerButtons(isPrimaryPressed = true))
                frames(1)
            }
            scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
            frames(2)
            scene.sendPointerEvent(PointerEventType.Move, Offset(2f, 2f))
        }
        /** The pointer goes away, so no hover or tooltip is in the next picture. */
        fun away() {
            scene.sendPointerEvent(PointerEventType.Move, Offset(2f, 2f))
            scene.render(time).close()
        }
        fun shot(name: String) = File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(Image.makeFromBitmap(frames(2)).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test fun anEveningStillToComeHasAFaintTickThatRecordsNothing() {
        val skin = skinStore()
        val tomorrow = today.plusDays(1)
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, tomorrow) }
        try {
            val pencil = r.at("1.5.7.2")
            val tick = r.at("1.5.27")
            assertTrue(tick.left - pencil.right in 0f..3f, "where the tick goes, close against the pencil: $pencil $tick")
            r.click(tick.center)
            r.frames(8)
            r.shot("skin_later_tick")
            assertFalse(skin.log.doneOn(tomorrow), "an evening still to come cannot be ticked off")
        } finally {
            r.scene.close()
        }
    }

    private fun rig(content: @androidx.compose.runtime.Composable () -> Unit): Rig {
        val dev = DevMode().also { it.enabled = true }
        val scene = ImageComposeScene(width = 340, height = 700, density = Density(1f)) {
            A2Theme { CompositionLocalProvider(LocalDevMode provides dev) { Box(Modifier.fillMaxSize().background(Color.Black).padding(10.dp)) { content() } } }
        }
        return Rig(scene, dev).also { it.frames() }
    }

    /** A record that began ten days ago with three of the last five evenings written down: two ticked (niacinamide four nights ago, Vitamin C two nights ago) and one — Vitamin C three nights ago — chosen but never ticked. */
    private fun skinStore(): SkinCareStore {
        val file = File(Files.createTempDirectory("a2-skin-history").toFile(), "skincare.json")
        val day = { back: Int -> today.minusDays(back.toLong()).toEpochDay() }
        file.writeText(
            """{"startedOn":${day(10)},"confirmFrom":${day(10)},"eveningsDone":[${day(4)},${day(2)}],""" +
                """"eveningKinds":{"${day(4)}":"CALM","${day(2)}":"BRIGHTEN"},"chosenKinds":{"${day(3)}":"BRIGHTEN"}}""",
        )
        return SkinCareStore(file)
    }

    private fun Bitmap.greenIn(box: Rect): Int {
        var n = 0
        for (y in box.top.toInt() until box.bottom.toInt()) for (x in box.left.toInt() until box.right.toInt()) {
            val c = getColor(x, y)
            if (((c shr 8) and 0xFF) > 200 && ((c shr 16) and 0xFF) < 140 && (c and 0xFF) < 120) n++
        }
        return n
    }

    /** How much two pictures of [box] differ, summed over its pixels. */
    private fun Bitmap.differenceIn(other: Bitmap, box: Rect): Long {
        var sum = 0L
        for (y in box.top.toInt() until box.bottom.toInt()) for (x in box.left.toInt() until box.right.toInt()) {
            val a = getColor(x, y)
            val b = other.getColor(x, y)
            sum += abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) + abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
        }
        return sum
    }

    @Test fun theClockButtonOpensTheEarlierEveningsWithTheirTicksAndTheListScrollsBackThroughTheDays() {
        val skin = skinStore()
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            val button = r.at("1.5.23")
            val gear = r.at("1.5.9")
            assertTrue(button.right <= gear.left && gear.left - button.right < 12f && button.height == gear.height, "the clock button sits beside the gear, the same round size: $button $gear")
            assertNull(r.where("1.5.24"), "shut to begin with: the card is the small wheel")
            assertNotNull(r.where("1.5.18"), "the last evening used is on the wheel above tonight")
            val card = r.at("1.5")

            r.click(button.center)
            r.frames(6)
            val list = r.at("1.5.24")
            // The same box (2026-12-24, "be able to scroll when it is small"): the list stands where the wheel was, three earlier evenings and tonight's.
            assertEquals(card.height, r.at("1.5").height, 1.5f, "the card keeps its size: $card ${r.at("1.5")}")
            val row = list.height / SKIN_SMALL_ROWS
            assertTrue(row >= SKIN_HISTORY_ROW_DP - 0.5f, "rows tall enough for their ticks: $list")
            val rowTop = { at: Int -> list.top + at * row }
            assertTrue(r.at("1.5.7.2").center.y in rowTop(SKIN_SMALL_ROWS - 1)..rowTop(SKIN_SMALL_ROWS), "tonight's row is the last one of the same list: ${r.at("1.5.7.2")}")
            assertNull(r.where("1.5.18"), "the list has the evenings before, so the wheel does not show the last one twice")
            assertNull(r.where("1.5.18.1"), "nor the rest nights between")
            val slider = r.at("1.5.28")
            assertTrue(slider.left < list.left && slider.right <= list.left + 0.5f, "the slider is down the left side of the evenings, clear of the rows: $slider $list")

            // The ticks: the rows run oldest to newest — three nights ago at the top, yesterday just above tonight.
            val shot = r.frames(8)
            val tickColumn = { at: Int -> Rect(list.right - 26f, rowTop(at), list.right - 2f, rowTop(at + 1)) }
            val threeBack = 0
            val twoBack = 1
            assertTrue(shot.greenIn(tickColumn(twoBack)) > 15, "the evening two nights ago was ticked: a green ✓")
            assertEquals(0, shot.greenIn(tickColumn(threeBack)), "the one three nights ago was never ticked: no green")
            r.shot("skin_history_pc")

            // Pressing the empty tick gives it late.
            assertFalse(skin.log.doneOn(today.minusDays(3)))
            r.click(tickColumn(threeBack).center)
            r.frames(10)
            assertTrue(skin.log.doneOn(today.minusDays(3)), "the tick was given from the list")
            assertTrue(r.frames(6).greenIn(tickColumn(threeBack)) > 15, "and it is green now")
            r.click(tickColumn(threeBack).center)
            r.frames(10)
            assertFalse(skin.log.doneOn(today.minusDays(3)), "pressed again it is taken back")

            // The mouse wheel over the rows leaves the list alone; over the slider it goes back through the days (the slider has its own tests).
            val newest = r.frames(4)
            r.wheel(list.center, -3f)
            r.away()
            assertTrue(newest.differenceIn(r.frames(12), list) < 600L, "the wheel over the list does not move it")
            r.wheel(r.at("1.5.28").center, -1f) // two rows further back: five, four, three and two nights ago
            r.away()
            val back = r.frames(12)
            assertTrue(newest.differenceIn(back, list) > 3000L, "the wheel over the slider does")
            assertTrue(back.greenIn(tickColumn(1)) > 15, "the one ticked four nights ago has come into the box")
            assertEquals(card.height, r.at("1.5").height, 1.5f, "and scrolling does not resize the card either")
            r.shot("skin_history_scrolled")

            // Shut again with the same button: the wheel has its last evening back.
            r.click(r.at("1.5.23").center)
            r.frames(6)
            assertNull(r.where("1.5.24"), "shut")
            assertNotNull(r.where("1.5.18"), "and the last evening is on the wheel again")
        } finally {
            r.scene.close()
        }
    }

    @Test fun withALaterDayPickedTheEveningsStillToComeHaveNoTickToPressButTonightAndThePastDo() {
        val skin = skinStore()
        val later = today.plusDays(3)
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, later) }
        try {
            r.click(r.at("1.5.23").center)
            r.frames(8)
            val list = r.at("1.5.24")
            val rows = skinHistory(skin.plan(today, 6, WorkSchedule.EMPTY, SeasonalUv), skin.log, later, today).takeLast(SKIN_SMALL_ROWS - 1)
            assertEquals(listOf(later.minusDays(3), later.minusDays(2), later.minusDays(1)), rows.map { it.date }, "the three evenings before the day picked")
            assertTrue(rows.any { it.date.isAfter(today) && !it.rest }, "one of them is an evening with a product that is still to come")
            assertTrue(rows.single { it.date == today }.let { it.tickable == !it.rest }, "tonight can be ticked if there is anything on it")
            val row = list.height / SKIN_SMALL_ROWS
            val tickColumn = { at: Int -> Rect(list.right - 26f, list.top + at * row, list.right - 2f, list.top + (at + 1) * row) }
            val was = rows.associate { it.date to skin.log.doneOn(it.date) }
            rows.indices.forEach { i ->
                r.click(tickColumn(i).center)
                r.frames(6)
            }
            rows.forEach { row ->
                val now = skin.log.doneOn(row.date)
                if (row.tickable) assertEquals(!was.getValue(row.date), now, "${row.date}: its tick was pressed") else assertEquals(was.getValue(row.date), now, "${row.date}: nothing to press, nothing changes")
            }
            r.shot("skin_history_later_day")
        } finally {
            r.scene.close()
        }
    }

    // ---- the mouse wheel, the pencils and the rest nights (2026-12-21, "I'm still not able to scroll the skincare routine") ----

    @Test fun theMouseWheelMovesTheEarlierEveningsOnlyWhileThePointerIsOnTheSlider() {
        val skin = skinStore()
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            val tonight = r.at("1.5.7.2")
            r.wheel(tonight.center, -1f)
            r.frames(8)
            assertNull(r.where("1.5.24"), "turning over the card leaves the earlier evenings shut")
            r.wheel(r.at("1.5.28").center, 1f)
            r.frames(6)
            assertNull(r.where("1.5.24"), "and turning down on the slider has nothing to show")
            r.wheel(r.at("1.5.28").center, -1f)
            r.frames(8)
            val list = r.at("1.5.24")
            r.away()
            val newest = r.frames(4)

            // Over the rows, and over the day's row under them, the wheel is the column's: the list stays where it is.
            r.wheel(list.center, -3f)
            r.wheel(r.at("1.5.7.2").center, -3f)
            r.away()
            assertTrue(newest.differenceIn(r.frames(20), list) < 600L, "the list doesn't move under the pointer")

            r.wheel(r.at("1.5.28").center, -3f)
            r.away()
            assertTrue(newest.differenceIn(r.frames(20), list) > 3000L, "over the slider, up goes back through the evenings")
            r.wheel(r.at("1.5.28").center, 6f)
            r.away()
            assertTrue(newest.differenceIn(r.frames(20), list) < 600L, "and down comes back to the newest")
            r.wheel(r.at("1.5.28").center, 2f)
            r.frames(8)
            assertNull(r.where("1.5.24"), "one more turn down at the newest puts them away")
        } finally {
            r.scene.close()
        }
    }

    /** Where a row of the open list is: its pencil and its tick, [row] counted from the top of what shows. */
    private fun Rect.rowY(row: Int) = top + (row + 0.5f) * height / SKIN_SMALL_ROWS
    private fun Rect.pencil(row: Int) = Offset(right - 24f - 4f - 9f, rowY(row))
    private fun Rect.tick(row: Int) = Offset(right - 12f, rowY(row))

    // ---- the slider down the left (2026-12-22, "a slider button where I can just click on it and slide it … on the left side of it") ----

    /** Where the slider's round button is for [value]: at the bottom of the line for 0, at the top for 1. */
    private fun Rect.knob(value: Float) = Offset(left + width / 2f, top + 6f + (1f - value) * (height - 12f))

    @Test fun theSliderDownTheLeftSlidesTheEarlierEveningsOpenBackThroughThemAndAwayAgain() {
        val skin = skinStore()
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            assertNull(r.where("1.5.24"), "shut to begin with")
            val slider = r.at("1.5.28")
            val card = r.at("1.5")
            assertTrue(slider.height >= SKIN_SLIDER_DP - 1.5f, "as tall as the evenings beside it: $slider")
            r.shot("skin_slider_shut")

            // Up from the bottom a little way: the earlier evenings open on the newest of them.
            r.slide(slider.knob(0f), slider.knob(SKIN_SLIDER_OPEN))
            r.frames(8)
            val list = r.at("1.5.24")
            assertEquals(slider.top, r.at("1.5.28").top, 0.5f, "the slider stays put as the list opens, so it does not run away from the pointer")
            assertEquals(card.height, r.at("1.5").height, 1.5f, "sliding back does not resize the box")
            val newest = r.frames(4)
            r.shot("skin_slider_newest")

            // Right to the top: the oldest evenings.
            r.slide(slider.knob(SKIN_SLIDER_OPEN), slider.knob(1f))
            val oldest = r.frames(12)
            assertTrue(newest.differenceIn(oldest, list) > 3000L, "older evenings are in the list now")
            r.shot("skin_slider_oldest")
            val rows = skinHistory(skin.plan(today, 3, WorkSchedule.EMPTY, SeasonalUv), skin.log, today, today)
            val row = rows.take(SKIN_SMALL_ROWS).indexOfFirst { it.tickable }
            assertTrue(row >= 0 && !skin.log.doneOn(rows[row].date), "one of the oldest evenings has a tick still to be given")
            r.click(list.tick(row))
            r.frames(10)
            assertTrue(skin.log.doneOn(rows[row].date), "it is the oldest evenings that are there: ${rows[row].date} was ticked")

            // Back down to the newest, then to the very bottom: they are put away.
            r.slide(slider.knob(1f), slider.knob(SKIN_SLIDER_OPEN))
            r.frames(12)
            val last = rows.takeLast(SKIN_SMALL_ROWS - 1).indexOfLast { it.tickable }
            val date = rows.takeLast(SKIN_SMALL_ROWS - 1)[last].date
            val was = skin.log.doneOn(date)
            r.click(list.tick(last))
            r.frames(10)
            assertEquals(!was, skin.log.doneOn(date), "the newest evenings are back")
            r.slide(slider.knob(SKIN_SLIDER_OPEN), slider.knob(0f))
            r.frames(8)
            assertNull(r.where("1.5.24"), "slid to the bottom they are put away")
            assertNotNull(r.where("1.5.18"), "and the card is as it was")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aClickOnTheSlidersButtonOpensAndShutsAndAPressUpItsLineGoesStraightThere() {
        val skin = skinStore()
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            val slider = r.at("1.5.28")
            r.click(slider.knob(0f))
            r.frames(8)
            assertNotNull(r.where("1.5.24"), "a click on the button opens them")
            val newest = r.frames(4)
            r.click(slider.knob(SKIN_SLIDER_OPEN))
            r.frames(8)
            assertNull(r.where("1.5.24"), "and another shuts them")
            r.click(slider.knob(1f))
            r.frames(12)
            val list = r.at("1.5.24")
            assertTrue(newest.differenceIn(r.frames(4), list) > 3000L, "a press up the line opens them that far back")
        } finally {
            r.scene.close()
        }
    }

    @Test fun anEarlierEveningCanBeChangedToWhatWasReallyUsedFromItsPencil() {
        val skin = skinStore()
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            r.click(r.at("1.5.23").center)
            r.frames(8)
            val list = r.at("1.5.24")
            val twoBack = today.minusDays(2) // ticked as Vitamin C
            assertEquals(EveningKind.BRIGHTEN, skin.log.usedOn(twoBack))
            r.click(list.pencil(1))
            r.frames(12)
            r.click(r.at("1.5.8.2").center) // the toner
            r.frames(10)
            assertEquals(EveningKind.TONER, skin.log.usedOn(twoBack), "recorded as what was used")
            assertTrue(skin.log.doneOn(twoBack) && twoBack in skin.log.tonerNights, "done, and the next exfoliating night is spaced from it")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aRestEveningThatHasComeHasAFaintTickThatAsksWhatWasUsed() {
        // The toner was ticked last night, so tonight is a rest night in the plan: the case that had nothing to press.
        val skin = tonerOn(today.minusDays(1))
        assertEquals(EveningKind.REST, skin.plan(today, 3, WorkSchedule.EMPTY, SeasonalUv).first { it.date == today }.eveningKind)
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            val ask = r.at("1.5.25")
            assertNull(r.where("1.5.5"), "not an ordinary tick: there is no product to tick yet")
            r.click(ask.center)
            r.frames(12)
            assertNull(r.where("1.5.8.6"), "a rest night is not one of the answers")
            r.shot("skin_rest_tick_menu")
            r.click(r.at("1.5.8.2").center) // the toner
            r.frames(12)
            assertTrue(skin.log.doneOn(today) && skin.log.usedOn(today) == EveningKind.TONER && today in skin.log.tonerNights, "recorded as used")
            assertNotNull(r.where("1.5.5"), "and it is an ordinary ticked evening now")
            assertNull(r.where("1.5.25"))
            r.click(r.at("1.5.5").center)
            r.frames(12)
            assertFalse(skin.log.doneOn(today), "the tick takes it back")
            assertNotNull(r.where("1.5.25"), "and it is a rest night again")
        } finally {
            r.scene.close()
        }
    }

    /** A record that began six days ago with the toner ticked on [date], so the evening after it is a rest night. */
    private fun tonerOn(date: LocalDate): SkinCareStore {
        val file = File(Files.createTempDirectory("a2-skin-rest").toFile(), "skincare.json")
        val began = today.minusDays(6).toEpochDay()
        val day = date.toEpochDay()
        file.writeText("""{"startedOn":$began,"confirmFrom":$began,"eveningsDone":[$day],"tonerNights":[$day],"glycolicNights":[$day]}""")
        return SkinCareStore(file)
    }

    @Test fun aRestEveningInTheListHasTheSameFaintTick() {
        val skin = tonerOn(today.minusDays(2))
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            r.click(r.at("1.5.23").center)
            r.frames(8)
            val list = r.at("1.5.24")
            val rows = skinHistory(skin.plan(today, 6, WorkSchedule.EMPTY, SeasonalUv), skin.log, today, today).takeLast(SKIN_SMALL_ROWS - 1)
            val at = rows.indexOfLast { it.rest }
            assertTrue(at >= 0, "one of the evenings showing is a rest night: ${rows.map { it.kind }}")
            r.click(list.tick(at))
            r.frames(12)
            r.click(r.at("1.5.8.3").center) // niacinamide
            r.frames(12)
            assertTrue(skin.log.doneOn(rows[at].date) && skin.log.usedOn(rows[at].date) == EveningKind.CALM, "recorded from the list")
        } finally {
            r.scene.close()
        }
    }

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private inner class Sunny : WeatherService {
        override fun search(name: String): WeatherResult<List<Place>> = WeatherResult.Ok(emptyList())
        override fun uvForecast(place: Place): WeatherResult<DailyWeather> =
            WeatherResult.Ok(DailyWeather(mapOf(today to 1.2, today.plusDays(1) to 4.4, today.plusDays(2) to 6.1), emptyMap()))
    }

    @Test fun inTheRealCalendarPageTheListOpensInsideTheScrollingColumnAndStillScrollsBack() {
        val skin = skinStore()
        val weather = WeatherStore(null, Sunny(), CoroutineScope(Dispatchers.Unconfined)).also { it.choose(Place("Leeds", 53.8, -1.55)) }
        val store = DesktopStore(today)
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = today.toEpochDay(), deviceName = "Phone"))
        val dir = Files.createTempDirectory("a2-skin-history-app").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val scene = ImageComposeScene(width = 1360, height = 900, density = Density(1f)) { A2Theme { A2App(store, link, skinCare = skin, weather = weather, dev = dev) } }
        val r = Rig(scene, dev)
        try {
            r.frames(14)
            dev.enabled = true
            r.frames(4)
            val button = r.at("1.5.23")
            val title = r.at("1.5.20")
            assertNotNull(r.where("1.5.26"), "the day's row has its UV after the date")
            // The mouse wheel over the day's row leaves the list shut; over the slider it opens it in the page too, and the column does not move under it.
            r.wheel(r.at("1.5.7.2").center, -1f)
            r.frames(8)
            assertNull(r.where("1.5.24"), "turning over the day's row does not open the earlier ones")
            // The very edge of the slider counts too: it stands wholly inside the card (2026-12-24: half of it used to lie outside, where nothing could hit it).
            val edge = r.at("1.5.28")
            assertTrue(edge.left >= r.at("1.5").left - 0.5f, "inside the card: $edge ${r.at("1.5")}")
            r.wheel(Offset(edge.left + 1.5f, edge.center.y), -1f)
            r.frames(8)
            assertNotNull(r.where("1.5.24"), "turning up over the slider does")
            assertEquals(title.top, r.at("1.5.20").top, 0.5f, "the column stayed where it was")
            r.click(r.at("1.5.23").center)
            r.frames(8)
            assertNull(r.where("1.5.24"), "and the button still shuts it")
            r.click(button.center)
            r.frames(8)
            assertNotNull(r.where("1.5.26"), "and keeps it with the list open")
            val list = r.at("1.5.24")
            assertTrue(list.height >= SKIN_HISTORY_ROW_DP * SKIN_SMALL_ROWS - 1.5f, "the earlier rows and tonight's, in the page's own column: $list")
            assertTrue(list.right - list.left > 200f, "wide enough to read: $list")
            val newest = r.frames(3)
            val slider = r.at("1.5.28")
            r.slide(slider.knob(SKIN_SLIDER_OPEN), slider.knob(1f))
            val back = r.frames(12)
            assertTrue(newest.differenceIn(back, list) > 3000L, "the slider goes back through the evenings in the page too")
            r.shot("skin_history_in_page")
            r.click(r.at("1.5.23").center)
            r.frames(6)
            assertNull(r.where("1.5.24"), "and it shuts")
        } finally {
            scene.close()
        }
    }

    @Test fun inAScrolledColumnTheWheelOverTheCardMovesTheColumnAndOverTheSliderTheEvenings() {
        val skin = skinStore()
        val weather = WeatherStore(null, Sunny(), CoroutineScope(Dispatchers.Unconfined)).also { it.choose(Place("Leeds", 53.8, -1.55)) }
        val store = DesktopStore(today)
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = today.toEpochDay(), deviceName = "Phone"))
        val dir = Files.createTempDirectory("a2-skin-history-short").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        // A window too short for the left-hand column, so it scrolls.
        val scene = ImageComposeScene(width = 1360, height = 300, density = Density(1f)) { A2Theme { A2App(store, link, skinCare = skin, weather = weather, dev = dev) } }
        val r = Rig(scene, dev)
        try {
            r.frames(14)
            dev.enabled = true
            r.frames(4)
            val atTop = r.at("1.5.20").top
            r.wheel(Offset(150f, 200f), 6f) // the column goes down
            r.frames(30)
            Thread.sleep(600)
            r.frames(8)
            val down = r.at("1.5.20").top
            assertTrue(down < atTop - 8f, "the column scrolled: $atTop -> $down")
            r.wheel(r.at("1.5.7.2").center, -8f) // over the evening's row
            r.frames(30)
            assertNull(r.where("1.5.24"), "over the card the wheel is the column's")
            assertEquals(atTop, r.at("1.5.20").top, 0.5f, "and it goes back to its top")
            Thread.sleep(600)
            r.frames(8)
            r.wheel(Offset(150f, 200f), 2f)
            r.frames(30)
            Thread.sleep(600)
            r.frames(8)
            val again = r.at("1.5.20").top
            assertTrue(again < atTop - 8f, "scrolled down a little again: $atTop -> $again")
            val slider = r.at("1.5.28")
            assertTrue(slider.center.y in 0f..300f, "with the slider in view: $slider")
            r.wheel(slider.center, -1f)
            r.frames(8)
            assertNotNull(r.where("1.5.24"), "over the slider the turn is the evenings', scrolled column or not")
            assertEquals(again, r.at("1.5.20").top, 0.5f, "and the column stays put")
        } finally {
            scene.close()
        }
    }

    // ---- a missed evening (2026-12-23: "put an exclamation mark beside the rest … click on it … reset it to what it should have been") ----

    @Test fun aMissedEveningHasARedMarkOnTheRestLineThatNamesWhatWasMeantAndRecordsIt() {
        val skin = skinStore()
        val yesterday = today.minusDays(1)
        val planned = skin.plan(today, 3, WorkSchedule.EMPTY, SeasonalUv).first { it.date == yesterday }
        assertTrue(planned.missed, "yesterday had something on and was not ticked: ${planned.eveningKind}")
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            val line = r.at("1.5.18.1")
            val mark = r.at("1.5.29.2")
            assertTrue(mark.top >= line.top - 1f && mark.bottom <= line.bottom + 1f && mark.width >= 12f, "a mark on the thin rest line: $line $mark")
            r.shot("skin_missed_line")
            r.click(mark.center)
            r.frames(12)
            r.shot("skin_missed_menu")
            r.click(r.at("1.5.29.1").center)
            r.frames(12)
            assertTrue(skin.log.doneOn(yesterday) && skin.log.usedOn(yesterday) == planned.eveningKind, "recorded as it was meant to be: ${skin.log.usedOn(yesterday)}")
            assertNull(r.where("1.5.29.2"), "no mark any more")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aMissedEveningPickedHasTheMarkOnItsOwnRowAndInTheList() {
        val skin = skinStore()
        val threeBack = today.minusDays(3) // Vitamin C chosen, never ticked
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, threeBack) }
        try {
            val pencil = r.at("1.5.7.2")
            val mark = r.at("1.5.29")
            assertTrue(mark.center.y in pencil.top..pencil.bottom && mark.right < pencil.left, "beside Rest on the day's own row: $mark $pencil")
            assertNotNull(r.where("1.5.6.1"), "its tick is still there")
            r.shot("skin_missed_row")
            r.click(mark.center)
            r.frames(12)
            r.click(r.at("1.5.29.1").center)
            r.frames(12)
            assertTrue(skin.log.doneOn(threeBack) && skin.log.usedOn(threeBack) == EveningKind.BRIGHTEN, "recorded from the day's row")
            assertNull(r.where("1.5.29"))
        } finally {
            r.scene.close()
        }
    }

    // ---- one list (2026-12-23: "it's split in two halves … it should have just one date, not see it two times") ----

    @Test fun openedTheCardHasEveryDateOnceInOrder() {
        val skin = skinStore()
        val routine = skin.plan(today, SKIN_WHEEL_AHEAD, WorkSchedule.EMPTY, SeasonalUv)
        for (picked in listOf(today, today.minusDays(3), today.plusDays(2))) {
            for (more in listOf(false, true)) {
                val earlier = skinHistory(routine, skin.log, picked, today)
                val coming = if (more) skinComing(routine, skin.log, picked, today) else emptyList()
                for (above in listOf(earlier, skinSinceLastUsed(earlier))) {
                    val dates = above.map { it.date } + picked + coming.map { it.date }
                    assertEquals(generateSequence(dates.first()) { it.plusDays(1) }.take(dates.size).toList(), dates, "picked $picked, more $more")
                }
            }
        }
        assertEquals(SKIN_AHEAD_ROWS, skinComing(routine, skin.log, today, today).size, "a week of coming evenings with the title pressed")
    }

    @Test fun openedByItsTitleItIsOneListOfOneSizeWithTheSliderDownItsWholeHeight() {
        val skin = skinStore()
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            r.click(r.at("1.5.20").center) // the coming evenings
            r.frames(8)
            val since = skinSinceLastUsed(skinHistory(skin.plan(today, SKIN_WHEEL_AHEAD, WorkSchedule.EMPTY, SeasonalUv), skin.log, today, today)).size
            val opened = r.at("1.5")
            val tonight = r.at("1.5.7.2")
            val coming = r.at("1.5.21")
            assertTrue(coming.top >= tonight.bottom - 1f, "the coming ones follow tonight's row")
            assertNull(r.where("1.5.19"), "and no second block under it")
            val slider = r.at("1.5.28")
            assertTrue(slider.bottom >= coming.bottom - 3f, "the slider runs the whole height of the list, not just its top half: $slider $coming")
            r.click(r.at("1.5.23").center) // back to the earlier ones
            r.frames(8)
            val list = r.at("1.5.24")
            assertEquals((SKIN_HISTORY_ROW_DP * (since + 1 + SKIN_AHEAD_ROWS)).toFloat(), list.height, 1.5f, "the window stays the size it opened at")
            assertEquals(opened.height, r.at("1.5").height, 1.5f, "so the card does not grow")
            val moved = r.at("1.5.7.2")
            assertTrue(moved.top > tonight.top && moved.bottom <= list.bottom + 1f, "gone back: tonight's row is lower in the same list: $tonight -> $moved")
            r.away()
            r.shot("skin_one_list")
        } finally {
            r.scene.close()
        }
    }

    @Test fun thePresentDayReadsTodayAndAnOlderMonthSaysWhichOne() {
        assertEquals("Today", skinDayName(today, today, YearMonth.from(today)))
        assertEquals("Wed 14", skinDayName(today.minusDays(1), today, YearMonth.from(today)))
        assertEquals("31 Aug", skinDayName(LocalDate.of(2026, 8, 31), today, YearMonth.from(today)))
        assertEquals("Today, Fri 16", restDates(listOf(today, today.plusDays(1)), today))
    }

    @Test fun withNoEarlierEveningTheListSaysSo() {
        val file = File(Files.createTempDirectory("a2-skin-history-none").toFile(), "skincare.json")
        file.writeText("""{"startedOn":${today.toEpochDay()},"confirmFrom":${today.toEpochDay()}}""")
        val skin = SkinCareStore(file)
        val r = rig { SkinCareCard(skin, WorkSchedule.EMPTY, SeasonalUv, today, today) }
        try {
            r.click(r.at("1.5.23").center)
            r.frames(6)
            assertNotNull(r.where("1.5.24"), "the list is there, with a line instead of rows")
            assertNull(r.where("1.5.28"), "and no slider, with nothing to go back to")
            assertNotNull(r.where("1.5.7.2"), "tonight's row is unchanged")
        } finally {
            r.scene.close()
        }
    }
}
