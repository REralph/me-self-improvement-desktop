package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DailyWeather
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.Place
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.data.WeatherResult
import com.example.a2desktop.data.WeatherService
import com.example.a2desktop.data.WeatherStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect as SkRect

/** The Skin care card: a press on its title drops down the coming evenings, and the day's row runs date, UV, letter and name, "!", points, pencil, tick (2026-12-21; until then the UV sat in the title). */
@OptIn(ExperimentalComposeUiApi::class)
class SkinAheadUiTest {
    private val today = LocalDate.of(2026, 11, 11)

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private inner class Sunny : WeatherService {
        override fun search(name: String): WeatherResult<List<Place>> = WeatherResult.Ok(emptyList())
        override fun uvForecast(place: Place): WeatherResult<DailyWeather> =
            WeatherResult.Ok(DailyWeather(mapOf(today to 1.2, today.plusDays(1) to 4.4, today.plusDays(2) to 6.1, today.plusDays(3) to 2.0), emptyMap()))
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
    }

    private fun rig(weather: WeatherStore, skin: SkinCareStore = SkinCareStore(null)): Rig {
        val store = DesktopStore(today)
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = today.toEpochDay(), deviceName = "Phone"))
        val dir = Files.createTempDirectory("a2-skin-ahead").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val scene = ImageComposeScene(width = 1360, height = 1300, density = Density(1f)) {
            A2Theme { A2App(store, link, skinCare = skin, weather = weather, dev = dev) }
        }
        return Rig(scene, dev).also { it.settle() }
    }

    private fun Rig.settle(frames: Int = 14): Image {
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

    /** The lightest point of [area] as drawn: a dimmed window would bring it down. */
    private fun Rig.brightest(area: Rect): Int {
        scene.sendPointerEvent(PointerEventType.Move, Offset(1300f, 1250f))
        val pixels = Bitmap.makeFromImage(settle(8))
        var top = 0
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val c = pixels.getColor(x, y)
            top = maxOf(top, ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF))
        }
        return top / 3
    }

    /** A picture of [area] of the window, for a look by eye. */
    private fun Rig.shot(name: String, area: Rect) {
        scene.sendPointerEvent(PointerEventType.Move, Offset(1300f, 1250f))
        val whole = settle(4)
        val bitmap = Bitmap().apply { allocN32Pixels(area.width.toInt() + 16, area.height.toInt() + 16) }
        org.jetbrains.skia.Canvas(bitmap).drawImageRect(whole, SkRect.makeXYWH(area.left - 8, area.top - 8, area.width + 16, area.height + 16), SkRect.makeXYWH(0f, 0f, area.width + 16, area.height + 16))
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test fun theDaysRowRunsDateUvNameBangPointsPencilAndTickAndTheBangDimsNothing() {
        val weather = WeatherStore(null, Sunny(), CoroutineScope(Dispatchers.Unconfined)).also { it.choose(Place("Leeds", 53.8, -1.55)) }
        val skin = SkinCareStore(null).also { it.chooseEvening(today, EveningKind.TONER, today) }
        val r = rig(weather, skin)
        try {
            val uv = assertNotNull(r.where("1.5.26"), "the day's UV")
            val name = assertNotNull(r.where("1.5.11.4"), "the name")
            val info = assertNotNull(r.where("1.5.11.2"), "the !")
            val points = assertNotNull(r.where("1.5.14.2"), "+30")
            val pencil = assertNotNull(r.where("1.5.7.2"), "the pencil")
            val tick = assertNotNull(r.where("1.5.5"), "the tick")
            val card = assertNotNull(r.where("1.5"), "the card")
            assertTrue(uv.left - card.left < 70f && uv.right <= name.left, "the UV after the date, before the name: $uv $name")
            assertTrue(info.left - name.right in -1f..2f, "the ! straight after the name: $name $info")
            assertTrue(points.left >= info.right && points.right <= pencil.left, "+30 between the name and the buttons: $info $points $pencil")
            assertTrue(abs((points.center.x - info.right) - (pencil.left - points.center.x)) <= 2f, "and half-way: $info $points $pencil")
            assertTrue(tick.left - pencil.right in 0f..3f && card.right - tick.right < 8f, "the pencil close to the tick, at the right: $pencil $tick")
            r.shot("skin_row_pc", card)
            val title = assertNotNull(r.where("1.5.20"), "the title")
            val before = r.brightest(title)
            r.click(info.center)
            assertNotNull(r.where("1.5.12"), "the ! window is open")
            val after = r.brightest(title)
            assertTrue(after >= before - 3, "nothing behind the window is darkened: $before then $after")
            r.shot("skin_info_no_dim", Rect(0f, 0f, 1360f, 800f))
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTitleDropsDownTheComingEvenings() {
        val weather = WeatherStore(null, Sunny(), CoroutineScope(Dispatchers.Unconfined)).also { it.choose(Place("Leeds", 53.8, -1.55)) }
        val r = rig(weather)
        try {
            val title = assertNotNull(r.where("1.5.20"), "the title")
            assertNull(r.where("1.5.22"), "the UV figures have left the title")
            assertNotNull(r.where("1.5.26"), "for the day's own row")
            assertNull(r.where("1.5.21"), "shut until the title is pressed")
            assertNotNull(r.where("1.5.19"), "the next evening is on the wheel")
            r.click(title.center)
            val rows = assertNotNull(r.where("1.5.21"), "the coming evenings")
            val day = assertNotNull(r.where("1.5.7.2"), "the day's own row")
            assertTrue(rows.top >= day.bottom, "under the wheel: $rows $day")
            assertTrue(rows.height > 90f, "a week of them: $rows")
            assertNull(r.where("1.5.19"), "the list carries on from the day, so the wheel doesn't show it twice")
            r.shot("skin_ahead_pc", assertNotNull(r.where("1.5"), "the card"))
            r.click(title.center)
            assertNull(r.where("1.5.21"), "and shut again")
            assertNotNull(r.where("1.5.19"), "the wheel has it back")
        } finally {
            r.scene.close()
        }
    }

    @Test fun withoutAForecastTheRowKeepsNoRoomForUv() {
        val r = rig(WeatherStore())
        try {
            assertNull(r.where("1.5.26"))
            assertNotNull(r.where("1.5.20"))
        } finally {
            r.scene.close()
        }
    }
}
