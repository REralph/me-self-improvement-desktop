package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.HEADER_MIN_TITLE_SP
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.WeekdayRow
import com.example.a2desktop.ui.fitTitleSp
import com.example.a2desktop.ui.headerFitsBeside
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.EncodedImageFormat

/**
 * The title row at the top of a page, in a narrow window: when the title and its controls don't fit side by side (the Calendar's middle column, between the two
 * side columns, in a window about a thousand pixels wide) the controls go on a line of their own under the title instead of squeezing it into a strip one
 * letter wide, and a title that still doesn't fit is made smaller. In a wide window nothing changes.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PageHeaderTest {
    // ---- the two decisions, as plain numbers ----

    @Test fun titleAndControlsSitSideBySideOnlyWhenBothFit() {
        assertTrue(headerFitsBeside(titleWidth = 190, actionsWidth = 220, gap = 12, maxWidth = 500))
        assertTrue(headerFitsBeside(titleWidth = 190, actionsWidth = 220, gap = 12, maxWidth = 422), "exactly enough room")
        assertTrue(!headerFitsBeside(titleWidth = 190, actionsWidth = 220, gap = 12, maxWidth = 421), "one pixel short")
        assertTrue(!headerFitsBeside(titleWidth = 190, actionsWidth = 220, gap = 12, maxWidth = 241), "the Calendar's middle column in a narrow window")
        assertTrue(headerFitsBeside(titleWidth = 5000, actionsWidth = 0, gap = 12, maxWidth = 100), "no controls: nothing to make room for")
    }

    @Test fun theTitleShrinksToItsLineButNeverBelowTheMinimum() {
        // A title ten pixels wide for every sp.
        val widthAt = { sp: Float -> (sp * 10).toInt() }
        assertEquals(24f, fitTitleSp(widthAt, available = 400, maxSp = 24f, minSp = 14f), "it fits: full size")
        assertEquals(20f, fitTitleSp(widthAt, available = 200, maxSp = 24f, minSp = 14f), "shrunk until it fits")
        assertEquals(20f, fitTitleSp(widthAt, available = 205, maxSp = 24f, minSp = 14f), "the biggest size that fits, not a smaller one")
        assertEquals(14f, fitTitleSp(widthAt, available = 50, maxSp = 24f, minSp = 14f), "never under the minimum")
        assertEquals(HEADER_MIN_TITLE_SP, 14f)
    }

    // ---- on screen ----

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
    }

    private fun rig(width: Int, height: Int = 700, today: LocalDate = LocalDate.of(2026, 11, 20)): Rig {
        val store = DesktopStore(today).also { it.loadSampleData() }
        val dir = Files.createTempDirectory("a2-header-ui").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            A2Theme { A2App(store, link, Page.CALENDAR, dev = dev) }
        }
        return Rig(scene, dev).also { it.settle() }
    }

    private fun Rig.settle(frames: Int = 10) {
        repeat(frames) {
            time += 50_000_000
            scene.render(time).close()
        }
    }

    private fun Rig.where(id: String): Rect? {
        dev.enabled = true
        settle(3)
        val bounds = dev.groups[id]?.bounds
        dev.toggle()
        settle(3)
        return bounds
    }

    /** What is on screen now. */
    private fun Rig.bitmap(): org.jetbrains.skia.Bitmap {
        settle(3)
        time += 50_000_000
        val image = scene.render(time)
        return org.jetbrains.skia.Bitmap.makeFromImage(image).also { image.close() }
    }

    private fun Rig.clickAt(x: Float, y: Float) {
        val at = Offset(x, y)
        time += 100_000_000
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.render(time).close()
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        scene.render(time + 16_000_000).close()
        time += 16_000_000
        settle()
    }

    private fun Rig.shot(name: String) {
        time += 50_000_000
        val image = scene.render(time)
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        image.close()
    }

    @Test fun inAWideWindowTheMonthNameAndItsButtonsShareOneRow() {
        val r = rig(1500)
        try {
            val header = assertNotNull(r.where("1.1"), "the Calendar's page header (PC1.1)")
            val year = assertNotNull(r.where("1.1.1"), "the Year button (PC1.1.1)")
            val life = assertNotNull(r.where("1.1.5"), "the Life button (PC1.1.5)")
            assertTrue(header.height < 90f, "one row: ${header.height} dp tall")
            assertTrue(life.right > header.right - 16f && year.right <= life.left, "Year and Life together at the right end: $year $life in $header")
            assertTrue(year.bottom <= header.bottom + 1f && year.top >= header.top, "inside the header")
            r.shot("header_wide")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theLongDateHeadingStaysBesideTheButtonsAndTheGridDoesNotMove() {
        // 2026-11-20 is a Friday: while November is in view the heading is "Friday 20th November(11)  2026" with the time on the same row.
        val r = rig(1360, 860)
        try {
            val header = assertNotNull(r.where("1.1"), "the Calendar's page header (PC1.1)")
            val year = assertNotNull(r.where("1.1.1"), "the Year button")
            val life = assertNotNull(r.where("1.1.5"), "the Life button")
            val date = assertNotNull(r.where("1.1.4"), "the date")
            val clock = assertNotNull(r.where("1.1.3"), "the time")
            val gridWithLongTitle = assertNotNull(r.where("1.2"), "the month grid").top
            assertTrue(header.height < 90f, "still one row: the buttons did not drop under the heading (${header.height} dp)")
            assertTrue(life.right > header.right - 16f && year.top >= header.top && life.bottom <= header.bottom + 1f, "the buttons are at the right end of the same row")
            assertTrue(date.right <= clock.left && kotlin.math.abs(date.center.y - clock.center.y) < 6f, "the time is on the date's row, after it: $date $clock")
            assertTrue(date.width + clock.width > 200f, "a long heading (${date.width + clock.width} dp wide)")
            assertTrue(clock.right < year.left, "and it ends before the buttons begin: $clock, $year")
            r.shot("header_long_date")
            // Another month has a shorter heading ("December (12) 2026"); the grid must be exactly where it was.
            val middle = assertNotNull(r.where("1.2")).center
            r.scene.sendPointerEvent(PointerEventType.Move, middle)
            r.scene.sendPointerEvent(PointerEventType.Scroll, middle, scrollDelta = Offset(0f, 30f))
            r.settle(30)
            val gridWithShortTitle = assertNotNull(r.where("1.2"), "the month grid").top
            assertEquals(gridWithLongTitle, gridWithShortTitle, 0.5f, "the grid is in the same place under a short heading as under the long one")
            r.shot("header_short_date")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theLongestHeadingThereCanBeStillFitsBesideTheButtonsAtTheSmallestWindow() {
        // Since 2026-12-21 the weekday is in full: "Wednesday 30th September(9)  2026" is the longest the heading gets (2026-09-30 is a Wednesday), and the window cannot be narrower than 1060 dp (Main.kt minimumSize).
        val r = rig(1060, 700, LocalDate.of(2026, 9, 30))
        try {
            val header = assertNotNull(r.where("1.1"), "the Calendar's page header (PC1.1)")
            val year = assertNotNull(r.where("1.1.1"), "the Year button")
            val date = assertNotNull(r.where("1.1.4"), "the date")
            val clock = assertNotNull(r.where("1.1.3"), "the time")
            r.shot("header_longest_date_smallest_window")
            assertTrue(header.height < 90f, "still one row: the buttons did not drop under the heading (${header.height} dp)")
            assertTrue(date.right <= clock.left && kotlin.math.abs(date.center.y - clock.center.y) < 6f, "the time is on the date's row, after it: $date $clock")
            assertTrue(clock.right < year.left, "and it ends before the buttons begin: $clock, $year")
            assertTrue(date.height < 40f, "the date is on one line (${date.height} dp high)")
        } finally {
            r.scene.close()
        }
    }

    @Test fun inANarrowWindowTheButtonsAndTheDateNeverSqueezeOrCoverEachOther() {
        val r = rig(1047) // the window in the screenshot that showed "No-ve-m-be-r" one letter to a line
        try {
            val header = assertNotNull(r.where("1.1"), "the page header")
            val date = assertNotNull(r.where("1.1.4"), "the date")
            val clock = assertNotNull(r.where("1.1.3"), "the time")
            val year = assertNotNull(r.where("1.1.1"), "the Year button")
            val life = assertNotNull(r.where("1.1.5"), "the Life button")
            val grid = assertNotNull(r.where("1.2"), "the month grid")
            r.shot("header_narrow")
            for (part in listOf(date, clock, year, life)) assertTrue(part.left >= header.left && part.right <= header.right + 1f, "inside the header: $part in $header")
            for (words in listOf(date, clock)) assertTrue(words.right <= year.left + 1f || words.bottom <= year.top + 1f, "the buttons are beside the words or under them: $words and $year")
            assertTrue(header.height < 170f, "nothing is broken up letter by letter: the header is ${header.height} dp tall")
            assertTrue(grid.top >= header.bottom - 1f, "the month grid starts under the header")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theWeekdayNamesStayOnOneLineEvenInTheNarrowColumn() {
        // 29 dp a name, as in the narrow middle column: "MON" used to break into "MO" and "N" (a two-line row is over 30 dp tall; one line is about 16).
        var height = 0
        val scene = ImageComposeScene(width = 240, height = 120, density = Density(1f)) {
            A2Theme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.onGloballyPositioned { height = it.size.height }) { WeekdayRow() } }
        }
        try {
            var image: org.jetbrains.skia.Image? = null
            repeat(6) { image?.close(); image = scene.render(it * 50_000_000L) }
            assertTrue(height in 1..24, "the row of weekday names is one line tall: $height dp")
            // ...and the whole name is drawn, not "MO" with the "N" cut off: ink reaches the right-hand end of the first name's 29 dp cell
            // ("MO" alone, centred, would stop about 4 dp short of it).
            val bitmap = org.jetbrains.skia.Bitmap.makeFromImage(image!!)
            var rightmost = -1
            for (x in 0 until 29) for (y in 0 until height) if (((bitmap.getColor(x, y) shr 24) and 0xFF) > 80) rightmost = maxOf(rightmost, x)
            image!!.close()
            assertTrue(rightmost >= 27, "ink reaches x=$rightmost of the first cell: the N of MON is drawn")
        } finally {
            scene.close()
        }
    }

    @Test fun theDateTheTimeAndTheYearAndLifeButtonsAreAllThereInANarrowWindow() {
        // Pressing the date goes to today (2026-12-14); Year and Life are the buttons beside it.
        val r = rig(1047)
        try {
            assertNotNull(r.where("1.1"))
            assertNotNull(r.where("1.1.4"))
            assertNotNull(r.where("1.1.1"))
            assertNotNull(r.where("1.1.5"))
        } finally {
            r.scene.close()
        }
    }
}
