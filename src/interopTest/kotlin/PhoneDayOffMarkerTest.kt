package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2.ui.calendar.DayOffCountdownButton
import com.example.a2.ui.calendar.DayOffFlight
import com.example.a2.ui.calendar.DayOffFlightState
import com.example.a2.ui.calendar.DayOffMarker
import com.example.a2.ui.calendar.DayOffPurple
import com.example.a2.ui.calendar.LocalDayOffFlight
import com.example.a2.ui.calendar.dayOffGlow
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

/**
 * The phone's 👾 pieces (2026-11-29), drawn here with the phone's own code (the files are copied into this build): the 👾 beside the phone in the top row (the only button since the chip on the Habits section was taken away on
 * 2026-12-07; lit while the countdown is showing), the 👾 that flies from it to the day the countdown goes to — glowing purple on its way — and pops into its cell, glowing purple there too, and the faint purple ring round
 * that day's cell (2026-12-13: "a very faint purple glow around the box"). The flight itself is one file carried by both apps (checked below).
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhoneDayOffMarkerTest {
    private val background = Color(0xFF101418)
    private var flightBefore: String? = null

    @BeforeTest fun letItFly() {
        flightBefore = System.getProperty("a2desktop.flight")
        System.setProperty("a2desktop.flight", "on")
    }

    @AfterTest fun putTheSwitchBack() {
        if (flightBefore == null) System.clearProperty("a2desktop.flight") else System.setProperty("a2desktop.flight", flightBefore!!)
    }

    private fun scene(content: @Composable BoxScope.() -> Unit) = ImageComposeScene(width = 300, height = 200, density = Density(1f)) {
        MaterialTheme { Box(Modifier.fillMaxSize().background(background)) { content() } }
    }

    private fun ImageComposeScene.frames(from: Long, count: Int, step: Long = 50_000_000L): Bitmap {
        var image: org.jetbrains.skia.Image? = null
        repeat(count) { i ->
            image?.close()
            image = render(from + (i + 1) * step)
        }
        return Bitmap.makeFromImage(image!!)
    }

    private fun Bitmap.red(x: Int, y: Int) = (getColor(x, y) shr 16) and 0xFF
    private fun Bitmap.green(x: Int, y: Int) = (getColor(x, y) shr 8) and 0xFF
    private fun Bitmap.blue(x: Int, y: Int) = getColor(x, y) and 0xFF

    /** How many pixels are purple (red and blue well above green: the glow behind the 👾 while the countdown is showing). */
    private fun Bitmap.purplish(): Int {
        var n = 0
        for (y in 0 until height) for (x in 0 until width) if (red(x, y) - green(x, y) > 25 && blue(x, y) - green(x, y) > 40) n++
        return n
    }

    /** How many pixels of the picture are noticeably greener than red (the countdown's green, or a tint of it over the dark background). */
    private fun Bitmap.greenish(): Int {
        var n = 0
        for (y in 0 until height) for (x in 0 until width) if (green(x, y) - red(x, y) > 14 && green(x, y) > 50) n++
        return n
    }

    /** Whether this pixel is purple, as the glow of the flying 👾 is (red and blue well above green). */
    private fun Bitmap.purplish(x: Int, y: Int) = red(x, y) - green(x, y) > 25 && blue(x, y) - green(x, y) > 40

    private fun Bitmap.total(x: Int, y: Int) = red(x, y) + green(x, y) + blue(x, y)

    private fun Bitmap.inkIn(left: Int, top: Int, right: Int, bottom: Int): Int {
        var n = 0
        for (y in top until bottom) for (x in left until right) {
            if (kotlin.math.abs(red(x, y) - 0x10) + kotlin.math.abs(green(x, y) - 0x14) + kotlin.math.abs(blue(x, y) - 0x18) > 40) n++
        }
        return n
    }

    // ---- the 👾 beside the phone ----

    @Test fun theButtonHasAPurpleGlowBehindTheAlienWhileTheCountdownIsShowingAndNoBox() {
        fun button(open: Boolean): Bitmap {
            val s = scene { DayOffCountdownButton(onClick = {}, modifier = Modifier.align(Alignment.Center), open = open) }
            try {
                return s.frames(0, 6)
            } finally {
                s.close()
            }
        }
        val closed = button(open = false)
        val open = button(open = true)
        assertTrue(open.greenish() <= closed.greenish() * 1.2 + 5, "open it has no green box or outline: ${open.greenish()} greenish pixels against ${closed.greenish()}")
        assertTrue(open.purplish() > closed.purplish() + 80, "but a purple glow comes up behind the 👾: ${open.purplish()} purple pixels against ${closed.purplish()}")
    }

    @Test fun theDesktopGlowsInTheSamePurpleAtTheSameStrength() {
        assertEquals(com.example.a2.ui.calendar.DayOffPurple, com.example.a2desktop.ui.DayOffPurple, "the same purple on both apps")
        assertEquals(com.example.a2.ui.calendar.DAY_OFF_RING_ALPHA, com.example.a2desktop.ui.DAY_OFF_RING_ALPHA, "the ring round the day is as strong on both")
        assertEquals(com.example.a2.ui.calendar.DAY_OFF_HALO_ALPHA, com.example.a2desktop.ui.DAY_OFF_HALO_ALPHA, "and so is the light by it")
    }

    @Test fun theButtonTellsThePageWhereItIs() {
        val state = DayOffFlightState()
        val s = scene { CompositionLocalProvider(LocalDayOffFlight provides state) { DayOffCountdownButton(onClick = {}, modifier = Modifier.align(Alignment.Center)) } }
        try {
            s.frames(0, 4)
            val home = assertNotNull(state.home, "the flight starts from the button, so the button says where it is")
            assertTrue(home.center.x in 100f..200f && home.center.y in 70f..130f, "in the middle of the picture, where it was put: $home")
        } finally {
            s.close()
        }
    }

    // ---- the 👾 on the day ----

    @Test fun theMarkerIsInTheCornerOfItsCellAndHiddenWhileAFlightIsOnItsWay() {
        val state = DayOffFlightState()
        val s = scene {
            CompositionLocalProvider(LocalDayOffFlight provides state) {
                Box(Modifier.size(100.dp).align(Alignment.Center)) { DayOffMarker(Modifier.align(Alignment.BottomEnd)) }
            }
        }
        try {
            // The cell is 100 x 100 at (100, 50): its bottom-right corner is the 40 x 40 square at (160, 110).
            state.flying = true
            val waiting = s.frames(0, 40)
            assertEquals(0, waiting.inkIn(160, 110, 200, 150), "a flight is on its way: the day's own 👾 waits")
            assertEquals(0, (0 until 300).sumOf { x -> (0 until 200).count { y -> waiting.purplish(x, y) } }, "and so does its glow")
            assertNotNull(state.marker, "but it has told the flight where it is")
            state.flying = false
            val landed = s.frames(2_000_000_000L, 70).inkIn(160, 110, 200, 150)
            assertTrue(landed > 30, "the flight has landed: the 👾 sits in the corner: $landed pixels")
        } finally {
            s.close()
        }
    }

    @Test fun theMarkerGlowsPurpleBehindItsAlienOnceItHasLanded() {
        val s = scene { Box(Modifier.size(100.dp).align(Alignment.Center)) { DayOffMarker(Modifier.align(Alignment.BottomEnd)) } }
        try {
            val settled = s.frames(0, 70)
            val purple = (150 until 250).sumOf { x -> (100 until 200).count { y -> settled.purplish(x, y) } }
            assertTrue(purple > 60, "a purple glow round the 👾 (2026-12-09): $purple purple pixels")
        } finally {
            s.close()
        }
    }

    @Test fun withNoFlightAtAllTheMarkerIsSimplyThereAndPopsIn() {
        val s = scene { Box(Modifier.size(100.dp).align(Alignment.Center)) { DayOffMarker(Modifier.align(Alignment.BottomEnd)) } }
        try {
            val settled = s.frames(0, 70).inkIn(160, 110, 200, 150)
            assertTrue(settled > 30, "the 👾 is in the corner: $settled pixels")
        } finally {
            s.close()
        }
    }

    // ---- the flight ----

    @Test fun theFlyingAlienGoesFromTheButtonToTheCellAndThenStopsAndTheMarkerComesUp() {
        val state = DayOffFlightState()
        state.home = Rect(10f, 150f, 50f, 180f) // bottom-left of the picture
        state.marker = Rect(240f, 20f, 270f, 50f) // top-right
        val s = scene { CompositionLocalProvider(LocalDayOffFlight provides state) { DayOffFlight(state, glow = DayOffPurple) } }
        try {
            s.frames(0, 2)
            state.launch()
            assertTrue(state.flying)
            val start = s.frames(100_000_000L, 4) // a fifth of a second in: only just off the button
            val middle = s.frames(500_000_000L, 4) // about half way
            val near = (0 until 300).flatMap { x -> (0 until 200).map { y -> x to y } }
            fun centreOfInk(b: Bitmap): Pair<Float, Float>? {
                var sx = 0L; var sy = 0L; var n = 0
                for ((x, y) in near) if (b.purplish(x, y)) { sx += x; sy += y; n++ }
                return if (n > 40) (sx / n.toFloat()) to (sy / n.toFloat()) else null
            }
            val a = assertNotNull(centreOfInk(start), "the 👾 is in the air near the button")
            val m = assertNotNull(centreOfInk(middle), "and half way across")
            assertTrue(a.first < 120f && a.second > 100f, "just off the button at the bottom left: $a")
            assertTrue(m.first > a.first + 30f && m.second < a.second - 20f, "half way it has gone up and to the right: $m after $a")
            val after = s.frames(2_000_000_000L, 40) // well past the 850 ms flight
            assertNull(centreOfInk(after), "it has landed: the overlay is empty")
            assertTrue(!state.flying, "and the day's own 👾 is allowed to show")
        } finally {
            s.close()
        }
    }

    @Test fun calledBackTheFlightStopsAtOnce() {
        val state = DayOffFlightState()
        state.home = Rect(10f, 150f, 50f, 180f)
        state.marker = Rect(240f, 20f, 270f, 50f)
        val s = scene { CompositionLocalProvider(LocalDayOffFlight provides state) { DayOffFlight(state, glow = DayOffPurple) } }
        try {
            s.frames(0, 2)
            state.launch()
            s.frames(100_000_000L, 6)
            state.stop()
            val after = s.frames(500_000_000L, 4)
            assertEquals(0, (0 until 300).sumOf { x -> (0 until 200).count { y -> after.purplish(x, y) } }, "nothing is left in the air")
            assertTrue(!state.flying)
        } finally {
            s.close()
        }
    }

    // ---- the ring round the day's box ----

    @Test fun theDaysBoxHasAFaintPurpleRingItsMiddleLeftAloneAndNothingOutsideIt() {
        fun cell(on: Boolean): Bitmap {
            val s = scene { Box(Modifier.size(80.dp).align(Alignment.Center).dayOffGlow(8.dp, enabled = on)) }
            try {
                return s.frames(0, 4)
            } finally {
                s.close()
            }
        }
        val lit = cell(on = true)
        val plain = cell(on = false)
        assertEquals(0, lit.greenish(), "nothing green")
        // The cell is 80 x 80 at (110, 60): its edge is purple, but not as strong as the colour itself (527 for red + green + blue)...
        assertTrue(lit.purplish(110, 100) && lit.purplish(150, 60), "a purple ring round it: ${lit.total(110, 100)}")
        assertTrue(lit.total(110, 100) < 420, "and a faint one: ${lit.total(110, 100)}")
        // ...and inside it is as it was: the box itself is not lit any more.
        assertEquals(plain.getColor(150, 100), lit.getColor(150, 100), "the middle")
        assertEquals(plain.getColor(120, 100), lit.getColor(120, 100), "and a few pixels in from the edge")
        // Nothing outside the box.
        assertEquals(plain.getColor(106, 100), lit.getColor(106, 100), "nothing beside it")
        assertEquals(plain.getColor(150, 56), lit.getColor(150, 56), "nor above it")
    }

    @Test fun noLightWhenItIsNotThatDay() {
        val s = scene { Box(Modifier.size(80.dp).align(Alignment.Center).dayOffGlow(8.dp, enabled = false)) }
        try {
            val picture = s.frames(0, 4)
            assertEquals(0, picture.greenish())
            assertEquals(0, (0 until 300).sumOf { x -> (0 until 200).count { y -> picture.purplish(x, y) } })
        } finally {
            s.close()
        }
    }

    // ---- the one file both apps carry ----

    private fun code(path: String) = File(path).readLines().filter { it.isNotBlank() && !it.trimStart().startsWith("//") && !it.startsWith("package ") }

    @Test fun thePhoneAndTheDesktopCarryTheSameFlightFile() {
        assertEquals(
            code("build/phone-link/com/example/a2/ui/calendar/DayOffFlight.kt"),
            code("src/main/kotlin/com/example/a2desktop/ui/DayOffFlight.kt"),
            "DayOffFlight.kt has drifted between the phone and desktop projects",
        )
    }
}
