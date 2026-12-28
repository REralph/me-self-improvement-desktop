package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DayOffTimerStore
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
import com.example.a2desktop.ui.LEFT_LINE_DP
import com.example.a2desktop.ui.NAV_BAR_DP
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.RIGHT_LINE_DP
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The Calendar without boxes (2026-12-08): white neon lines, the phone's, divide it — an upright one each side of the month grid, one between every two sections of the side columns reaching the upright one, and the
 * month lines running into the upright ones, so the lines on the page are joined up. Pictures are in build/test-shots.
 */
@OptIn(ExperimentalComposeUiApi::class)
class NeonDividerUiTest {
    private val today = LocalDate.of(2026, 11, 11) // November 2026 rests with Mon 26 Oct at the top: 1 Nov is a Sunday, 1 Dec a Tuesday

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private val width = 1360
    private val height = 900

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
    }

    private fun rig(dayOff: Boolean = false): Rig {
        val store = DesktopStore(today)
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = today.toEpochDay(), deviceName = "Phone"))
        val dir = Files.createTempDirectory("a2-neon-divider").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val timer = DayOffTimerStore(null)
        val clock = { ZonedDateTime.of(today.atTime(10, 0), ZoneId.of("Europe/London")) }
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            A2Theme { A2App(store, link, Page.CALENDAR, dev = dev, dayOff = timer, dayOffClock = clock, initialDayOffOpen = dayOff) }
        }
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

    private fun Rig.picture(name: String): Bitmap {
        scene.sendPointerEvent(PointerEventType.Move, Offset(5f, height - 20f))
        val image = settle()
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        return Bitmap.makeFromImage(image)
    }

    private fun Bitmap.blue(x: Float, y: Float): Int = getColor(x.toInt(), y.toInt()) and 0xFF

    /** The brightest blue within two pixels of (x, y), looking up and down ([upright] false) or left and right ([upright] true): the rim of a line there. */
    private fun Bitmap.rim(x: Float, y: Float, upright: Boolean): Int = (-2..2).maxOf { d -> if (upright) blue(x + d, y) else blue(x, y + d) }

    private val leftLine = LEFT_LINE_DP.toFloat()
    private val rightLine = (width - RIGHT_LINE_DP).toFloat()

    @Test fun anUprightLineRunsDownEachSideOfTheMonthGridFadingAtTheTopAndTheBottom() {
        val r = rig()
        try {
            val grid = assertNotNull(r.where("1.2.1"))
            val picture = r.picture("neon_dividers_calendar")
            assertTrue(leftLine < grid.left && rightLine > grid.right, "one each side of the weeks: $leftLine, ${grid.left}..${grid.right}, $rightLine")
            for (line in listOf(leftLine, rightLine)) {
                listOf(200f, 400f, 600f, 800f).forEach { y -> assertTrue(picture.rim(line, y, upright = true) >= 100, "lit at ($line, $y): ${picture.rim(line, y, upright = true)}") }
                assertTrue(picture.rim(line, NAV_BAR_DP + 6f, upright = true) < 60, "faint just under the top bar: ${picture.rim(line, NAV_BAR_DP + 6f, upright = true)}")
                assertTrue(picture.rim(line, height - 2f, upright = true) < 60, "faint at the very bottom: ${picture.rim(line, height - 2f, upright = true)}")
            }
        } finally {
            r.scene.close()
        }
    }

    @Test fun theMonthLinesRunRightIntoTheUprightLines() {
        val r = rig()
        try {
            val grid = assertNotNull(r.where("1.2.1"))
            val picture = r.picture("neon_dividers_month")
            val gap = 6f
            val rowHeight = (grid.height - 5 * gap) / 6f
            // 1 Nov is a Sunday: its line comes in from the right along the top of the first row, steps down, and leaves to the left under the first row.
            val above = grid.top - gap / 2f
            val below = grid.top + rowHeight + gap / 2f
            var x = leftLine + 2f
            while (x < grid.left) {
                assertTrue(picture.rim(x, below, upright = false) >= 100, "the month line carries on to the left upright line, at x=$x")
                x += 1f
            }
            x = grid.right + 1f
            while (x < rightLine - 2f) {
                assertTrue(picture.rim(x, above, upright = false) >= 100, "and to the right one, at x=$x")
                x += 1f
            }
            // It stops there: nothing beyond the upright lines at that height.
            assertTrue(picture.rim(leftLine - 8f, below, upright = false) < 60, "it does not run on past the left line")
            assertTrue(picture.rim(rightLine + 8f, above, upright = false) < 60, "nor past the right one")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aLineBetweenTwoSectionsReachesTheUprightLineAndFadesOutAtTheWindowsEdge() {
        val r = rig(dayOff = true)
        try {
            val journal = assertNotNull(r.where("1.4"))
            val supplements = assertNotNull(r.where("1.8"))
            val skin = assertNotNull(r.where("1.5"))
            val countdown = assertNotNull(r.where("1.14"))
            val toDo = assertNotNull(r.where("1.16"))
            val vitality = assertNotNull(r.where("1.15"))
            val picture = r.picture("neon_dividers_sections")
            fun between(upper: Rect, lower: Rect) = (upper.bottom + lower.top) / 2f
            for (y in listOf(between(toDo, journal), between(journal, skin), between(skin, supplements))) {
                listOf(60f, 200f, leftLine - 3f).forEach { x -> assertTrue(picture.rim(x, y, upright = false) >= 100, "a line between the left sections, at ($x, $y): ${picture.rim(x, y, upright = false)}") }
                assertTrue(picture.rim(1f, y, upright = false) < 40, "fading out at the window's left edge")
            }
            for (y in listOf(between(countdown, vitality))) {
                listOf(rightLine + 3f, 1150f, 1300f).forEach { x -> assertTrue(picture.rim(x, y, upright = false) >= 100, "a line between the right sections, at ($x, $y): ${picture.rim(x, y, upright = false)}") }
                assertTrue(picture.rim(width - 2f, y, upright = false) < 40, "fading out at the window's right edge")
            }
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSectionsHaveNoBoxesAndAreWhereTheyWere() {
        val r = rig()
        try {
            val journal = assertNotNull(r.where("1.4"))
            val toDo = assertNotNull(r.where("1.16"))
            val picture = r.picture("neon_dividers_no_boxes")
            // The left column's cards go almost to the window's edge and the line (2026-12-14): 8 in and 306 wide; on the right as the boxes were, 398 wide and 36 in from the edge.
            val vitality = assertNotNull(r.where("1.15"))
            assertTrue(journal.left == 8f && journal.width == 306f, "Record is in the left column: $journal")
            assertTrue(toDo.left == 8f && toDo.width == 306f, "To do is in the left column too (2026-12-13): $toDo")
            assertTrue(vitality.right == width - 36f && vitality.width == 398f, "Vitality is where it was: $vitality")
            // A box filled its whole area with the dark grey of its surface; with none, the places with nothing written on them are the black of the page (a snow speck aside). (The writing starts at the card's edge.)
            for (section in listOf(journal, toDo)) {
                val corners = listOf(Offset(section.left + 150f, section.top + 3f), Offset(section.left + 200f, section.top + 3f), Offset(section.left + 200f, section.center.y), Offset(section.left + 200f, section.bottom - 3f))
                val black = corners.count { picture.blue(it.x, it.y) < 12 }
                assertTrue(black >= 3, "no box behind the section: $black of ${corners.size} spots are black")
            }
        } finally {
            r.scene.close()
        }
    }
}
