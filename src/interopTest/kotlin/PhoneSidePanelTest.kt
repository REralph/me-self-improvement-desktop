package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2.ui.calendar.CalendarTopBar
import com.example.a2.ui.menu.MENU_PANEL_SHARE
import com.example.a2.ui.menu.PanelSwitchRow
import com.example.a2.ui.menu.SETTINGS_PANEL_SHARE
import com.example.a2.ui.menu.SidePanel
import com.example.a2.ui.theme.refIdBounds
import com.example.a2desktop.theme.A2Theme
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The phone's Settings and ☰ menu as panels over the left of the screen (2026-12-16), and its top row with only the seconds, drawn at the phone's size (360 x 800 dp, 2 px to a dp) from the phone's own files (SidePanel.kt,
 * CalendarTopBar.kt). The pictures are in build/test-shots.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhoneSidePanelTest {
    private class Rig(val scene: ImageComposeScene, val drawer: DrawerState) {
        var time = 0L
        var pagePresses = 0
        var panel: Rect = Rect.Zero

        fun frames(n: Int = 40): Image {
            var image: Image? = null
            repeat(n) {
                time += 16_000_000
                image?.close()
                image = scene.render(time)
            }
            return image!!
        }

        fun tap(x: Float, y: Float) {
            val at = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            time += 16_000_000
            scene.render(time).close()
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            frames()
        }

        /** A finger drawn from [fromX] to [toX] at height [y]. */
        fun swipe(fromX: Float, toX: Float, y: Float) {
            scene.sendPointerEvent(PointerEventType.Move, Offset(fromX, y))
            scene.sendPointerEvent(PointerEventType.Press, Offset(fromX, y), buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            for (step in 1..8) {
                time += 16_000_000
                scene.sendPointerEvent(PointerEventType.Move, Offset(fromX + (toX - fromX) * step / 8f, y), buttons = PointerButtons(isPrimaryPressed = true))
                scene.render(time).close()
            }
            scene.sendPointerEvent(PointerEventType.Release, Offset(toX, y), button = PointerButton.Primary)
            frames()
        }

        fun shot(name: String) = File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(frames(4).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Composable
    private fun SampleRows() {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Settings", style = MaterialTheme.typography.titleMedium)
            PanelSwitchRow("Reference mode", "Shows a reference number on every page, section and button.", checked = false, onCheckedChange = {})
            PanelSwitchRow("Daily habit notification", "A silent reminder with one-tap buttons to log today's habits", checked = true, onCheckedChange = {})
            PanelSwitchRow("Desktop link in the background", "Shows \"Desktop link is on\" while it runs, so your PC can sync any time.", checked = true, onCheckedChange = {})
        }
    }

    private fun rig(share: Float, start: DrawerValue): Rig {
        val drawer = DrawerState(start)
        lateinit var rig: Rig
        val scene = ImageComposeScene(width = 720, height = 1600, density = Density(2f)) {
            A2Theme {
                SidePanel(
                    state = drawer,
                    share = share,
                    panel = { width ->
                        ModalDrawerSheet(drawerState = drawer, modifier = Modifier.width(width).onGloballyPositioned { rig.panel = it.boundsInRoot() }) { SampleRows() }
                    },
                ) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF10102A)).clickable { rig.pagePresses++ }) { Text("the page behind", color = Color.White, modifier = Modifier.padding(start = 200.dp, top = 300.dp)) }
                }
            }
        }
        rig = Rig(scene, drawer)
        rig.frames()
        return rig
    }

    @Test fun theSettingsPanelIsHalfTheScreenAndAPressBesideItShutsIt() {
        val r = rig(SETTINGS_PANEL_SHARE, DrawerValue.Open)
        try {
            r.shot("phone_settings_panel")
            assertEquals(360f, r.panel.width, "half of the 720 px screen")
            assertEquals(0f, r.panel.left, "from the left")
            r.tap(600f, 800f)
            assertEquals(DrawerValue.Closed, r.drawer.currentValue, "a press on the page beside it shuts it")
            assertEquals(0, r.pagePresses, "and that press doesn't also reach the page")
            r.tap(600f, 800f)
            assertEquals(1, r.pagePresses, "shut, the page is the page again")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aSwipeToTheLeftShutsItAndASwipeOverThePageDoesNotPullItOut() {
        val r = rig(SETTINGS_PANEL_SHARE, DrawerValue.Open)
        try {
            r.swipe(fromX = 320f, toX = 20f, y = 1300f)
            assertEquals(DrawerValue.Closed, r.drawer.currentValue, "swiped away")
            r.swipe(fromX = 10f, toX = 600f, y = 1300f)
            assertEquals(DrawerValue.Closed, r.drawer.currentValue, "only the button opens it")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theMenuLeavesAStripOfThePageToPress() {
        val r = rig(MENU_PANEL_SHARE, DrawerValue.Open)
        try {
            assertEquals(540f, r.panel.width, "three quarters of 720 px")
            r.tap(640f, 800f)
            assertEquals(DrawerValue.Closed, r.drawer.currentValue)
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTopRowHasTheSecondsAloneOnTheLeftJustBeforeTheDay() {
        val wednesday = LocalDate.of(2026, 12, 16)
        refIdBounds.clear()
        var todays = 0
        val scene = ImageComposeScene(width = 720, height = 110, density = Density(2f)) {
            A2Theme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    CalendarTopBar(
                        month = YearMonth.from(wednesday), today = wednesday, selected = wednesday, phoneConnected = true, onPhoneLink = {}, dayOffOpen = false, onDayOff = {}, onMenuClick = {},
                        onToday = { todays++ }, clock = { LocalDateTime.of(2026, 12, 16, 22, 50, 7).atZone(ZoneId.of("Europe/London")) },
                    )
                }
            }
        }
        val r = Rig(scene, DrawerState(DrawerValue.Closed))
        try {
            r.frames(5)
            r.shot("phone_top_bar")
            val menu = refIdBounds.getValue("0.1.1")
            val seconds = refIdBounds.getValue("0.1.13")
            val date = refIdBounds.getValue("0.1.3")
            // The ☰ button is 36 dp (72 px) across; its bounds are wider, as a button's touch area is, so it is measured from its middle.
            assertTrue(seconds.left >= menu.center.x + 30f && seconds.left <= menu.center.x + 60f, "right after the menu button, at the left: $menu $seconds")
            assertTrue(seconds.right <= date.left && date.left - seconds.right <= 20f, "just before the day: $seconds $date")
            assertTrue(seconds.width < 44f, "two figures, not a clock: $seconds")
            r.tap(date.center.x, date.center.y)
            assertEquals(1, todays, "a press on the date still goes to today")
        } finally {
            scene.close()
        }
    }
}
