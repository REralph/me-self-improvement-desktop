package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.sampleSnapshot
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.link.StoredPairing
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.logic.LAST_NIGHT_STRENGTH
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.LIGHT_FLIES_UNTIL
import com.example.a2desktop.ui.LIGHT_MOVE_MS
import com.example.a2desktop.ui.LIGHT_SPLIT
import com.example.a2desktop.ui.MONTH_LINE_MARGIN_DP
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.SELECT_EASING
import com.example.a2desktop.ui.TODAY_LIGHT
import com.example.a2desktop.ui.dayLightOn
import com.example.a2desktop.ui.dayNeonOn
import com.example.a2desktop.ui.lightDayOf
import com.example.a2desktop.ui.mondayOf
import com.example.a2desktop.ui.monthLineEdges
import com.example.a2desktop.ui.topRowToReveal
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Picking another day on the Calendar (2026-12-16): "the current date highlighted neon effect should slightly be reduced, and then the date that's been selected, that I can see a little animation going towards the
 * next current date ... highlighted with a white neon glow", and "remove that whole box [PC1.19] ... when I select a different date, that box [PC1.1] should change the date". Run on the real app, with the sample
 * data, the light switched on (the build turns it off so the other pictures hold still).
 */
@OptIn(ExperimentalComposeUiApi::class)
class DayLightUiTest {
    private val today = LocalDate.of(2026, 10, 15) // a Thursday, in the third row of October's grid
    private val json = Json { encodeDefaults = true }

