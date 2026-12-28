package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2.ui.theme.NEON_WORD_LINE_THICKNESS as PHONE_LINE_THICKNESS
import com.example.a2.ui.theme.NEON_WORD_SP as PHONE_WORD_SP
import com.example.a2.ui.theme.NeonWordButton as PhoneNeonWordButton
import com.example.a2.ui.theme.neonWordStyle as phoneNeonWordStyle
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.NEON_WORD_LINE_THICKNESS
import com.example.a2desktop.ui.NEON_WORD_SP
import com.example.a2desktop.ui.NeonWordButton
import com.example.a2desktop.ui.neonUnderline
import com.example.a2desktop.ui.neonWordStyle
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface

/**
 * The 👾 card's choices ("Automatic", "Pick your own date") on the phone and on the desktop (2026-12-21: "it has a different text font, a different neon light, so let's keep it the same as the way it's displayed on
 * the PC", and "on the PC version, the neon light underneath the text, let's make it a bit more slim"). The phone's own file (ui/theme/GlassButton.kt) is compiled here and drawn beside the desktop's: the words must come
 * out pixel for pixel the same, and the white line under the one in force must fall off the same way from the tube into its glow — it was four flat bands on the phone and a soft glow on the desktop.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhoneNeonWordTest {
    private fun shot(width: Int, height: Int, content: @Composable () -> Unit): Bitmap {
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            A2Theme { Box(Modifier.fillMaxSize().background(Color.Black)) { content() } }
        }
        try {
            var image = scene.render(0)
            repeat(5) { step -> image.close(); image = scene.render((step + 1) * 50_000_000L) }
            return Bitmap.makeFromImage(image).also { image.close() }
        } finally {
            scene.close()
        }
    }

    private fun red(bitmap: Bitmap, x: Int, y: Int) = (bitmap.getColor(x, y) shr 16) and 0xFF

    private fun save(name: String, bitmap: Bitmap) {
        val scale = 3
        val surface = Surface.makeRasterN32Premul(bitmap.width * scale, bitmap.height * scale)
        surface.canvas.drawImageRect(Image.makeFromBitmap(bitmap), org.jetbrains.skia.Rect.makeWH((bitmap.width * scale).toFloat(), (bitmap.height * scale).toFloat()))
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test fun theWordsAreSizedAndWrittenAsOnTheDesktop() {
        assertEquals(NEON_WORD_SP, PHONE_WORD_SP, "the same size")
        assertEquals(NEON_WORD_LINE_THICKNESS, PHONE_LINE_THICKNESS, "and the same slim line")
        assertTrue(NEON_WORD_LINE_THICKNESS in 0.35f..0.55f, "a thin line (2026-12-23, it was 0.7), still one you can see: $NEON_WORD_LINE_THICKNESS")
        var pc: TextStyle? = null
        var phone: TextStyle? = null
        val scene = ImageComposeScene(width = 10, height = 10, density = Density(1f)) { A2Theme { pc = neonWordStyle(); phone = phoneNeonWordStyle() } }
        try {
            scene.render(0).close()
        } finally {
            scene.close()
        }
        assertEquals(pc, phone, "the phone writes its words with exactly the style the desktop does (size, line height, letter spacing, weight, white glow)")
    }

    @Test fun theWordsComeOutPixelForPixelTheSame() {
        val a = shot(200, 60) { Box(Modifier.padding(start = 20.dp, top = 10.dp)) { NeonWordButton("👾 Automatic", lit = false) {} } }
        val b = shot(200, 60) { Box(Modifier.padding(start = 20.dp, top = 10.dp)) { PhoneNeonWordButton("👾 Automatic", lit = false) {} } }
        var different = 0
        var lit = 0
        for (y in 0 until a.height) for (x in 0 until a.width) {
            if (abs(red(a, x, y) - red(b, x, y)) > 2) different++
            if (red(a, x, y) > 60) lit++
        }
        assertTrue(lit > 150, "there are words in the picture ($lit bright pixels)")
        assertEquals(0, different, "the same words, in the same glow, in the same place")
    }

    @Test fun theLineUnderTheChosenWordFallsOffFromTheTubeIntoItsGlowTheSameWay() {
        val width = 120
        val pcPicture = shot(200, 90) { Box(Modifier.padding(start = 40.dp, top = 20.dp)) { NeonWordButton("", modifier = Modifier.width(width.dp), lit = true) {} } }
        val phonePicture = shot(200, 90) { Box(Modifier.padding(start = 40.dp, top = 20.dp)) { PhoneNeonWordButton("", modifier = Modifier.width(width.dp), lit = true) {} } }
        // Straight down through the middle of the line (the button is 30 dp high from y = 20; its line is on y = 49): the tube, the glow above it inside the button's own height, and the glow spilling below.
        val x = 100
        val ys = 22..78
        val pc = ys.map { red(pcPicture, x, it) }
        val phone = ys.map { red(phonePicture, x, it) }
        val worst = pc.indices.maxOf { abs(pc[it] - phone[it]) }
        val at = ys.first + pc.indices.maxByOrNull { abs(pc[it] - phone[it]) }!!
        assertTrue(pc.max() > 150, "the desktop's tube is bright (a thin one since 2026-12-23): ${pc.max()}")
        assertTrue(phone.max() > 150, "so is the phone's: ${phone.max()}")
        assertTrue(worst <= 14, "the phone's line differs from the desktop's by at most 14 of 255 at any height, not $worst (at y = $at). Desktop: $pc. Phone: $phone")
        // The glow is soft: it falls off over many pixels rather than in a few flat bands.
        val glowBelow = (51..64).map { red(phonePicture, x, it) }
        assertTrue(glowBelow.zipWithNext().all { (near, far) -> far <= near }, "the phone's glow only ever gets fainter going down: $glowBelow")
        assertTrue(glowBelow.zipWithNext().maxOf { (near, far) -> near - far } <= 40, "and with no hard step in it: $glowBelow")
    }

    @Test fun theLineIsSlimmerThanTheUsualUnderlineOnBothApps() {
        val usual = shot(200, 90) { Box(Modifier.padding(start = 40.dp, top = 20.dp).width(120.dp).height(30.dp).neonUnderline(thickness = 1f)) {} }
        val slim = shot(200, 90) { Box(Modifier.padding(start = 40.dp, top = 20.dp)) { NeonWordButton("", modifier = Modifier.width(120.dp), lit = true) {} } }
        fun wide(picture: Bitmap) = (22..78).count { red(picture, 100, it) > 40 }
        fun total(picture: Bitmap) = (22..78).sumOf { red(picture, 100, it) }
        assertTrue(wide(slim) < wide(usual), "the glow of the slim line is narrower: ${wide(slim)} rows brighter than 40, against ${wide(usual)} for the usual one")
        assertTrue(total(slim) < total(usual) * 0.85, "and it carries less light in all: ${total(slim)} against ${total(usual)}")
    }

    @Test fun aPictureOfTheThreeLines() {
        // Before (the usual underline, which the desktop had), now on the desktop, now on the phone — for looking at.
        val picture = shot(540, 70) {
            Row(Modifier.padding(start = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Box(Modifier.width(160.dp).height(30.dp).neonUnderline(thickness = 1f)) { PlainWords("📅 Pick your own date") }
                NeonWordButton("📅 Pick your own date", lit = true) {}
                PhoneNeonWordButton("📅 Pick your own date", lit = true) {}
            }
        }
        save("neon_word_lines_before_desktop_phone", picture)
        assertTrue(picture.width > 0)
    }

    @Composable
    private fun PlainWords(text: String) {
        Box(Modifier.height(30.dp).padding(horizontal = 4.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Text(text, style = neonWordStyle(), maxLines = 1, softWrap = false)
        }
    }
}
