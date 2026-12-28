package com.example.a2desktop

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.ResizeEdge
import com.example.a2desktop.ui.WindowControls
import com.example.a2desktop.ui.resizedBounds
import java.awt.Rectangle
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/**
 * The window's buttons and edges. Since 2026-12-15 there is no window bar above the app's top bar: minimise, maximise and close end the row the tabs are on, and an empty part of that row moves the window.
 */
@OptIn(ExperimentalComposeUiApi::class)
class TitleBarTest {
    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private class Counts {
        var minimise = 0
        var toggle = 0
        var close = 0
        var dragPresses = 0 // presses that reached the part of the bar that moves the window

        fun buttons() = Triple(minimise, toggle, close)
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode, val width: Int) {
        var time = 0L

        fun settle(frames: Int = 14): Bitmap {
            var last: org.jetbrains.skia.Image? = null
            repeat(frames) {
                time += 50_000_000
                last?.close()
                last = scene.render(time)
            }
            return Bitmap.makeFromImage(last!!).also { last!!.close() }
        }

        /** Where group [id] is (Reference mode is only switched on while looking, so its labels never catch a click or tint a picture). */
        fun where(id: String): Rect {
            dev.toggle()
            settle(3)
            val bounds = dev.groups[id]?.bounds
            dev.toggle()
            settle(3)
            return assertNotNull(bounds, "group $id")
        }

        fun move(at: Offset) {
            time += 100_000_000
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.render(time).close()
        }

        fun click(at: Offset) {
            move(at)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.render(time).close()
            time += 16_000_000
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            scene.render(time).close()
        }

        // The buttons are 46 wide and as tall as the bar, flush in the corner: close is the last, then maximise, then minimise.
        val close get() = Offset(width - 23f, 23f)
        val maximise get() = Offset(width - 69f, 23f)
        val minimise get() = Offset(width - 115f, 23f)
    }

