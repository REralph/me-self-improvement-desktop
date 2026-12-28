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
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.Page
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The Calendar's month grid as a smooth scroll (PC1.2.1 is the weeks): it rests on a month with that month's first week at the top, the mouse wheel moves it down through the months a
 * little at a time (not a row or a month at a time), the title follows, the arrows and Today bring it back to a month, and where a month begins a white neon staircase line runs along
 * the cell edges. Positions come from the group's bounds and the grid's own spacing (six rows fill the height with 6 dp between them, seven columns the width).
 */
@OptIn(ExperimentalComposeUiApi::class)
class MonthScrollUiTest {
    private val today = LocalDate.of(2026, 11, 11) // a Wednesday: November 2026 rests with Mon 26 Oct at the top (1 Nov is a Sunday)

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
    }

    /** [day] is the day the app takes for today: the grid opens on its month. */
    private fun rig(height: Int = 900, day: LocalDate = today): Rig {
        val store = DesktopStore(day)
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = day.toEpochDay(), deviceName = "Phone"))
        val dir = Files.createTempDirectory("a2-month-scroll").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val scene = ImageComposeScene(width = 1360, height = height, density = Density(1f)) { A2Theme { A2App(store, link, Page.CALENDAR, dev = dev) } }
        return Rig(scene, dev).also { it.settle() }
    }

    private fun Rig.settle(frames: Int = 16): Image {
        var image: Image? = null
        repeat(frames) {
            time += 50_000_000
            image?.close()
            image = scene.render(time)
        }
        return image!!
    }

    private fun Rig.where(id: String): Rect? {
        dev.enabled = true
        settle(3)
        val bounds = dev.groups[id]?.bounds
        dev.toggle()
        settle(3)
        return bounds
    }

    private fun Rig.click(at: Offset) {
        time += 100_000_000
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.render(time).close()
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        scene.render(time + 16_000_000).close()
        time += 16_000_000
        settle()
    }

    private fun Rig.wheel(at: Offset, notches: Float) {
        time += 20_000_000
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, notches))
        time += 16_000_000
        scene.render(time).close()
        settle()
    }

    private fun Rig.pointerAway() {
        scene.sendPointerEvent(PointerEventType.Move, Offset(5f, 880f))
        settle(2)
    }

    private fun Rig.shot(name: String) {
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(settle().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun Image.toBitmap(): Bitmap = Bitmap.makeFromImage(this)

    private fun Bitmap.differs(other: Bitmap, area: Rect): Boolean {
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) if (getColor(x, y) != other.getColor(x, y)) return true
        return false
    }

    // The month wheel (PC1.18), a card that came up under the Supplements while the grid scrolled and folded them down to make room, was taken off on 2026-12-09.
    @Test fun scrollingTheMonthsBringsNoCardUpAndFoldsNothing() {
        val before = System.getProperty("a2desktop.cards")
        System.setProperty("a2desktop.cards", "minimised") // cards that fold, with an arrow
        try {
            val r = rig(height = 1000)
            try {
                r.click(assertNotNull(r.where("1.8.12"), "the Supplements arrow").center)
                assertNotNull(r.where("1.8.1"), "the Supplements list is open")
                val supplements = assertNotNull(r.where("1.8"))
                val skin = assertNotNull(r.where("1.5"))
                r.wheel(assertNotNull(r.where("1.2.1")).center, 3f)
                assertEquals(null, r.where("1.18"), "no month wheel comes up")
                assertNotNull(r.where("1.8.1"), "the Supplements stay open")
                assertEquals(supplements, r.where("1.8"), "as they were")
                assertEquals(skin, r.where("1.5"), "and the Skin care has not moved")
            } finally {
                r.scene.close()
            }
        } finally {
            if (before == null) System.clearProperty("a2desktop.cards") else System.setProperty("a2desktop.cards", before)
        }
    }

    // ---- the grid's geometry: six rows with 6 dp between them fill its height, seven columns its width ----

    private val gap = 6f

    private fun Rect.rowHeight() = (height - 5 * gap) / 6f
    private fun Rect.cellWidth() = (width - 6 * gap) / 7f

    /** The middle of column [col] (0 = Monday). */
    private fun Rect.colX(col: Int) = left + col * (cellWidth() + gap) + cellWidth() / 2f

    /** The y of the middle of the gap just below row [row] (0..4), where a line between two rows runs. */
    private fun Rect.gapBelow(row: Int) = top + (row + 1) * (rowHeight() + gap) - gap / 2f

    /**
     * Whether a pixel is the core of the neon line: the line is a pale cold white at half brightness — so every channel is well up and they are close together (a grey-white) — which nothing else in the
     * grid's gaps is (the card behind is nearly black, and the cells' own colours are not in the gaps).
     */
    private fun isLinePixel(c: Int): Boolean {
        val red = (c shr 16) and 0xFF
        val green = (c shr 8) and 0xFF
        val blue = c and 0xFF
        return minOf(red, green, blue) >= 90 && maxOf(red, green, blue) - minOf(red, green, blue) <= 45
    }

    /** Whether the neon line passes through (x, y): one of the pixels within two either side of y is the line's white. */
    private fun Bitmap.lineAt(x: Float, y: Float): Boolean = (-2..2).any { d -> isLinePixel(getColor(x.toInt(), (y + d).toInt())) }

    /** The line at [y], or — where it parts round a month's name (2026-12-13) — its two halves, over and under the name's box. */
    private fun Bitmap.lineOrBoxAt(x: Float, y: Float): Boolean {
        val half = com.example.a2desktop.ui.MONTH_LABEL_HALF_DP.toFloat()
        return lineAt(x, y) || (lineAt(x, y - half) && lineAt(x, y + half))
    }

    private fun Rig.pressToday() = click(where("1.1.4")!!.center) // the date in the page header goes to today

    // ---- at rest ----

    @Test fun theGridRestsOnTheCurrentMonthWithItsFirstWeekAtTheTopAndSixRowsFillingTheHeight() {
        val r = rig()
        try {
            val grid = assertNotNull(r.where("1.2.1"), "the scrolling weeks (PC1.2.1)")
            val month = assertNotNull(r.where("1.2"), "the month grid (PC1.2), the weekday names and the weeks")
            assertTrue(grid.top >= month.top && grid.bottom <= month.bottom + 0.5f, "the weeks are inside the month grid")
            assertTrue(grid.width > 500f && grid.height > 400f, "a big area: ${grid.width} x ${grid.height}")
            r.shot("month_scroll_rest")
        } finally {
            r.scene.close()
        }
    }

    @Test fun whereANewMonthBeginsAWhiteNeonStaircaseRunsAlongTheCellEdges() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val bitmap = r.settle().toBitmap()
            // 1 Nov is a Sunday (column 6 of the first row, Mon 26 Oct to Sun 1 Nov): the line runs along the bottom of the October days to its left.
            (0..5).forEach { assertTrue(bitmap.lineAt(grid.colX(it), grid.gapBelow(0)), "under row 0, column $it: the end of the line below the October days") }
            assertFalse(bitmap.lineAt(grid.colX(6), grid.gapBelow(0)), "but not under the 1st itself, which is the first day of the new month")
            // 1 December is a Tuesday (column 1 of the last row, Mon 30 Nov to Sun 6 Dec): the line runs along the top of December's days, to the right of the 1st.
            (1..6).forEach { assertTrue(bitmap.lineAt(grid.colX(it), grid.gapBelow(4)), "above row 5, column $it: the top of the December days") }
            assertFalse(bitmap.lineAt(grid.colX(0), grid.gapBelow(4)), "but not above Mon 30 Nov, which is still November")
            // And nowhere else between the rows.
            listOf(1, 2, 3).forEach { gapRow -> (0..6).forEach { assertFalse(bitmap.lineAt(grid.colX(it), grid.gapBelow(gapRow)), "no line between rows $gapRow and ${gapRow + 1}, column $it") } }
        } finally {
            r.scene.close()
        }
    }

    @Test fun theStaircaseStepsDownTheEdgeBetweenTheLastDayOfOneMonthAndTheFirstOfTheNext() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val bitmap = r.settle().toBitmap()
            // December begins on a Tuesday in the last row: the vertical part of the line is the gap between Monday (30 Nov) and Tuesday (1 Dec) in that row.
            val rowTop = grid.top + 5 * (grid.rowHeight() + gap)
            val edgeX = grid.left + 1 * (grid.cellWidth() + gap) - gap / 2f
            val middleOfRow = rowTop + grid.rowHeight() / 2f
            val onLine = (-2..2).any { d -> isLinePixel(bitmap.getColor((edgeX + d).toInt(), middleOfRow.toInt())) }
            assertTrue(onLine, "the neon line goes down between Mon 30 Nov and Tue 1 Dec")
            val nextEdge = grid.left + 3 * (grid.cellWidth() + gap) - gap / 2f
            val offLine = (-2..2).none { d -> isLinePixel(bitmap.getColor((nextEdge + d).toInt(), middleOfRow.toInt())) }
            assertTrue(offLine, "and nowhere else down that row")
        } finally {
            r.scene.close()
        }
    }

    // ---- scrolling ----

    @Test fun theWheelScrollsAFractionOfARowAtATimeNotAWholeRowOrMonth() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val before = r.settle().toBitmap()
            // The December line sits in the gap above the last row, over columns 1..6: find where it is, then wheel one notch and find it again.
            fun lineY(bitmap: Bitmap): Float? {
                val from = (grid.top + grid.rowHeight() * 3.5f).toInt()
                val to = (grid.bottom - 2f).toInt()
                return (from..to).firstOrNull { y -> (2..6).count { bitmap.lineAt(grid.colX(it), y.toFloat()) } >= 4 && (2..6).count { bitmap.lineAt(grid.colX(it), y.toFloat() + 5f) } < 4 }?.toFloat()
            }
            val start = assertNotNull(lineY(before), "the December line is in view")
            r.wheel(grid.center, 1f)
            r.pointerAway()
            val after = assertNotNull(lineY(r.settle().toBitmap()), "and still in view one notch later")
            val moved = start - after
            assertTrue(moved > 0f, "one notch down moved the weeks up: $start -> $after")
            assertTrue(moved < grid.rowHeight(), "by less than a whole row (${grid.rowHeight()}): $moved — a smooth scroll, not a row at a time")
        } finally {
            r.scene.close()
        }
    }

    @Test fun scrollingFarDownMovesTheTitleOnThroughTheMonthsAndTodayBringsItStraightBack() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            val header = r.where("1.1")!!.let { Rect(it.left, it.top + 2f, it.left + 212f, it.top + 42f) } // just the month's name (about 200 wide), not the buttons beside it
            r.pointerAway()
            val rest = r.settle().toBitmap()
            r.wheel(grid.center, 400f)
            r.pointerAway()
            val far = r.settle().toBitmap()
            assertTrue(rest.differs(far, header), "the month in the title has moved on with the scroll")
            assertTrue(rest.differs(far, grid), "and the weeks have moved a long way")
            r.pressToday()
            r.pointerAway()
            val again = r.settle().toBitmap()
            assertFalse(rest.differs(again, grid), "Today brings the grid back to November 2026 exactly as it was")
            assertFalse(rest.differs(again, header), "and the title with it")
        } finally {
            r.scene.close()
        }
    }
    @Test fun theNeonLineIsThePhonesThinWhiteRimWithASoftHazeThatFadesAwayEvenlyOnBothSides() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val bitmap = r.settle().toBitmap()
            // Down a column through the line under the first row (a gap with nothing else in it): the blue channel (the brightest of a cold white's three) of every pixel across it.
            val x = grid.colX(2).toInt()
            val centre = grid.gapBelow(0).toInt()
            fun blueOf(y: Int): Int = bitmap.getColor(x, y) and 0xFF
            // (Seven pixels each way: the cells beside the line keep 3 + MONTH_LINE_MARGIN_DP clear of it since 2026-12-01, so the next cell's own edge starts at 8.)
            val rows = (centre - 7)..(centre + 7)
            val brightest = rows.maxOf { blueOf(it) }
            val top = rows.first { blueOf(it) == brightest }
            val bottom = rows.last { blueOf(it) == brightest }
            assertTrue(brightest in 100..200, "the rim is at half brightness (its blue channel tops out at $brightest of 255, not full)")
            assertTrue(rows.count { isLinePixel(bitmap.getColor(x, it)) } in 1..3, "the bright rim is a pixel or two across")
            // Away from the rim the light only ever gets fainter, and it is gone within a few pixels, on both sides: the phone's stack of strokes (NeonDivider.kt), 7 dp across at its widest.
            val above = (top downTo rows.first).map { blueOf(it) }
            val below = (bottom..rows.last).map { blueOf(it) }
            for ((name, side) in listOf("above" to above, "below" to below)) {
                side.zipWithNext().forEach { (near, far) -> assertTrue(far <= near, "the haze never brightens away from the line ($name: $side)") }
                assertTrue(side.drop(1).count { it >= 25 } in 1..3, "a soft haze beside the rim (blue 25 or more on ${side.drop(1).count { it >= 25 }} rows $name: $side)")
                assertTrue(side.last() < 20, "to next to nothing before the next row's cells ($name: ${side.last()})")
            }
        } finally {
            r.scene.close()
        }
    }

    @Test fun theNeonLineNeverLeavesTheGridWhateverRowTheMonthBeginsIn() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            val header = r.where("1.1")!!
            // Between the heading and the little room kept above the grid for a month's name (the weekday names) nothing ever changes: a line drawn outside the grid, in a row half scrolled out of view, would.
            // (The heading's white glow reaches a little below its box, and its date turns to the month's name as other months are scrolled to: start under that.)
            val strip = Rect(grid.left, header.bottom + 18f, grid.right, grid.top - com.example.a2desktop.ui.MONTH_LABEL_HALF_DP - gap)
            assertTrue(strip.height >= 3f, "there is something above the grid to look at: $strip")
            r.pointerAway()
            val rest = r.settle().toBitmap()
            listOf(2f, 3f, 5f, 4f, 6f, 9f, 7f, 11f, 13f, 17f, 23f, 31f).forEach { notches ->
                r.wheel(grid.center, notches)
                r.pointerAway()
                val now = r.settle().toBitmap()
                val spot = (strip.top.toInt() until strip.bottom.toInt()).flatMap { y -> (strip.left.toInt() until strip.right.toInt()).map { x -> x to y } }.firstOrNull { (x, y) -> now.getColor(x, y) != rest.getColor(x, y) }
                assertEquals(null, spot, "after $notches more notches: something was drawn above the grid (grid top ${grid.top}, strip $strip)")
            }
        } finally {
            r.scene.close()
        }
    }

    @Test fun scrollingUpGoesBackThroughEarlierMonthsAndTheEndsOfTheGridAreSafe() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val rest = r.settle().toBitmap()
            r.wheel(grid.center, -20_000f) // far past the first week of the grid (five years back)
            r.pointerAway()
            val top = r.settle().toBitmap()
            assertTrue(rest.differs(top, grid), "the weeks moved right back to the start of the grid")
            r.wheel(grid.center, 40_000f) // and far past the last
            r.pointerAway()
            val bottom = r.settle().toBitmap()
            assertTrue(top.differs(bottom, grid), "then all the way to the other end")
            r.pressToday()
            r.pointerAway()
            assertFalse(rest.differs(r.settle().toBitmap(), grid), "and Today still brings it home")
        } finally {
            r.scene.close()
        }
    }

    // ---- other months (the arrows went on 2026-12-13: these open the app with a day of that month as today) ----

    @Test fun aMonthThatBeginsOnATuesdayHasItsLineAboveItsDaysAndUnderTheLastOfTheMonthBefore() {
        val r = rig(day = LocalDate.of(2026, 12, 15))
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val december = r.settle().toBitmap()
            // December 2026 rests with Mon 30 Nov at the top: the 1st is a Tuesday (column 1), so the line runs along the top of the first row over columns 1..6 (just above the grid)
            // and along the bottom of it under the Monday.
            val above = grid.top - gap / 2f
            (1..6).forEach { assertTrue(december.lineOrBoxAt(grid.colX(it), above), "the top of December's days, column $it") }
            assertTrue(december.lineOrBoxAt(grid.colX(0), grid.gapBelow(0)), "and under Mon 30 Nov, the last of November")
            r.shot("month_scroll_december")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aMonthThatBeginsOnAMondayHasTheLineStraightAcrossTheTopOfItsFirstRow() {
        val r = rig(day = LocalDate.of(2027, 2, 15)) // 1 February 2027 is a Monday
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val february = r.settle().toBitmap()
            val above = grid.top - gap / 2f
            (0..6).forEach { assertTrue(february.lineOrBoxAt(grid.colX(it), above), "straight across the top of the first row, column $it") }
            (0..6).forEach { assertFalse(february.lineAt(grid.colX(it), grid.gapBelow(0)), "and nothing under the first row, column $it: the whole row is February") }
        } finally {
            r.scene.close()
        }
    }

    @Test fun everyDayIsDrawnAtFullBrightnessEvenThoseOfTheMonthBeforeAndAfter() {
        val r = rig()
        try {
            val grid = r.where("1.2.1")!!
            r.pointerAway()
            val bitmap = r.settle().toBitmap()
            fun brightest(col: Int, row: Int): Int {
                val left = grid.left + col * (grid.cellWidth() + gap) + 7f
                val top = grid.top + row * (grid.rowHeight() + gap) + 7f
                var best = 0
                for (y in top.toInt() until (top + 22f).toInt()) for (x in left.toInt() until (left + 24f).toInt()) {
                    val c = bitmap.getColor(x, y)
                    best = maxOf(best, ((c shr 16) and 0xFF), ((c shr 8) and 0xFF), c and 0xFF)
                }
                return best
            }
            val oct26 = brightest(0, 0) // Mon 26 Oct: November's first row holds the end of October, which used to be dimmed
            val nov3 = brightest(1, 1)
            assertTrue(oct26 >= 200 && nov3 >= 200, "both day numbers are bright: 26 Oct $oct26, 3 Nov $nov3")
            assertTrue(kotlin.math.abs(oct26 - nov3) <= 25, "and as bright as each other: no day is faded for belonging to the month before")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aDayInWeeksScrolledToCanBePickedAndTheDateInThePageHeaderFollows() {
        val r = rig(height = 1300)
        try {
            val grid = r.where("1.2.1")!!
            val date = Regex("""(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday) \d{1,2}(st|nd|rd|th) [A-Z][a-z]+\(\d{1,2}\)  202\d""") // the page header's (PC1.1.4)
            assertTrue(r.scene.texts().any { date.matches(it) && it.startsWith("Wednesday 11th") }, "to begin with the header says today")
            r.wheel(grid.center, 30f)
            r.click(Offset(grid.colX(1), grid.top + 2 * (grid.rowHeight() + gap) + grid.rowHeight() / 2f))
            r.pointerAway()
            r.settle()
            assertTrue(r.scene.texts().any { date.matches(it) && it.startsWith("Tuesday ") }, "the header names the day picked in the scrolled weeks, a Tuesday: ${r.scene.texts().filter { date.matches(it) }}")
        } finally {
            r.scene.close()
        }
    }
}
