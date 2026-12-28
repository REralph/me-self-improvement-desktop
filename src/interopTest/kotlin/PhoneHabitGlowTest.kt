package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2.ui.calendar.CellWork
import com.example.a2.ui.calendar.DayCellBody
import com.example.a2.ui.calendar.DayEmoji
import com.example.a2.ui.theme.habitNeon as phoneHabitNeon
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.habitNeon as desktopHabitNeon
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/**
 * The light round a day's habit lines is as bright on the phone as on the desktop (2026-12-08: "on the mobile app it looks a bit dull"). Both apps' own drawing is put on squares of the same size and ground, and the
 * light is measured at the same distances inward from each one's line (the phone's line is 3 dp from the edge, the desktop's 4). The pictures are in build/test-shots.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhoneHabitGlowTest {
    private val scale = 4f
    private val ground = Color(0xFF14151A)
    private val green = Color(0xFF4CAF50)
    private val red = Color(0xFFF44336)
    private val purple = Color(0xFF9C27B0)
    private val amber = Color(0xFFFDD835)

    private fun draw(widthDp: Int, heightDp: Int, name: String? = null, content: @Composable () -> Unit): Bitmap {
        val scene = ImageComposeScene(width = (widthDp * scale).toInt(), height = (heightDp * scale).toInt(), density = Density(scale)) {
            A2Theme {
                CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color(0xFFF2F2F4)) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
                }
            }
        }
        try {
            scene.render(0).close()
            val image = scene.render(100_000_000L)
            if (name != null) File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return Bitmap.makeFromImage(image).also { image.close() }
        } finally {
            scene.close()
        }
    }

    /** One day's square, 53 x 46 dp (a day on a 411 dp phone), with [light] as its habit drawing. */
    @Composable
    private fun Square(light: Modifier, inside: @Composable BoxScope.() -> Unit = {}) {
        Box(Modifier.width(53.dp).height(46.dp).clip(RoundedCornerShape(8.dp)).background(ground).then(light)) { inside() }
    }

    /** The green of the pixel [xDp], [yDp] of a picture, above the green of the plain square: how much light the habit has put there. */
    private fun Bitmap.lift(xDp: Float, yDp: Float): Int = ((getColor((xDp * scale).toInt(), (yDp * scale).toInt()) shr 8) and 0xFF) - 0x15

    @Test fun thePhonesLightIsAsBrightAsTheDesktopsAndReachesAsFar() {
        val picture = draw(136, 66) {
            Row(Modifier.padding(10.dp)) {
                Square(Modifier.phoneHabitNeon(listOf(green), corner = 8.dp))
                Box(Modifier.width(10.dp))
                Square(Modifier.desktopHabitNeon(listOf(green), corner = 8.dp))
            }
        }
        val y = 33f // halfway down the squares
        val phoneLeft = 10f
        val desktopLeft = 10f + 53f + 10f
        listOf(3.5f, 5.5f, 7.5f).forEach { d ->
            // Inward from the left line and from the right line.
            val phone = listOf(picture.lift(phoneLeft + 3f + d, y), picture.lift(phoneLeft + 53f - 3f - d, y))
            val desktop = listOf(picture.lift(desktopLeft + 4f + d, y), picture.lift(desktopLeft + 53f - 4f - d, y))
            phone.zip(desktop).forEach { (p, k) ->
                assertTrue(k >= 3, "$d dp from the line the desktop has light to compare with ($k)")
                assertTrue(p >= k * 0.75f - 1f && p <= k * 1.3f + 1f, "$d dp from the line the phone's light is $p, the desktop's $k")
            }
        }
        // Neither reaches the middle of the square, where the day's words are.
        assertTrue(picture.lift(phoneLeft + 26.5f, y) <= 1, "no light in the middle of the phone's square (${picture.lift(phoneLeft + 26.5f, y)})")
        assertTrue(picture.lift(desktopLeft + 26.5f, y) <= 1, "nor in the desktop's (${picture.lift(desktopLeft + 26.5f, y)})")
    }

    @Test fun thePhonesLightIsBehindWhatIsWrittenInTheSquare() {
        // Something pure white inside the square, 3 dp in from the habit line (where the light is strong): it stays pure white.
        val picture = draw(73, 66) {
            Box(Modifier.padding(10.dp)) {
                Square(Modifier.phoneHabitNeon(listOf(green), corner = 8.dp)) { Box(Modifier.offset(x = 5.dp, y = 22.dp).size(2.dp).background(Color.White)) }
            }
        }
        val c = picture.getColor((16f * scale).toInt(), (33f * scale).toInt())
        assertTrue((c and 0xFFFFFF) == 0xFFFFFF, "the light is not painted over it: ${Integer.toHexString(c)}")
    }

    @Test fun aPictureOfTheTwoSideBySide() {
        val days: List<Pair<List<Color>, CellWork?>> = listOf(
            listOf(green) to null,
            listOf(amber) to CellWork(start = "08:00", end = "16:30"),
            listOf(red, green) to null,
            listOf(purple) to CellWork(off = true),
            listOf(red, green, purple) to CellWork(start = "09:00", end = "17:30"),
        )
        draw(5 * 56 + 17, 124, "habit_glow_phone_above_desktop_below") {
            Column(Modifier.padding(10.dp)) {
                listOf<(List<Color>) -> Modifier>(
                    { Modifier.phoneHabitNeon(it, corner = 8.dp) },
                    { Modifier.desktopHabitNeon(it, corner = 8.dp) },
                ).forEach { light ->
                    Row(Modifier.padding(bottom = 6.dp)) {
                        days.forEachIndexed { i, (colors, work) ->
                            Box(Modifier.padding(end = 3.dp)) { Square(light(colors)) { DayCellBody(day = 14 + i, isToday = false, work = work, emojis = if (i == 1) listOf(DayEmoji("🧴", true)) else emptyList()) } }
                        }
                    }
                }
            }
        }
    }
}