    private fun rig(counts: Counts, width: Int = 1360): Rig {
        val store = DesktopStore().also { it.loadSampleData() }
        val link = LinkController(store, LinkStorage(Files.createTempDirectory("a2-titlebar").toFile()), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val controls = WindowControls(
            maximised = false,
            onMinimise = { counts.minimise++ },
            onToggleMaximise = { counts.toggle++ },
            onClose = { counts.close++ },
            // Stands in for the real window's drag (which needs a real window): counts the presses that reach the part of the bar that would move it.
            drag = Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); counts.dragPresses++ } },
        )
        val scene = ImageComposeScene(width = width, height = 860, density = Density(1f)) { A2Theme { A2App(store, link, Page.CALENDAR, dev = dev, windowControls = controls) } }
        return Rig(scene, dev, width).also { it.settle() }
    }

    private fun Bitmap.save(name: String) {
        java.io.File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(this).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun Bitmap.rgb(x: Int, y: Int): Triple<Int, Int, Int> {
        val c = getColor(x, y)
        return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    @Test fun theThreeWindowButtonsEndTheTabRowAndEachDoesItsOwnJobAndOnlyThat() {
        val counts = Counts()
        val r = rig(counts)
        try {
            r.click(r.minimise)
            assertEquals(Triple(1, 0, 0), counts.buttons())
            r.click(r.maximise)
            assertEquals(Triple(1, 1, 0), counts.buttons())
            r.click(r.close)
            assertEquals(Triple(1, 1, 1), counts.buttons())
            assertEquals(0, counts.dragPresses, "a button is not a place to move the window from")
        } finally {
            r.scene.close()
        }
    }

    @Test fun anEmptyPartOfTheRowMovesTheWindowAndADoubleClickThereMaximisesIt() {
        val counts = Counts()
        val r = rig(counts)
        try {
            val empty = Offset(650f, 23f) // between the Jobs tab and the Reference mode button
            r.click(empty)
            assertEquals(1, counts.dragPresses, "the press reaches the part that moves the window")
            assertEquals(Triple(0, 0, 0), counts.buttons(), "one click does nothing else")
            Thread.sleep(400) // so the next two are a double-click of their own
            r.settle()
            r.click(empty)
            Thread.sleep(120) // a human double-click: quick, but never faster than ~40 ms apart
            r.click(empty)
            assertEquals(Triple(0, 1, 0), counts.buttons())
            r.click(Offset(45f, 23f)) // the name, ME
            assertEquals(4, counts.dragPresses, "the name moves the window too")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTabsAndTheAppsOwnButtonsNeverMoveTheWindow() {
        val counts = Counts()
        val r = rig(counts)
        try {
            val buttons = listOf(r.where("0.11"), r.where("0.9"), r.where("0.8")).map { it.center }
            r.click(Offset(141f, 23f)) // Calendar, the first tab
            r.click(Offset(461f, 23f)) // Jobs, the last
            buttons.forEach { r.click(it) }
            assertEquals(0, counts.dragPresses)
        } finally {
            r.scene.close()
        }
    }

    @Test fun thereIsOneRowAtTheTopAndItHoldsEverythingEvenInTheSmallestWindow() {
        for (width in listOf(1360, 1060)) {
            val r = rig(Counts(), width)
            try {
                val bar = r.where("0.1")
                assertEquals(0f, bar.top, 0.5f, "nothing above the tabs")
                val reference = r.where("0.2")
                val phone = r.where("0.8")
                val alien = r.where("0.11")
                val cog = r.where("0.9")
                assertTrue(reference.left > 497f, "Reference mode clears the last tab at $width: ${reference.left}")
                assertTrue(reference.right <= phone.left && phone.right <= alien.left && alien.right <= cog.left, "in order, none on another, at $width")
                assertTrue(cog.right <= width - 138f, "the phone, the alien and the cog stand clear of the window buttons at $width: ${cog.right}")
                assertTrue(cog.right > width - 160f, "and right beside them: ${cog.right}")
                r.settle().save("window_row_$width")
            } finally {
                r.scene.close()
            }
        }
    }

    @Test fun theButtonsAreRedAndCloseTurnsSolidRedUnderTheMouse() {
        val r = rig(Counts())
        try {
            val still = r.settle()
            var found = false
            for (x in 1314 until 1360) for (y in 0 until 46) {
                val (red, green, blue) = still.rgb(x, y)
                if (red > 200 && green < 120 && blue < 120) found = true
            }
            assertTrue(found, "the close cross is red")
            r.move(r.close)
            val (cr, cg, cb) = r.settle().rgb(1316, 6) // a corner of the button, away from the white cross
            assertTrue(cr > 190 && cg < 90 && cb < 90, "close is solid red under the mouse: $cr,$cg,$cb")
            r.move(r.minimise)
            val (mr, mg, mb) = r.settle().rgb(1247, 6)
            assertTrue(mr > mg + 8 && mr > mb + 8 && mr < 130, "minimise gets a soft red wash: $mr,$mg,$mb")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSettingsPanelStillHangsFromTheCog() {
        val r = rig(Counts())
        try {
            val cog = r.where("0.9")
            r.click(cog.center)
            r.settle()
            val panel = r.where("0.10")
            assertTrue(panel.right >= cog.right && panel.right <= cog.right + 14f, "its right edge is at the cog's (${panel.right} against ${cog.right})")
            r.settle().save("window_row_settings")
        } finally {
            r.scene.close()
        }
    }

    // ---- Resizing from the edges ----

    private val start = Rectangle(100, 100, 1000, 700)

    @Test fun draggingARightOrBottomEdgeGrowsTheWindowAndLeavesTheOtherSidesAlone() {
        assertEquals(Rectangle(100, 100, 1150, 700), resizedBounds(start, ResizeEdge.E, 150, 999, 600, 400))
        assertEquals(Rectangle(100, 100, 1000, 640), resizedBounds(start, ResizeEdge.S, 999, -60, 600, 400))
        assertEquals(Rectangle(100, 100, 1050, 730), resizedBounds(start, ResizeEdge.SE, 50, 30, 600, 400))
    }

    @Test fun draggingALeftOrTopEdgeMovesThatSideAndKeepsTheOppositeSideFixed() {
        val west = resizedBounds(start, ResizeEdge.W, -80, 0, 600, 400)
        assertEquals(Rectangle(20, 100, 1080, 700), west)
        assertEquals(start.x + start.width, west.x + west.width) // right side did not move
        val north = resizedBounds(start, ResizeEdge.N, 0, -50, 600, 400)
        assertEquals(Rectangle(100, 50, 1000, 750), north)
        assertEquals(start.y + start.height, north.y + north.height)
        assertEquals(Rectangle(70, 60, 1030, 740), resizedBounds(start, ResizeEdge.NW, -30, -40, 600, 400))
    }

    @Test fun theWindowStopsAtItsMinimumSizeInsteadOfSlidingAway() {
        val shrunkFromLeft = resizedBounds(start, ResizeEdge.W, 900, 0, 600, 400)
        assertEquals(600, shrunkFromLeft.width)
        assertEquals(start.x + start.width, shrunkFromLeft.x + shrunkFromLeft.width) // still anchored on the right
        val shrunkFromTop = resizedBounds(start, ResizeEdge.N, 0, 900, 600, 400)
        assertEquals(400, shrunkFromTop.height)
        assertEquals(start.y + start.height, shrunkFromTop.y + shrunkFromTop.height)
        assertEquals(Rectangle(500, 400, 600, 400), resizedBounds(start, ResizeEdge.NW, 900, 900, 600, 400))
    }
}
