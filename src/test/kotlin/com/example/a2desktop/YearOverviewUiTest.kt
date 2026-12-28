package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.VitaminStore
import com.example.a2desktop.data.sampleSnapshot
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.logic.computeHabitStreaks
import com.example.a2desktop.logic.streakConflictingIds
import com.example.a2desktop.model.Habit
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.habitOverviewNumbers
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The Month Overview (the phone's page 0.7) on the PC, driven for real in a headless window: the month's name and the
 * Year button open it, Back returns to the same month grid, the arrows step the year, and every square of the table
 * holds a neon band in the colours of the habits the store holds for that date, with the small numbers the phone prints.
 */
@OptIn(ExperimentalComposeUiApi::class)
class YearOverviewUiTest {
    private val today = LocalDate.of(2026, 10, 15)

    private class Rig(val store: DesktopStore, val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
        fun settle() { repeat(6) { time += 50_000_000; scene.render(time) } }
        fun bitmap(): Bitmap { settle(); return Bitmap.makeFromImage(scene.render(time + 1_000_000)) }
        fun group(id: String): Rect = dev.groups.getValue(id).bounds
        fun has(id: String): Boolean { settle(); return dev.groups.containsKey(id) }
        fun click(at: Offset) {
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            settle()
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            settle()
        }
        fun hover(at: Offset) { scene.sendPointerEvent(PointerEventType.Move, at); settle() }
    }

    /** The demo data with the Gym habit ending the streak, so there are short runs of it to write (healthy habits keep it since 2026-12-25; ScoringRulesTest has that rule). */
    private fun demoStore() = DesktopStore(today).also { store ->
        val sample = sampleSnapshot(today)
        val streak = sample.habits.first { it.isStreakHabit }.id
        store.applySnapshot(sample.copy(habits = sample.habits.map { if (it.name == "Gym") it.copy(breaksStreakOfHabitId = streak) else it }), fromPhone = false)
    }

    private fun rig(block: (Rig) -> Unit) {
        val store = demoStore()
        val link = LinkController(store, LinkStorage(Files.createTempDirectory("a2-year").toFile()), object : SnapshotSource {
            override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
        }, CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode().also { it.enabled = true }
        val scene = ImageComposeScene(width = 1360, height = 860, density = Density(1f)) {
            A2Theme { A2App(store, link, Page.CALENDAR, vitamins = VitaminStore(null), dev = dev) }
        }
        val r = Rig(store, scene, dev)
        try {
            r.settle()
            block(r)
        } finally {
            scene.close()
        }
    }

    // ---- the table's geometry, from where developer mode says the table is (PC1.10) ----
    private val dateColumn = 28f
    private fun columnWidth(table: Rect) = (table.width - dateColumn - 12f) / 12f
    private fun squareLeft(table: Rect, month: Int) = table.left + dateColumn + 1f + (month - 1) * (columnWidth(table) + 1f)

    /**
     * Where each row really is: the rows share the height equally but are whole pixels, so the first few are a pixel taller than the rest and a fractional formula drifts by several pixels. The rows are found by
     * their grid lines (the white at under half strength along the date column's left edge) in the picture. Index 0 is the header row, 1..31 the dates.
     */
    private class Rows(private val tops: List<Int>, private val bottoms: List<Int>) {
        fun top(day: Int) = tops[day].toFloat()
        fun height(day: Int) = (bottoms[day] - tops[day]).toFloat()
        fun centre(day: Int) = top(day) + height(day) / 2f
    }

    private fun Bitmap.rows(table: Rect): Rows {
        val x = table.left.toInt() + 1 // clear of the date numbers, which are centred in the column
        val lines = (table.top.toInt() until table.bottom.toInt()).filter { y -> close(getColor(x, y) and 0xFFFFFF, 0x737373) }
        assertEquals(31, lines.size, "the table has 31 grid lines between its 32 rows")
        val tops = listOf(table.top.toInt()) + lines.map { it + 1 }
        val bottoms = lines + table.bottom.toInt()
        return Rows(tops, bottoms)
    }

    private fun squareCentre(table: Rect, rows: Rows, date: LocalDate) = Offset(squareLeft(table, date.monthValue) + columnWidth(table) / 2f, rows.centre(date.dayOfMonth))

    private fun Bitmap.rgb(x: Float, y: Float): Int = getColor(x.toInt(), y.toInt()) and 0xFFFFFF

    private fun close(a: Int, b: Int): Boolean =
        listOf(16, 8, 0).all { shift -> kotlin.math.abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)) <= 3 }

    private fun hsb(c: Int): FloatArray = java.awt.Color.RGBtoHSB((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, null)

    /** The habit among [habits] whose colour has the hue nearest to [pixel]'s — a neon band is dimmed and brightened, never recoloured, so its hue is its habit's. */
    private fun nearestHue(pixel: Int, habits: List<Habit>): Habit {
        val hue = hsb(pixel)[0]
        return habits.minBy { habit ->
            val d = kotlin.math.abs(hsb(habit.colorArgb and 0xFFFFFF)[0] - hue)
            minOf(d, 1f - d)
        }
    }

    /** How many pixels of the table are coloured light (a band, its haze or its tube): saturated and not too dark. Grid lines, date numbers and the page are neutral. */
    private fun Bitmap.litPixels(table: Rect): Int {
        var n = 0
        for (x in table.left.toInt() until table.right.toInt()) for (y in table.top.toInt() until table.bottom.toInt()) {
            val c = getColor(x, y) and 0xFFFFFF
            val v = hsb(c)
            if (v[1] > 0.3f && v[2] > 0.3f) n++
        }
        return n
    }

    @Test fun theYearButtonOpensTheOverviewAndBackReturnsToTheSameMonthGridAndTheDateDoesNot() = rig { r ->
        assertTrue(r.has("1.2") && !r.has("1.10"), "the month grid shows to begin with")
        val header = r.group("1.1")
        r.click(Offset(header.left + 40f, header.top + 22f)) // the date: it goes to today (2026-12-14), it no longer opens the year
        assertTrue(r.has("1.2") && !r.has("1.10"), "pressing the date does not open the year")
        val before = r.bitmap()
        val grid = r.group("1.2")

        r.click(r.group("1.1.1").center) // the Year button
        assertTrue(r.has("1.10") && !r.has("1.2"), "the Year button opens the year in place of the month grid")
        assertTrue(r.has("1.9") && r.has("1.11"), "with its header and its colour key")
        r.click(r.group("1.9.4").center) // Back to calendar
        assertTrue(r.has("1.2") && !r.has("1.10"), "Back returns to the month grid")
        val after = r.bitmap()
        for (x in grid.left.toInt() until grid.right.toInt() step 3) for (y in grid.top.toInt() until grid.bottom.toInt() step 3) {
            assertEquals(before.getColor(x, y), after.getColor(x, y), "the same month grid as before at ($x, $y)")
        }
    }

    @Test fun theArrowsStepTheYearAndThisYearComesBack() = rig { r ->
        r.click(r.group("1.1.1").center)
        val thisYear = r.bitmap().litPixels(r.group("1.10"))
        assertTrue(thisYear > 2000, "2026 has coloured bands ($thisYear pixels)")

        r.click(r.group("1.9.1").center) // previous year: 2025, before anything was recorded
        val empty = r.bitmap().litPixels(r.group("1.10")) // a few coloured fringes of the text's anti-aliasing, nothing more
        assertTrue(empty < 200 && thisYear > 10 * empty, "2025 is empty ($empty coloured pixels against $thisYear)")
        r.click(r.group("1.9.3").center) // next year twice: 2026, then 2027 (nothing recorded yet)
        r.click(r.group("1.9.3").center)
        assertEquals(empty, r.bitmap().litPixels(r.group("1.10")), "2027 is as empty as 2025")
        r.click(r.group("1.9.2").center) // This year
        assertEquals(thisYear, r.bitmap().litPixels(r.group("1.10")), "This year is back to 2026")
    }

    @Test fun everySquareHasTheColoursOfTheHabitsRecordedOnThatDateSideBySide() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val shot = r.bitmap()
        val rows = shot.rows(table)
        val linked = r.store.habits.filter { it.linkedToCalendar }
        var painted = 0
        var severalHabits = 0
        var day = LocalDate.of(2026, 1, 1)
        while (day.year == 2026) {
            val date = day
            val habits = linked.filter { it.id in r.store.habitsOn(date) }
            val left = squareLeft(table, date.monthValue)
            val y = rows.centre(date.dayOfMonth)
            val width = columnWidth(table)
            if (habits.isEmpty()) {
                assertTrue(hsb(shot.rgb(left + width / 2f, y))[1] < 0.2f, "$date has no habit, so no colour")
            } else {
                painted++
                if (habits.size > 1) severalHabits++
                habits.forEachIndexed { i, habit ->
                    // In the middle of the habit's share of the width, just inside the tube, in the light falling in from it: dimmer than the tube, but the habit's own hue.
                    val x = left + (i + 0.5f) * width / habits.size
                    val sample = shot.rgb(x, rows.top(date.dayOfMonth) + 5f)
                    assertTrue(hsb(sample)[1] > 0.2f, "$date part ${i + 1} of ${habits.size} is coloured")
                    assertEquals(habit.id, nearestHue(sample, linked).id, "$date part ${i + 1} of ${habits.size} is ${habit.name}'s colour")
                }
            }
            day = date.plusDays(1)
        }
        assertTrue(painted > 40, "enough painted days to mean something ($painted)")
        assertTrue(severalHabits >= 2, "and some with several habits side by side ($severalHabits)")
        // A date that does not exist in a month stays empty: 30 February, and the 31st of September.
        listOf(LocalDate.of(2026, 3, 1) to 30, LocalDate.of(2026, 9, 1) to 31).forEach { (month, nonexistent) ->
            val x = squareLeft(table, month.monthValue) + columnWidth(table) / 2f
            assertTrue(hsb(shot.rgb(x, rows.centre(nonexistent)))[1] < 0.2f, "${month.month} $nonexistent does not exist")
        }
    }

    @Test fun aSquareIsFilledAllTheWayWithItsColourAndGlowsInTheMiddle() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val shot = r.bitmap()
        val rows = shot.rows(table)
        val linked = r.store.habits.filter { it.linkedToCalendar }
        val streak = r.store.streakHabit!!
        val lone = generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2026 }
            .filter { r.store.habitsOn(it).let { ids -> streak.id in ids && ids.count { id -> r.store.habits.first { h -> h.id == id }.linkedToCalendar } == 1 } }
            .filter { numbersOf(r.store, it).isEmpty() }.toList()
        assertTrue(lone.size > 10, "plenty of plain streak squares to look at (${lone.size})")
        fun brightness(c: Int): Float = hsb(c)[2]
        val date = lone.first()
        val left = squareLeft(table, date.monthValue)
        val width = columnWidth(table)
        val centreX = left + width / 2f
        val top = rows.top(date.dayOfMonth)
        val centreY = rows.centre(date.dayOfMonth)
        val page = brightness(shot.rgb(squareLeft(table, 12) + width / 2f, centreY)) // an empty square in December: the page itself
        val tube = brightness(shot.rgb(centreX, top + 2.5f)) // on the tube, its white-hot hairline
        assertTrue(tube > 0.6f, "the tube is bright ($tube)")
        // 2026-12-08, "fill it up all the way": right across the middle of the square, end to end, the colour is there — strong, in the habit's hue, with no gap and no see-through stretch.
        var x = left + 4f
        while (x < left + width - 4f) {
            val c = shot.rgb(x, centreY)
            assertTrue(brightness(c) > page + 0.35f, "filled at ${x - left} of $width (${brightness(c)} against $page for the page)")
            assertTrue(hsb(c)[1] > 0.4f, "with colour, not grey, at ${x - left} (${hsb(c)[1]})")
            assertEquals(streak.id, nearestHue(c, linked).id, "in the habit's own colour at ${x - left}")
            x += 2f
        }
        // "so that even in the middle section it has that neon effect": the very middle is lit brighter than half way to the end.
        // (Measured as how light it looks: the habit's strongest channel is already full in the middle, so "brightness" alone would not tell them apart.)
        fun light(c: Int): Float = (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f
        val middle = light(shot.rgb(centreX, centreY))
        val aside = light(shot.rgb(left + width * 0.14f, centreY))
        assertTrue(middle > aside + 0.06f, "the middle glows ($middle against $aside nearer the end)")
        // The two thin lines that used to stand at each end are gone: no step in brightness where they were.
        val atLine = brightness(shot.rgb(left + 11.6f, centreY))
        val beside = brightness(shot.rgb(left + 9.4f, centreY))
        assertTrue(kotlin.math.abs(atLine - beside) < 0.08f, "no line at the old place ($atLine against $beside)")
    }

    @Test fun severalHabitsInADayShareOneTubeWithNoBlackLineBetweenThemAndTheColourRunsFromOneToTheNext() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val shot = r.bitmap()
        val rows = shot.rows(table)
        val linked = r.store.habits.filter { it.linkedToCalendar }
        val several = days2026().filter { d -> linked.count { it.id in r.store.habitsOn(d) } >= 2 }
        assertTrue(several.size >= 2, "the demo year has days with several habits (${several.size})")
        fun brightness(c: Int): Float = hsb(c)[2]
        several.forEach { date ->
            val habits = linked.filter { it.id in r.store.habitsOn(date) }
            val left = squareLeft(table, date.monthValue)
            val width = columnWidth(table)
            val top = rows.top(date.dayOfMonth)
            // Along the top of the tube, from near one end to near the other, nothing is dark: no gap where the habits meet (they used to be two tubes with a black line between them).
            var x = left + 8f
            while (x < left + width - 8f) {
                assertTrue(brightness(shot.rgb(x, top + 2.5f)) > 0.35f, "$date: the tube is unbroken at x = ${x - left} of $width (${habits.joinToString { it.name }})")
                x += 3f
            }
            // The same on the bottom run of the tube.
            val bottom = top + rows.height(date.dayOfMonth) - 3.5f
            val mid = left + width / 2f
            assertTrue(brightness(shot.rgb(mid, bottom)) > 0.35f, "$date: and under the middle too")
            // 2026-12-08, "half on one side and half the other side": across the middle of the square each habit fills its own part, right up to near the join, with nothing dark between them.
            val centreY = rows.centre(date.dayOfMonth)
            habits.forEachIndexed { i, habit ->
                val part = width / habits.size
                for (at in listOf(0.2f, 0.3f)) {
                    // Away from the number, which sits in the middle of the part, from each side of it.
                    for (place in listOf(left + part * (i + at), left + part * (i + 1f - at))) {
                        val c = shot.rgb(place, centreY)
                        assertTrue(brightness(c) > 0.45f, "$date: ${habit.name}'s part is filled at ${place - left} of $width (${brightness(c)})")
                        assertEquals(habit.id, nearestHue(c, linked).id, "$date: ${habit.name}'s part is its own colour at ${place - left} of $width")
                    }
                }
            }
            var across = left + 4f
            while (across < left + width - 4f) {
                assertTrue(brightness(shot.rgb(across, centreY)) > 0.35f, "$date: no dark line across the middle at ${across - left} of $width")
                across += 2f
            }
            // The colour runs from the first habit's to the last one's: each end of the light has its own habit's hue.
            val first = nearestHue(shot.rgb(left + width * 0.5f / habits.size, top + 5f), linked)
            val last = nearestHue(shot.rgb(left + width * (habits.size - 0.5f) / habits.size, top + 5f), linked)
            assertEquals(habits.first().id, first.id, "$date: it starts in ${habits.first().name}'s colour")
            assertEquals(habits.last().id, last.id, "$date: and ends in ${habits.last().name}'s")
        }
    }

    @Test fun pointingAtADayReadsItOutInTheHeaderAndLeavingTheTableClearsIt() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val header = r.group("1.9")
        val quiet = r.bitmap()
        val day = LocalDate.of(2026, 10, 12)
        val rows = quiet.rows(table)
        r.hover(squareCentre(table, rows, day))
        val pointing = r.bitmap()
        var headerChanged = 0
        for (x in header.left.toInt() until header.left.toInt() + 400) for (y in header.top.toInt() until header.bottom.toInt()) {
            if (quiet.getColor(x, y) != pointing.getColor(x, y)) headerChanged++
        }
        assertTrue(headerChanged > 100, "the header now reads the day out ($headerChanged pixels changed)")
        // The outline is pure white, which the grid lines (white at under half strength) never are.
        val left = squareLeft(table, day.monthValue)
        val y = rows.centre(day.dayOfMonth)
        fun whiteNearLeftEdge(shot: Bitmap) = (-1..3).any { dx -> close(shot.rgb(left + dx, y), 0xFFFFFF) }
        assertTrue(whiteNearLeftEdge(pointing), "the square is outlined in white while pointed at")
        assertFalse(whiteNearLeftEdge(quiet), "and was not before")

        r.hover(Offset(5f, 5f)) // off the table
        val away = r.bitmap()
        for (x in header.left.toInt() until header.left.toInt() + 400 step 2) for (y in header.top.toInt() until header.bottom.toInt()) {
            assertEquals(quiet.getColor(x, y), away.getColor(x, y), "the header reads as before at ($x, $y)")
        }
    }

    // ---- the small numbers: the streak habit's run lengths AND every other habit's days-since-previous, as on the phone ----

    /** The numbers the phone's rule gives for [date], for the habits the table paints (the linked ones): habit id -> number. */
    private fun numbersOf(store: DesktopStore, date: LocalDate): Map<Long, Int> {
        val linked = store.habits.filter { it.linkedToCalendar }.map { it.id }.toSet()
        return habitOverviewNumbers(store.recordedDatesPerHabit(), store.streakHabit?.id, date.year, store.today)[date].orEmpty().filterKeys { it in linked }
    }

    private fun days2026() = generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2026 }.toList()

    /** The white writing inside a square, clear of its rim: how many pixels of it, and how wide it is (0 when there is none). The numbers are the only near-white in a band's middle — the fill and its glow keep their colour, and the tube's hot core is on the rim. */
    private class Ink(val pixels: Int, val width: Int)

    private fun Bitmap.inkIn(table: Rect, rows: Rows, date: LocalDate): Ink {
        val left = squareLeft(table, date.monthValue)
        val top = rows.top(date.dayOfMonth)
        var n = 0
        var minX = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        for (x in (left + 16f).toInt() until (left + columnWidth(table) - 16f).toInt()) {
            for (y in (top + 6f).toInt() until (top + rows.height(date.dayOfMonth) - 6f).toInt()) {
                val c = getColor(x, y)
                if (listOf(16, 8, 0).all { ((c shr it) and 0xFF) >= 0xC8 }) { n++; minX = minOf(minX, x); maxX = maxOf(maxX, x) }
            }
        }
        return Ink(n, if (n == 0) 0 else maxX - minX + 1)
    }

    @Test fun everyNumberThePhoneShowsIsWrittenOnItsSquareAndNoOtherSquareHasOne() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val shot = r.bitmap()
        val rows = shot.rows(table)
        var withNumber = 0
        for (day in days2026()) {
            val wanted = numbersOf(r.store, day).size
            val ink = shot.inkIn(table, rows, day).pixels
            if (wanted > 0) {
                withNumber++
                assertTrue(ink > 3, "$day has $wanted number(s), so there is writing on it ($ink pixels)")
            } else {
                assertEquals(0, ink, "$day has no number, so no writing")
            }
        }
        assertTrue(withNumber >= 20, "the demo year has plenty of numbers ($withNumber squares)")
    }

    @Test fun theOtherHabitsGetTheirDaysSincePreviousNumbersToo() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val shot = r.bitmap()
        val rows = shot.rows(table)
        val streakId = r.store.streakHabit!!.id
        // The bug this guards: the PC used to number only the streak habit's runs, while the phone numbers every habit.
        val others = days2026().filter { day -> numbersOf(r.store, day).keys.any { it != streakId } }
        assertTrue(others.size >= 5, "the demo year has numbers for habits other than the streak habit (${others.size} squares)")
        others.forEach { day -> assertTrue(shot.inkIn(table, rows, day).pixels > 3, "$day: a number for a habit that is not the streak habit is written on its square") }
    }

    @Test fun aSingleDaySquareAndTheDayAfterAHabitHaveNoNumberBecauseThePhonePrintsNoOne() = rig { r ->
        val streakId = r.store.streakHabit!!.id
        val numbers = habitOverviewNumbers(r.store.recordedDatesPerHabit(), streakId, 2026, today)
        assertTrue(numbers.values.all { byHabit -> byHabit.values.all { it >= 2 } }, "no number is below 2")
        // A streak day that is a run of one: the run ends there, but a 1 is not printed.
        val single = days2026().firstOrNull { d -> !d.isAfter(today) && streakId in r.store.habitsOn(d) && streakId !in r.store.habitsOn(d.minusDays(1)) && streakId !in r.store.habitsOn(d.plusDays(1)) }
        assertTrue(single != null && numbers[single]?.containsKey(streakId) != true, "a run of one day has no number ($single)")
        r.click(r.group("1.1.1").center)
        assertEquals(0, r.bitmap().let { it.inkIn(r.group("1.10"), it.rows(r.group("1.10")), single!!) }.pixels, "and nothing is written on it")
    }

    @Test fun aLongerRunHasMoreDigitsThanAShorterOne() = rig { r ->
        r.click(r.group("1.1.1").center)
        val table = r.group("1.10")
        val shot = r.bitmap()
        val rows = shot.rows(table)
        val streakId = r.store.streakHabit!!.id
        val lengths = days2026().mapNotNull { d -> numbersOf(r.store, d)[streakId]?.let { d to it } }.toMap()
        val twoDigits = lengths.filterValues { it >= 10 }.keys
        val oneDigit = lengths.filterValues { it < 10 }.keys
        assertTrue(twoDigits.isNotEmpty() && oneDigit.isNotEmpty(), "the demo year has a 10+ day run and shorter ones ($lengths)")
        val widest = oneDigit.maxOf { shot.inkIn(table, rows, it).width }
        val narrowest = twoDigits.minOf { shot.inkIn(table, rows, it).width }
        assertTrue(narrowest > widest, "a number of two digits is wider ($narrowest px) than any of one digit ($widest px)")
    }

    @Test fun theStreakNumbersAreTheSameRunLengthsThePhonesMathsGives() {
        val store = demoStore()
        val streak = store.streakHabit!!
        val start = store.earliestTracked!!
        val byDate = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.associateWith { store.habitsOn(it) }
        val streaks = computeHabitStreaks(byDate, streak.id, store.habits.streakConflictingIds(streak.id))
        assertTrue(streaks.size >= 8)
        val expected = streaks.filter { it.end.year == 2026 && it.lengthDays >= 2 }.associate { it.end to it.lengthDays.toInt() }
        val actual = habitOverviewNumbers(store.recordedDatesPerHabit(), streak.id, 2026, today).mapNotNull { (d, byHabit) -> byHabit[streak.id]?.let { d to it } }.toMap()
        assertEquals(expected, actual)
    }

    @Test fun theRecordedDatesAreEveryDayAHabitWasLoggedAndTheStreakHabitsDerivedDays() {
        val store = DesktopStore(today).also { it.loadSampleData() }
        val streak = store.streakHabit!!
        val recorded = store.recordedDatesPerHabit()
        val gym = store.habits.first { it.name == "Gym" }
        assertEquals(store.logs.filterValues { gym.id in it }.keys.sorted(), recorded[gym.id], "an ordinary habit: the days it was logged, oldest first")
        val derived = recorded.getValue(streak.id)
        assertTrue(derived.isNotEmpty() && derived.all { !it.isAfter(today) } && derived == derived.sorted(), "the streak habit: its derived days, none after today")
        assertTrue(derived.all { streak.id in store.habitsOn(it) }, "each of them is a day the Calendar paints it on")
        assertTrue(store.logs.keys.filter { !it.isBefore(store.earliestTracked!!) && !it.isAfter(today) }.all { day -> (streak.id in store.habitsOn(day)) == (day in derived) }, "and every day it is painted on is in the list")
    }

    // ---- a picture, for looking at ----

    @Test fun savesAPictureOfTheNeonYear() = rig { r ->
        r.click(r.group("1.1.1").center)
        File("build/test-shots").also { it.mkdirs() }.resolve("year_neon_pc.png").writeBytes(Image.makeFromBitmap(r.bitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}