    private class Phone(val today: LocalDate, val json: Json) : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String): LinkResult {
            val snapshot = sampleSnapshot(today).copy(deviceName = "Test Phone")
            return LinkResult.Ok(snapshot, json.encodeToString(snapshot))
        }
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode) {
        var time = 0L
    }

    private fun <T> withLight(body: () -> T): T {
        val before = System.getProperty("a2desktop.select")
        System.setProperty("a2desktop.select", "on")
        try {
            return body()
        } finally {
            if (before == null) System.clearProperty("a2desktop.select") else System.setProperty("a2desktop.select", before)
        }
    }

    private fun rig(store: DesktopStore = DesktopStore(today)): Rig {
        val dir = Files.createTempDirectory("a2-day-light").toFile()
        val storage = LinkStorage(dir).also { it.savePairing(StoredPairing("192.168.1.23:47321", "ABCDEFGHJKLMNPQRSTUV")) }
        val link = LinkController(store, storage, Phone(today, json), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val scene = ImageComposeScene(width = 1360, height = 860, density = Density(1f)) { A2Theme { A2App(store, link, Page.CALENDAR, dev = dev) } }
        return Rig(scene, dev).also { it.frames(6) }
    }

    private fun Rig.frames(count: Int, step: Long = 50_000_000) = repeat(count) { time += step; scene.render(time).close() }

    private fun Rig.bitmap(): Bitmap {
        time += 16_000_000
        return scene.render(time).let { Bitmap.makeFromImage(it).also { _ -> it.close() } }
    }

    /** Where the parts named by [ids] are now (Reference mode is switched on to see them, and off again). */
    private fun Rig.bounds(vararg ids: String): List<Rect> {
        dev.enabled = true
        frames(4)
        val found = ids.map { assertNotNull(dev.groups[it]?.bounds, "$it is not on the page") }
        dev.toggle()
        frames(3)
        return found
    }

    /** The box in row [row], column [column] of the grid at [grid] (six rows, 6 dp apart). */
    private fun slot(grid: Rect, row: Int, column: Int): Rect {
        val rowHeight = (grid.height - 5 * 6f) / 6f
        val cellWidth = (grid.width - 6 * 6f) / 7f
        val left = grid.left + column * (cellWidth + 6f)
        val top = grid.top + row * (rowHeight + 6f)
        return Rect(left, top, left + cellWidth, top + rowHeight)
    }

    /** The cell of [date] while the grid rests on October 2026, as it is drawn: a side that faces the white month line gives up a little room to it. */
    private fun Rig.cell(date: LocalDate): Rect {
        val row = ChronoUnit.WEEKS.between(mondayOf(LocalDate.of(2026, 10, 1)), mondayOf(date)).toInt()
        val whole = slot(bounds("1.2.1").single(), row, date.dayOfWeek.value - 1)
        val edges = monthLineEdges(date)
        val margin = MONTH_LINE_MARGIN_DP.toFloat()
        return Rect(
            whole.left + (if (edges.start) margin else 0f), whole.top + (if (edges.top) margin else 0f),
            whole.right - (if (edges.end) margin else 0f), whole.bottom - (if (edges.bottom) margin else 0f),
        )
    }

    private fun Rig.click(at: Offset) {
        time += 100_000_000
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.render(time).close()
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        scene.render(time + 16_000_000).close()
        time += 16_000_000
        scene.sendPointerEvent(PointerEventType.Move, Offset(2f, 2f)) // the pointer goes away: no hover light or tooltip left behind
    }

    private fun Int.ch(shift: Int) = (this shr shift) and 0xFF
    private fun Bitmap.brightness(x: Float, y: Float): Int = getColor(x.toInt().coerceIn(0, width - 1), y.toInt().coerceIn(0, height - 1)).let { it.ch(16) + it.ch(8) + it.ch(0) }

    /** How bright the light rising in [cell] is: just above its bottom edge, a little left of the middle (clear of the habit lines at the sides). */
    private fun Bitmap.lightIn(cell: Rect): Int = brightness(cell.center.x - 12f, cell.bottom - 12f)

    /** How bright [cell] is just inside its right-hand side, half way down: where the neon glow of a picked day is, and next to nothing else. */
    private fun Bitmap.glowIn(cell: Rect): Int = brightness(cell.right - 5f, cell.center.y)

    private fun save(name: String, bitmap: Bitmap) {
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    // ---- the numbers ----

    @Test fun thePickedDayIsLitInFullWithANeonGlowAndTodayKeepsALittleLess() {
        val picked = today.plusDays(9)
        assertEquals(0.35f, LIGHT_SPLIT)
        assertEquals(0.95f, TODAY_LIGHT, "today's own light is 5% lower (2026-12-21)")
        assertEquals(TODAY_LIGHT, dayLightOn(today, today, today))
        assertEquals(0f, dayLightOn(picked, today, today))
        assertEquals(TODAY_LIGHT * 0.65f, dayLightOn(today, today, picked), 0.0001f)
        assertEquals(1f, dayLightOn(picked, today, picked), "a day picked by hand is still lit in full")
        assertEquals(0f, dayLightOn(today.plusDays(1), today, picked))
        assertEquals(0f, dayNeonOn(today, today, today), "today on its own has no neon glow")
        assertEquals(0f, dayNeonOn(today, today, picked))
        assertEquals(1f, dayNeonOn(picked, today, picked))
        assertEquals(0f, dayNeonOn(today.plusDays(1), today, picked))
    }

    @Test fun theDayTheCardsFollowByThemselvesIsNoPickSoTheLightStaysOnToday() {
        val yesterday = today.minusDays(1)
        // If the care day ever lags the calendar day (it did from midnight to 03:00 until 2026-12-21, and the hour in CareDay.kt can put that back): 00:30, today is the 15th, the care day is still the 14th, and the 14th is the day selected by itself.
        assertEquals(today, lightDayOf(selected = yesterday, today = today, careToday = yesterday))
        assertEquals(today, lightDayOf(selected = today, today = today, careToday = today), "the usual day: today")
        // At 03:00 the care day moves on a frame before the selection does: the light must not jump to yesterday in between.
        assertEquals(today, lightDayOf(selected = yesterday, today = today, careToday = today, wasCareToday = yesterday))
        // A day picked by hand is a pick, even yesterday once the night is over.
        val picked = today.plusDays(9)
        assertEquals(picked, lightDayOf(picked, today, careToday = yesterday))
        assertEquals(yesterday, lightDayOf(yesterday, today, careToday = today), "yesterday picked by hand in the morning is a pick")
        // So while the care day lags today is the lit box, the day just left has none of the picked day's light or neon glow, and what it keeps of its own is fainter than today's.
        val day = lightDayOf(yesterday, today, careToday = yesterday)
        assertEquals(TODAY_LIGHT, dayLightOn(today, today, day))
        assertEquals(0f, dayLightOn(yesterday, today, day))
        assertEquals(0f, dayNeonOn(yesterday, today, day), "the day just left has no neon glow")
        assertTrue(LAST_NIGHT_STRENGTH in 0.3f..0.9f && LAST_NIGHT_STRENGTH < TODAY_LIGHT, "the trail: faint but there, and fainter than today's light ($LAST_NIGHT_STRENGTH)")
    }

    @Test fun aWeekOutOfViewIsBroughtInOnlyAsFarAsItTakes() {
        assertNull(topRowToReveal(12, 10))
        assertNull(topRowToReveal(15, 10))
        assertEquals(9, topRowToReveal(9, 10))
        assertEquals(11, topRowToReveal(16, 10))
    }

    // ---- on the page ----

    @Test fun theLightFliesFromTodayToTheDayPressedWhichThenGlowsAndTodayGoesDownALittle() {
        withLight {
            val r = rig()
            try {
                val target = today.plusDays(14) // two rows below today, in the same column
                val from = r.cell(today)
                val to = r.cell(target)
                val before = r.bitmap()
                save("day_light_before", before)
                r.click(to.center)
                // Where the glow is on the way, a third of the way through its flight (over the week below today's, a box that neither rises nor falls) — it is looked for frame by frame.
                val halfWay = from.center + (to.center - from.center) * SELECT_EASING.transform(0.35f)
                var brightest = 0
                val round = listOf(Offset(16f, 12f), Offset(-16f, 12f), Offset(16f, -12f), Offset(-16f, -12f)).map { halfWay + it }
                fun gain(picture: Bitmap) = round.maxOf { picture.brightness(it.x, it.y) - before.brightness(it.x, it.y) }
                repeat((LIGHT_MOVE_MS / 16) + 4) {
                    r.time += 16_000_000
                    val frame = r.scene.render(r.time).let { image -> Bitmap.makeFromImage(image).also { _ -> image.close() } }
                    val here = gain(frame)
                    if (here > brightest) { brightest = here; save("day_light_on_its_way", frame) }
                }
                assertTrue(LIGHT_FLIES_UNTIL < 1f && brightest > 90, "a glow crosses the grid on its way ($brightest brighter on the way)")
                r.frames(8)
                val after = r.bitmap()
                save("day_light_arrived", after)
                assertTrue(gain(after) <= 8, "and it has gone once the light has arrived (${gain(after)})")
                assertTrue(after.lightIn(to) > before.lightIn(to) + 30, "the day pressed is lit")
                assertTrue(after.glowIn(to) > before.glowIn(to) + 40 && after.glowIn(to) > after.glowIn(from) + 40, "with a white neon glow that today has not: ${after.glowIn(to)} against ${after.glowIn(from)} on today")
                assertTrue(after.lightIn(from) < before.lightIn(from), "today's light has gone down a little (${before.lightIn(from)} -> ${after.lightIn(from)})")
                assertTrue(after.lightIn(from) > before.lightIn(to) + 30, "but it is still lit")
                assertTrue(after.lightIn(to) > after.lightIn(from), "and the day picked is the brighter of the two (${after.lightIn(to)} against ${after.lightIn(from)})")
                val glow = after.getColor((to.right - 5f).toInt(), to.center.y.toInt())
                assertTrue(kotlin.math.abs(glow.ch(16) - glow.ch(0)) < 25, "the glow is white: red ${glow.ch(16)}, green ${glow.ch(8)}, blue ${glow.ch(0)}")
            } finally {
                r.scene.close()
            }
        }
    }

    @Test fun theDateAtTheTopGoesBackToTodayAndTheGlowGoesWithIt() {
        withLight {
            val r = rig()
            try {
                val to = r.cell(today.plusDays(7))
                val from = r.cell(today)
                val start = r.bitmap()
                r.click(to.center)
                r.frames(18)
                assertTrue(r.bitmap().glowIn(to) > start.glowIn(to) + 40, "picked: it glows")
                val (date) = r.bounds("1.1.4")
                r.click(date.center)
                r.frames(18)
                val home = r.bitmap()
                assertEquals(start.glowIn(to).toFloat(), home.glowIn(to).toFloat(), 8f, "the glow has gone")
                assertEquals(start.lightIn(from).toFloat(), home.lightIn(from).toFloat(), 6f, "and all of today's light is back")
                assertEquals(start.glowIn(from).toFloat(), home.glowIn(from).toFloat(), 6f, "today, picked again, has its light and no neon glow")
            } finally {
                r.scene.close()
            }
        }
    }

    // ---- the small hours (2026-12-21) ----

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 10, day, hour, minute)

    /**
     * How bright [cell] is just inside its top edge, near its right-hand corner or its left-hand one (nine tenths or a tenth of the way along): where the trailing light of the day just left is strongest (right) and gone
     * (left). The top edge, because the habit lines of the day run down the sides and the marks sit at the bottom.
     */
    private fun Bitmap.sideLight(cell: Rect, right: Boolean): Int =
        listOf(2f, 3f, 4f).map { down -> brightness(cell.left + cell.width * (if (right) 0.9f else 0.1f), cell.top + down) }.average().toInt()

    @Test fun inTheSmallHoursTodayIsTheLitBoxAndTheDayJustLeftTrailsOffToTheLeft() {
        withLight {
            // 00:30 on the 15th, with ME running since the evening of the 14th: the care day, and so the day the cards are on, went on to the 15th at midnight (2026-12-21); the 14th is the day just left.
            val store = DesktopStore(today, careToday = today.minusDays(1))
            store.refreshToday(at(14, 22))
            store.refreshToday(at(15, 0, 30))
            assertEquals(today, store.today)
            assertEquals(today, store.careToday)
            assertEquals(today.minusDays(1), store.lastNight)
            val r = rig(store)
            try {
                r.frames(20)
                val left = r.cell(today.minusDays(1))
                val now = r.cell(today)
                val plain = r.cell(today.minusDays(2)) // the 13th: no light at all, to compare with
                val shot = r.bitmap()
                save("small_hours_light", shot)
                val numbers = "today right ${shot.sideLight(now, true)} left ${shot.sideLight(now, false)}; the day just left right ${shot.sideLight(left, true)} left ${shot.sideLight(left, false)}; an unlit day right ${shot.sideLight(plain, true)} left ${shot.sideLight(plain, false)}"
                assertTrue(shot.sideLight(now, true) > shot.sideLight(plain, true) + 60 && shot.sideLight(now, false) > shot.sideLight(plain, false) + 60, "today, the new day, is the lit box: $numbers")
                assertTrue(shot.sideLight(left, true) > shot.sideLight(plain, true) + 30, "the day just left still has light along its right-hand side, next to today: $numbers")
                assertTrue(shot.sideLight(left, false) < shot.sideLight(plain, false) + 25, "and none at its left, no neon glow of a picked day: $numbers")
                assertTrue(shot.sideLight(now, true) > shot.sideLight(left, true) + 15, "the day just left is never brighter than today: $numbers")
            } finally {
                r.scene.close()
            }
        }
    }

    @Test fun atMidnightTheLightMovesOnToTheNewDayAtOnceAndNothingFlashesOnTheOldOne() {
        withLight {
            val store = DesktopStore(today.minusDays(1))
            store.refreshToday(at(14, 22))
            val r = rig(store)
            try {
                r.frames(14)
                val old = r.cell(today.minusDays(1))
                val new = r.cell(today)
                val plain = r.cell(today.minusDays(2))
                val evening = r.bitmap()
                assertTrue(evening.sideLight(old, true) > evening.sideLight(plain, true) + 60, "in the evening the 14th is today, and lit")
                save("evening_light", evening)
                val tomorrowPlain = r.cell(today.plusDays(1)) // the 16th: a coming day with no light, to compare the 15th with
                assertTrue(evening.sideLight(new, true) < evening.sideLight(tomorrowPlain, true) + 25, "and the 15th is not yet: the 15th ${evening.sideLight(new, true)}/${evening.sideLight(new, false)}, the 16th ${evening.sideLight(tomorrowPlain, true)}/${evening.sideLight(tomorrowPlain, false)}, the 13th ${evening.sideLight(plain, true)}/${evening.sideLight(plain, false)}, the 14th ${evening.sideLight(old, true)}/${evening.sideLight(old, false)}")
                store.refreshToday(at(15, 0, 1))
                // Frame by frame through the next second: the old day never glows on its left (that would be a picked day's neon glow) — it only keeps the trail along its right-hand side.
                var worstLeft = Int.MIN_VALUE
                repeat(60) {
                    r.time += 16_000_000
                    val frame = r.scene.render(r.time).let { image -> Bitmap.makeFromImage(image).also { _ -> image.close() } }
                    worstLeft = maxOf(worstLeft, frame.sideLight(old, false) - evening.sideLight(plain, false))
                }
                assertTrue(worstLeft < 40, "nothing glows on the left of the day just left while the light moves on ($worstLeft above an unlit day)")
                r.frames(12)
                val night = r.bitmap()
                save("midnight_light", night)
                assertTrue(night.sideLight(new, true) > night.sideLight(plain, true) + 60, "the new day is lit: ${night.sideLight(new, true)} against ${night.sideLight(plain, true)}")
                assertTrue(night.sideLight(old, true) > night.sideLight(plain, true) + 30 && night.sideLight(old, false) < night.sideLight(plain, false) + 25, "the old one keeps the trail on its right-hand side only")
                assertTrue(night.sideLight(new, true) > night.sideLight(old, true) + 15, "and is the brighter")
            } finally {
                r.scene.close()
            }
        }
    }

    @Test fun thereIsNoDateBlockOrTodayButtonAboveTheLeftColumnAnyMore() {
        val r = rig()
        try {
            r.dev.enabled = true
            r.frames(4)
            assertTrue(listOf("1.19", "1.19.1", "1.19.2", "1.19.3", "1.19.4").none { it in r.dev.groups }, "PC1.19 and its arrows and Today button are gone")
            val header = assertNotNull(r.dev.groups["1.1"]?.bounds, "the page header")
            val todo = assertNotNull(r.dev.groups["1.16"]?.bounds, "the To do card")
            assertTrue(todo.top - header.bottom in 0f..24f, "To do comes straight under the header: ${header.bottom}, ${todo.top}")
        } finally {
            r.scene.close()
        }
    }
}
