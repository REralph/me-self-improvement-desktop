package com.example.a2desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image as SkiaImage

/**
 * Draws the app icon — the same picture for this app and the ME phone app (see [MeIconForeground]) — and writes the files they need (`./gradlew renderIcon`): `packaging/phone-icon/foreground.png`,
 * `src/main/resources/icon.png` (the window icon) and `packaging/a2-desktop.ico` (the .exe / shortcut icon, with 16–256 px sizes so it stays crisp). Given the phone project's folder as a second argument it also
 * writes the phone's launcher pictures into it.
 *
 * The phone icon is an Android adaptive icon: a 108 dp picture over a plain [PhoneIconBackground], of which the phone shows the middle 72 dp in its icon shape. Here that same middle part fills a rounded square.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    val projectDir = File(args.firstOrNull() ?: ".")
    val foreground = renderForeground()
    File(projectDir, "packaging/phone-icon").apply { mkdirs() }.resolve("foreground.png").writeBytes(foreground.encode(EncodedImageFormat.PNG))
    val art = foreground.toComposeImageBitmap()
    args.getOrNull(1)?.let { writePhoneIcons(File(it), foreground, art) }
    val sizes = listOf(16, 24, 32, 48, 64, 128, 256)
    val pngs = sizes.associateWith { size -> renderPng(size, art) }

    File(projectDir, "src/main/resources").apply { mkdirs() }.resolve("icon.png").writeBytes(pngs.getValue(256))
    File(projectDir, "packaging").apply { mkdirs() }.resolve("a2-desktop.ico").writeBytes(packIco(pngs))
    println("Wrote icon.png and a2-desktop.ico to ${projectDir.absolutePath}")
}

/** The icon picture itself, on a clear ground. */
@OptIn(ExperimentalComposeUiApi::class)
private fun renderForeground(): SkiaImage {
    val scene = ImageComposeScene(width = ICON_ART_SIZE, height = ICON_ART_SIZE, density = Density(1f)) { MeIconForeground() }
    try {
        scene.render(0L)
        return scene.render(100_000_000L)
    } finally {
        scene.close()
    }
}

private fun SkiaImage.encode(format: EncodedImageFormat): ByteArray = encodeToData(format, 100)?.bytes ?: error("$format encoding failed")

/** The phone's launcher pictures: the adaptive icon's foreground at each screen density, and the square and round icons older Androids use. */
private fun writePhoneIcons(phoneDir: File, foreground: SkiaImage, art: ImageBitmap) {
    val res = File(phoneDir, "app/src/main/res")
    listOf("mdpi" to 1f, "hdpi" to 1.5f, "xhdpi" to 2f, "xxhdpi" to 3f, "xxxhdpi" to 4f).forEach { (name, scale) ->
        val folder = File(res, "mipmap-$name").apply { mkdirs() }
        val side = (108 * scale).toInt()
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(side, side)
        surface.canvas.drawImageRect(foreground, org.jetbrains.skia.Rect(0f, 0f, ICON_ART_SIZE.toFloat(), ICON_ART_SIZE.toFloat()), org.jetbrains.skia.Rect(0f, 0f, side.toFloat(), side.toFloat()), org.jetbrains.skia.SamplingMode.CATMULL_ROM, null, true)
        folder.resolve("ic_launcher_foreground.webp").writeBytes(surface.makeImageSnapshot().encode(EncodedImageFormat.WEBP))
        val legacy = (48 * scale).toInt()
        listOf("ic_launcher" to 0.22f, "ic_launcher_round" to 0.5f).forEach { (file, corner) ->
            val png = renderPng(legacy, art, corner)
            folder.resolve("$file.webp").writeBytes(SkiaImage.makeFromEncoded(png).encode(EncodedImageFormat.WEBP))
        }
    }
}

/** The phone icon's background layer (`ic_launcher_background`). */
private val PhoneIconBackground = Color(0xFF0A1328)

@Composable
private fun IconArt(size: Int, art: ImageBitmap, corner: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape((size * corner).dp()))
            .background(PhoneIconBackground),
        contentAlignment = Alignment.Center,
    ) {
        // The whole 108 dp layer, sized so that its middle 72 dp fills the icon; the clip trims the outer edge.
        Image(
            bitmap = art,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            filterQuality = FilterQuality.High,
            modifier = Modifier.requiredSize((size * 108f / 72f).dp()),
        )
    }
}

// The scene runs at density 1, so dp == px here.
private fun Float.dp() = androidx.compose.ui.unit.Dp(this)

@OptIn(ExperimentalComposeUiApi::class)
private fun renderPng(size: Int, art: ImageBitmap, corner: Float = 0.22f): ByteArray {
    val scene = ImageComposeScene(width = size, height = size, density = Density(1f)) { IconArt(size, art, corner) }
    try {
        scene.render(0L)
        val image = scene.render(100_000_000L)
        return image.encodeToData(EncodedImageFormat.PNG)?.bytes ?: error("PNG encoding failed for $size px")
    } finally {
        scene.close()
    }
}

/** An .ico file holding PNG-compressed images (supported since Windows Vista). */
private fun packIco(pngBySize: Map<Int, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    val header = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
    header.putShort(0).putShort(1).putShort(pngBySize.size.toShort())
    out.write(header.array())
    var offset = 6 + 16 * pngBySize.size
    pngBySize.forEach { (size, png) ->
        val entry = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        entry.put((if (size >= 256) 0 else size).toByte()).put((if (size >= 256) 0 else size).toByte())
        entry.put(0).put(0).putShort(1).putShort(32).putInt(png.size).putInt(offset)
        out.write(entry.array())
        offset += png.size
    }
    pngBySize.values.forEach { out.write(it) }
    return out.toByteArray()
}
