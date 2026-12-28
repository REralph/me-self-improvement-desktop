import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import com.example.a2.ui.theme.NEON_DIVIDER_HEIGHT_DP as PHONE_HEIGHT
import com.example.a2.ui.theme.NEON_DIVIDER_LAYERS as PHONE_LAYERS
import com.example.a2.ui.theme.NEON_DIVIDER_STRENGTH as PHONE_STRENGTH
import com.example.a2.ui.theme.NeonDivider as PhoneNeonDivider
import com.example.a2.ui.theme.NeonLineWhite as PhoneWhite
import com.example.a2desktop.ui.NEON_DIVIDER_HEIGHT_DP as DESKTOP_HEIGHT
import com.example.a2desktop.ui.NEON_DIVIDER_LAYERS as DESKTOP_LAYERS
import com.example.a2desktop.ui.NEON_DIVIDER_STRENGTH as DESKTOP_STRENGTH
import com.example.a2desktop.ui.NeonDivider as DesktopNeonDivider
import com.example.a2desktop.ui.NeonLineWhite as DesktopWhite

/**
 * The PC's white neon line between sections (2026-12-08, "bring it onto the PC side") is the phone's: the same colour, brightness, height and stack of strokes, and drawn side by side the two look the same across the line.
 * (They differ only in their ends: the PC's meets another line at one end and does not fade there.) The phone's file is compiled here (HabitNeon.kt).
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhoneNeonDividerTest {
    @Test fun theNumbersAreThePhones() {
        assertEquals(PhoneWhite, DesktopWhite)
        assertEquals(PHONE_STRENGTH, DESKTOP_STRENGTH)
        assertEquals(PHONE_LAYERS, DESKTOP_LAYERS)
        assertEquals(PHONE_HEIGHT, DESKTOP_HEIGHT)
    }

    @Test fun drawnAtTheSameSizeTheTwoLookTheSameAcrossTheLine() {
        val width = 340
        for (density in listOf(1f, 1.5f, 3f)) {
            val scene = ImageComposeScene(width = (width * density).toInt(), height = (2 * PHONE_HEIGHT * density).toInt() + 2, density = Density(density)) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Column {
                        PhoneNeonDivider()
                        DesktopNeonDivider(fadeStart = true, fadeEnd = true)
                    }
                }
            }
            try {
                val picture = Bitmap.makeFromImage(scene.render())
                val lineHeight = (PHONE_HEIGHT * density).let { Math.round(it) }
                val x = (width * density / 2).toInt()
                var lit = 0
                for (y in 0 until lineHeight) {
                    val phone = picture.getColor(x, y) and 0xFF
                    val desktop = picture.getColor(x, y + lineHeight) and 0xFF
                    assertTrue(abs(phone - desktop) <= 3, "at density $density, $y pixels down the line: the phone's blue is $phone, the PC's $desktop")
                    if (phone >= 100) lit++
                }
                assertTrue(lit >= 1, "and there is a line there to compare (density $density)")
            } finally {
                scene.close()
            }
        }
    }
}
