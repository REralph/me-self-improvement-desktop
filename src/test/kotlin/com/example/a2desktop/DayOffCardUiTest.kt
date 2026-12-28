package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DayOffTimerStore
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.LinkWorkShift
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.logic.buildWorkSchedule
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.CellWork
import com.example.a2desktop.ui.DAY_OFF_HEADLINE_LONG_SP
import com.example.a2desktop.ui.DAY_OFF_HEADLINE_SP
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.cellFor
import com.example.a2desktop.ui.dayOffHeadlineSp
import com.example.a2desktop.ui.mondayOf
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The 👾 countdown card at the top of the Calendar's right-hand column, above the Vitality card, and the 👾 beside the Phone in the top bar that shows and hides it (PC0.11; the chip on the Habits card, PC1.6.1,
 * was taken away on 2026-12-07): where they are, opening and closing, the time left, the three words under it (Automatic, Pick your own date and the time, written like the date at the top of the Calendar, the
 * chosen one with a white neon line under it), the main calendar that is armed to pick a day, and the time typed straight over its own words, and that what it shows follows the clock. The groups are found by
 * their Reference-mode numbers (PC0.11 the 👾 button, PC1.14 the card, PC1.14.1 the time left, PC1.14.8 Automatic, PC1.14.9 Pick your own date, PC1.14.16 the time, PC1.14.10 the place it is typed, PC1.14.18
 * the ✓ beside it) so nothing here depends on a pixel position — except inside the calendar, whose days are worked out from its bounds.
 */
@OptIn(ExperimentalComposeUiApi::class)
class DayOffCardUiTest {
    private val london = ZoneId.of("Europe/London")
    private val width = 1360
    private val height = 1700 // tall: the card and everything under it in its column are in view

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode, val timer: DayOffTimerStore, val clock: Clock) {
        var time = 0L
    }

    /** The time the card sees; tests move it. */
    private class Clock(var now: ZonedDateTime)

    private val dummy = java.awt.Panel()

    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    /** Mon 9 – Thu 12 and Mon 16 – Thu 19 at work, Fri–Sun off, every day from 9 to 22 read. */
    private fun storeWithRota(): DesktopStore {
        val store = DesktopStore(nov(11))
        store.applySnapshot(
            LinkSnapshot(
                generatedAtMillis = 1, todayEpochDay = nov(11).toEpochDay(), deviceName = "Phone",
                workShifts = listOf(9, 10, 11, 12, 16, 17, 18, 19).map { LinkWorkShift(nov(it).toEpochDay(), 9 * 60, 17 * 60) },
                workCoveredDays = (9..22).map { nov(it).toEpochDay() },
            ),
        )
        return store
    }

    private fun rig(
        store: DesktopStore = storeWithRota(),
        now: ZonedDateTime = ZonedDateTime.of(2026, 11, 11, 14, 0, 0, 0, london),
        timer: DayOffTimerStore = DayOffTimerStore(null),
        open: Boolean = false,
        page: Page = Page.CALENDAR,
    ): Rig {
        val dir = Files.createTempDirectory("a2-dayoff-ui").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val clock = Clock(now)
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            A2Theme { A2App(store, link, page, dev = dev, dayOff = timer, dayOffClock = { clock.now }, initialDayOffOpen = open) }
        }
        return Rig(scene, dev, timer, clock).also { it.settle() }
    }

    private fun Rig.settle(frames: Int = 14): Image {
        var image: Image? = null
        repeat(frames) {
            time += 50_000_000
            image?.close() // each frame is a 9 MB native picture nothing else uses: let go of it now rather than whenever the garbage collector gets to it
            image = scene.render(time)
        }
        return image!!
    }

    /** Where group [id] is, or null if it isn't on screen. Reference mode is only on while looking, so its labels never catch a click. */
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

    /** Presses the 👾 beside the Phone (PC0.11): the countdown card shows, or hides. */
    private fun Rig.clickButton() = click(assertNotNull(where("0.11"), "the 👾 beside the Phone (PC0.11)").center)

    private fun Rig.clickGroup(id: String) = click(assertNotNull(where(id), "group $id").center)

    /** Presses "Pick your own date": the main calendar is armed (nothing drops down: the card stays as short as it was). */
    private fun Rig.openPicker() = clickGroup("1.14.9")

    /** Presses the time (PC1.14.16): it becomes a place to type in (PC1.14.10), all of it selected and with the keyboard. */
    private fun Rig.openTime() = clickGroup("1.14.16")

    /** Presses the ✓ beside the time being typed (PC1.14.18): the words come back. */
    private fun Rig.closeTime() = clickGroup("1.14.18")

    private fun Rig.pointerAway() {
        scene.sendPointerEvent(PointerEventType.Move, Offset(5f, 400f))
        settle(2)
    }

    private fun Rig.shot(name: String) {
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(settle().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    // ---- the keyboard ----

    private fun composeKeyEvent(awt: java.awt.event.KeyEvent): KeyEvent {
        val internal = Class.forName("androidx.compose.ui.input.key.KeyEvent_desktopKt")
            .getMethod("toComposeEvent", java.awt.event.KeyEvent::class.java).invoke(null, awt)
        return KeyEvent::class.java.getMethod("box-impl", Any::class.java).invoke(null, internal) as KeyEvent
    }

    /** Types [text] one character at a time as real AWT KEY_TYPED events, to whatever has the keyboard. */
    private fun Rig.type(text: String) {
        for (c in text) {
            scene.sendKeyEvent(composeKeyEvent(java.awt.event.KeyEvent(dummy, java.awt.event.KeyEvent.KEY_TYPED, time / 1_000_000, 0, java.awt.event.KeyEvent.VK_UNDEFINED, c)))
            time += 16_000_000
            scene.render(time).close()
        }
        settle(3)
    }

    /** Types [text] as a burst: every key arrives before the next frame is drawn, as when it is typed fast (or sent by a program). */
    private fun Rig.typeBurst(text: String) {
        for (c in text) {
            scene.sendKeyEvent(composeKeyEvent(java.awt.event.KeyEvent(dummy, java.awt.event.KeyEvent.KEY_TYPED, time / 1_000_000, 0, java.awt.event.KeyEvent.VK_UNDEFINED, c)))
        }
        settle(3)
    }

    /** One press and release of the key with AWT code [code]. */
    private fun Rig.press(code: Int, char: Char = java.awt.event.KeyEvent.CHAR_UNDEFINED, shift: Boolean = false) {
        for (kind in listOf(java.awt.event.KeyEvent.KEY_PRESSED, java.awt.event.KeyEvent.KEY_RELEASED)) {
            val modifiers = if (shift) java.awt.event.InputEvent.SHIFT_DOWN_MASK else 0
            scene.sendKeyEvent(composeKeyEvent(java.awt.event.KeyEvent(dummy, kind, time / 1_000_000, modifiers, code, char)))
            time += 16_000_000
            scene.render(time).close()
        }
        settle(3)
    }

    private fun Rig.tab() = press(java.awt.event.KeyEvent.VK_TAB, '\t')

    // ---- the main calendar's days, worked out from its bounds (PC1.2.1, the scrolling weeks): it rests on November 2026 with Mon 26 Oct at the top, six rows 6 dp apart ----

    private val gridGap = 6f

    /** The cell of [date] in the main month grid while it rests on November 2026. */
    private fun Rig.gridCell(date: LocalDate): Rect {
        val grid = assertNotNull(where("1.2.1"), "the month grid's weeks (PC1.2.1)")
        val rowHeight = (grid.height - gridGap * 5) / 6f
        val cellWidth = (grid.width - gridGap * 6) / 7f
        val row = ChronoUnit.WEEKS.between(mondayOf(nov(1)), mondayOf(date)).toInt()
        val column = date.dayOfWeek.value - 1
        val left = grid.left + column * (cellWidth + gridGap)
        val top = grid.top + row * (rowHeight + gridGap)
        return Rect(left, top, left + cellWidth, top + rowHeight)
    }

    /** Presses [date] on the main calendar. */
    private fun Rig.pressDay(date: LocalDate) = click(gridCell(date).center)

    private fun Bitmap.pixelsDiffer(other: Bitmap, area: Rect): Boolean {
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            if (getColor(x, y) != other.getColor(x, y)) return true
        }
        return false
    }

    /** The biggest step any colour channel took between this picture and [other], anywhere in [area]. */
    private fun Bitmap.mostChange(other: Bitmap, area: Rect): Int {
        var most = 0
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val a = getColor(x, y)
            val b = other.getColor(x, y)
            for (shift in listOf(0, 8, 16)) most = maxOf(most, kotlin.math.abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)))
        }
        return most
    }

    /** True when [area] is one colour, give or take the card's faint gradient (a few steps a channel): nothing is drawn in it. Writing is far brighter than that. */
    private fun Bitmap.isFlat(area: Rect): Boolean {
        val first = getColor(area.left.toInt(), area.top.toInt())
        fun channel(c: Int, shift: Int) = (c shr shift) and 0xFF
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val c = getColor(x, y)
            if (listOf(0, 8, 16).any { kotlin.math.abs(channel(c, it) - channel(first, it)) > 6 }) return false
        }
        return true
    }

    /**
     * How brightly the white neon line under the word at [word] is lit: the brightest step, away from the card's own dark, in the strip just under the word's writing (the last 4 dp of its box and 2 below).
     * Nothing is drawn there under a word that is not the chosen one.
     */
    private fun Bitmap.underline(word: Rect): Int {
        var most = 0
        for (y in (word.bottom - 2f).toInt()..(word.bottom + 1f).toInt()) for (x in (word.left + word.width * 0.3f).toInt() until (word.right - word.width * 0.3f).toInt()) {
            val c = getColor(x, y)
            most = maxOf(most, minOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)) // white: all three channels high
        }
        return most
    }

    /** How many pixels of [area] are the countdown's neon green (the big time left). */
    private fun Bitmap.greenPixels(area: Rect): Int {
        var count = 0
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val c = getColor(x, y)
            if (((c shr 8) and 0xFF) > 200 && ((c shr 16) and 0xFF) < 140 && (c and 0xFF) < 180) count++ // the big line's green and the buttons' neon
        }
        return count
    }

    private fun Image.toBitmap(): Bitmap = Bitmap.makeFromImage(this)

    private val whole = Rect(0f, 0f, 1360f, 1700f)

    // ---- the 👾 button ----

    @Test fun theAlienIsBackBesideThePhoneInTheTopBarAndTheOldNumberStaysRetired() {
        val r = rig()
        try {
            assertNull(r.where("0.5"), "the first top-bar 👾 (PC0.5) stays retired")
            val phone = assertNotNull(r.where("0.8"), "the jelly phone")
            val alien = assertNotNull(r.where("0.11"), "the 👾 beside it (PC0.11, 2026-12-02: \"the alien should be beside the phone\")")
            val settings = assertNotNull(r.where("0.9"), "Settings")
            assertTrue(alien.left >= phone.right - 6f && alien.left - phone.right < 24f, "right beside the phone: phone $phone, alien $alien")
            assertTrue(alien.right <= settings.left + 1f, "before Settings: alien $alien, settings $settings")
            assertEquals(phone.center.y, alien.center.y, 4f, "on the same line")
            assertTrue(alien.bottom <= 46f, "inside the top bar")
            assertNull(r.where("1.6.1"), "and the 👾 chip on the Habits section (PC1.6.1) is gone since 2026-12-07: this is the only 👾 button")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theAlienBesideThePhoneShowsAndHidesTheCountdownAndIsLitByAPurpleGlowAndNothingElse() {
        val r = rig()
        try {
            assertNull(r.where("1.14"), "the card is not showing")
            val area = assertNotNull(r.where("0.11"))
            r.pointerAway()
            val hidden = r.settle().toBitmap()
            r.clickGroup("0.11")
            assertNotNull(r.where("1.14"), "pressed: the countdown card with the hours and minutes")
            r.pointerAway()
            val shown = r.settle().toBitmap()
            assertTrue(shown.purplePixels(area) > hidden.purplePixels(area) + 100, "a purple glow comes up behind the 👾: ${shown.purplePixels(area)} purple pixels against ${hidden.purplePixels(area)}")
            // ... and nothing else: no circle, no box. The glow follows the 👾's own shape, so by the button's corners it has all but faded away.
            for (corner in listOf(Rect(area.left, area.top, area.left + 3f, area.top + 3f), Rect(area.right - 3f, area.bottom - 3f, area.right, area.bottom))) {
                val change = shown.mostChange(hidden, corner)
                assertTrue(change <= 40, "no box round it: the corner $corner changed by $change")
            }
            r.clickGroup("0.11")
            assertNull(r.where("1.14"), "pressed again: the card goes")
        } finally {
            r.scene.close()
        }
    }

    @Test fun fromAnotherPageTheAlienGoesToTheCalendarWithTheCountdownShowing() {
        val r = rig(page = Page.GYM)
        try {
            assertNull(r.where("1.2"), "on the Gym page there is no month grid")
            r.clickGroup("0.11")
            assertNotNull(r.where("1.2"), "the Calendar")
            assertNotNull(r.where("1.14"), "with the countdown card showing")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTimeLeftFollowsTheClockTheTimeToCountToAndThePick() {
        fun timeLeft(now: ZonedDateTime, timer: DayOffTimerStore = DayOffTimerStore(null)): Pair<Bitmap, Rect> {
            val r = rig(now = now, timer = timer, open = true)
            try {
                val area = assertNotNull(r.where("1.14.1"), "the time left (PC1.14.1)")
                r.pointerAway()
                return r.settle().toBitmap() to area
            } finally {
                r.scene.close()
            }
        }
        val afternoon = ZonedDateTime.of(2026, 11, 11, 14, 0, 0, 0, london)
        val (base, area) = timeLeft(afternoon)
        val (same, _) = timeLeft(afternoon)
        val (later, _) = timeLeft(afternoon.plusMinutes(1))
        val (otherTime, _) = timeLeft(afternoon, DayOffTimerStore(null).also { it.changeTime(LocalTime.of(7, 0)) })
        val (picked, _) = timeLeft(afternoon, DayOffTimerStore(null).also { it.pick(nov(20), LocalTime.of(8, 30)) })
        val (passed, _) = timeLeft(afternoon, DayOffTimerStore(null).also { it.pick(nov(10), LocalTime.of(8, 30)) })
        assertFalse(base.pixelsDiffer(same, area), "the same moment draws the same time left")
        assertTrue(base.pixelsDiffer(later, area), "a minute later: the minutes have changed")
        assertTrue(base.pixelsDiffer(otherTime, area), "another time to count to: another time left")
        assertTrue(base.pixelsDiffer(picked, area), "a date picked: it counts to that date")
        // 2026-12-02: a picked moment that has gone by is let go — the countdown goes back to the next days off by itself — so it reads exactly as it does on Automatic.
        assertFalse(base.pixelsDiffer(passed, area), "a moment that has passed: it counts to the next days off again, as on Automatic")
    }

    @Test fun aDateMonthsAwayKeepsTheBigLineOnOneLine() {
        // 2026-12-06: a date months away is said in months, days and hours — "2 months 20 days 17 hours 5 minutes" on the card (35 letters, set a little smaller): it still fits.
        val far = DayOffTimerStore(null).also { it.pick(LocalDate.of(2027, 2, 1), LocalTime.of(7, 5)) }
        val automatic = rig(open = true)
        val months = rig(timer = far, open = true)
        try {
            val usual = assertNotNull(automatic.where("1.14.1"), "the time left, on Automatic")
            val long = assertNotNull(months.where("1.14.1"), "the time left, months away")
            assertTrue(long.height < usual.height + 2f, "the big line is one line either way: ${long.height} against ${usual.height}")
            assertTrue(long.right <= assertNotNull(months.where("1.14")).right, "and inside the card")
        } finally {
            automatic.scene.close()
            months.scene.close()
        }
    }

    @Test fun theBigLineIsSetSmallerOnlyWhenItsWordsAreLong() {
        assertEquals(DAY_OFF_HEADLINE_SP, dayOffHeadlineSp("1 day 18 hours 30 minutes"))
        assertEquals(DAY_OFF_HEADLINE_SP, dayOffHeadlineSp("26 days 6 hours 49 minutes"))
        assertEquals(DAY_OFF_HEADLINE_LONG_SP, dayOffHeadlineSp("1 month 26 days 6 hours 49 minutes"))
        assertEquals(DAY_OFF_HEADLINE_LONG_SP, dayOffHeadlineSp("36 months 30 days 23 hours 59 minutes"))
    }

    /** How many pixels of [area] are purple (red and blue well above green): the 👾 itself, or the glow behind it. */
    private fun Bitmap.purplePixels(area: Rect): Int {
        var count = 0
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val c = getColor(x, y)
            if (((c shr 16) and 0xFF) - ((c shr 8) and 0xFF) > 25 && (c and 0xFF) - ((c shr 8) and 0xFF) > 40) count++
        }
        return count
    }

    // ---- the card opens straight on the time left (the line above it, PC1.14.17, went on 2026-12-13) ----

    @Test fun theCardOpensStraightOnTheTimeLeftWithNoLineAboveIt() {
        val r = rig(open = true)
        try {
            assertNull(r.where("1.14.17"), "the line that said where the date comes from is gone")
            val left = assertNotNull(r.where("1.14.1"), "the time left")
            r.pointerAway()
            assertTrue(r.settle().toBitmap().greenPixels(left) > 40, "the big green line")
        } finally {
            r.scene.close()
        }
    }

    // ---- where the card is, and showing and hiding it ----

    @Test fun theCardIsNotThereUntilItIsOpened() {
        val r = rig()
        try {
            assertNull(r.where("1.14"), "hidden: nothing is added to the Calendar")
            assertNotNull(r.where("1.15"), "the Vitality card is there")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theCardSitsAtTheTopOfTheRightHandColumnAboveTheVitalityCard() {
        val r = rig(open = true)
        try {
            val card = assertNotNull(r.where("1.14"), "the countdown card (PC1.14)")
            val vitality = assertNotNull(r.where("1.15"), "the Vitality card (PC1.15)")
            val todo = assertNotNull(r.where("1.16"), "the To do card (PC1.16)")
            assertTrue(todo.right < card.left, "To do moved to the left-hand column (2026-12-13)")
            assertTrue(card.bottom <= vitality.top, "above the Vitality card: card bottom ${card.bottom}, Vitality top ${vitality.top}")
            assertEquals(card.left, vitality.left, 1f, "the same column")
            assertEquals(card.width, vitality.width, 1f, "the same width")
            assertTrue(card.top < 120f, "right at the top of the page (below the bar): ${card.top}")
            assertTrue(card.left > width * 0.6f, "in the right-hand column: ${card.left}")
            assertNull(r.where("0.6"), "there is no panel sliding up from the bottom any more")
            r.shot("dayoff_card")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theButtonShowsTheCardAndHidesItAgain() {
        val r = rig()
        try {
            r.clickButton()
            assertNotNull(r.where("1.14"))
            r.clickButton()
            assertNull(r.where("1.14"))
        } finally {
            r.scene.close()
        }
    }

    @Test fun theCardHasNoCrossTheAlienPutsItAway() {
        val r = rig(open = true)
        try {
            assertNull(r.where("1.14.13"), "the cross went on 2026-12-13")
            r.clickButton()
            assertNull(r.where("1.14"))
        } finally {
            r.scene.close()
        }
    }

    // ---- what is in the card: the time left and three words, nothing else ----

    @Test fun theCardIsTheTimeLeftAndThreeWordsSideBySideAndNothingElse() {
        val r = rig(open = true)
        try {
            val card = r.where("1.14")!!
            val left = assertNotNull(r.where("1.14.1"), "the time left")
            val automatic = assertNotNull(r.where("1.14.8"), "the Automatic button (PC1.14.8)")
            val pick = assertNotNull(r.where("1.14.9"), "the Pick your own date button (PC1.14.9)")
            val time = assertNotNull(r.where("1.14.16"), "the time (PC1.14.16)")
            assertTrue(left.bottom <= automatic.top, "the words are under the time left")
            assertTrue(automatic.right <= pick.left + 1f && pick.right <= time.left + 1f, "Automatic, Pick your own date, then the time, left to right")
            assertEquals(automatic.top, pick.top, 1f, "side by side")
            assertEquals(automatic.top, time.top, 1f, "the time is on the same row: the card does not grow upwards or downwards for it")
            assertTrue(time.width < automatic.width && time.width < pick.width, "and the time is the smallest of the three")
            assertEquals(30f, automatic.height, 1f, "one line of text")
            assertEquals(30f, time.height, 1f, "the time is one line too")
            listOf(left, automatic, pick, time).forEach { assertTrue(it.left >= card.left && it.right <= card.right && it.bottom <= card.bottom, "inside the card") }
            assertTrue(left.top - card.top < 24f, "no title above the time left, just the card's own edge: ${left.top - card.top}")
            // Nothing else: no calendar, no place to type in until the time is pressed, no number pad, no wheels, no Use automatic, no hint.
            listOf("1.14.7", "1.14.10", "1.14.11", "1.14.12", "1.14.14", "1.14.18", "1.14.4", "1.14.5", "1.14.6").forEach { assertNull(r.where(it), "$it is not showing") }
            r.shot("dayoff_card_closed")
        } finally {
            r.scene.close()
        }
    }

    @Test fun noWordIsCutOffAtTheEdge() {
        val r = rig(open = true)
        try {
            r.settle()
            // The words are the buttons (no box round them): none may be squeezed narrower than itself (the first three-button row cut "Pick your own date" to "Pick your own dat").
            listOf("👾 Automatic", "📅 Pick your own date", "🕒 ").forEach { label ->
                assertEquals(false, r.scene.isCutOff(label), "the label starting \"$label\" is all there")
            }
        } finally {
            r.scene.close()
        }
    }

    @Test fun theRetiredNumbersAreNotReused() {
        val r = rig(open = true)
        try {
            r.openPicker()
            // PC1.14.2 and PC1.14.3 (the date and month wheels), PC1.14.4 and PC1.14.5 (the hour and minute wheels), PC1.14.6 (Use automatic) and PC0.6.x (the old
            // bottom panel) are retired: the words, the main calendar and typing the time replace them (PC1.14.7, the card's own calendar of three rows of weeks, went on 2026-11-26;
            // PC1.14.14, the hint line, and PC0.5, the top bar's 👾 button, on 2026-11-29; PC1.14.11, the number pad's key, and PC1.14.12, the pad, on 2026-12-14).
            r.openTime()
            listOf("1.14.2", "1.14.3", "1.14.4", "1.14.5", "1.14.6", "1.14.7", "1.14.11", "1.14.12", "1.14.14", "0.5", "0.6", "0.6.1", "0.6.2", "0.6.3").forEach { assertNull(r.where(it), it) }
        } finally {
            r.scene.close()
        }
    }

    @Test fun untilADateIsPickedNothingIsPickedAndTheTimeIsEightThirty() {
        val r = rig(open = true)
        try {
            assertNull(r.timer.pickedDate)
            assertEquals(LocalTime.of(8, 30), r.timer.time)
        } finally {
            r.scene.close()
        }
    }

    // ---- the words, and which of them is lit ----

    @Test fun theChosenWordHasAWhiteNeonLineUnderItAndTheOthersHaveNone() {
        val automatic = rig(open = true)
        val picked = rig(open = true, timer = DayOffTimerStore(null).also { it.pick(nov(20), LocalTime.of(8, 30)) })
        try {
            automatic.pointerAway(); picked.pointerAway()
            val a = automatic.settle().toBitmap()
            val p = picked.settle().toBitmap()
            val (aAuto, aPick, aTime) = Triple(automatic.where("1.14.8")!!, automatic.where("1.14.9")!!, automatic.where("1.14.16")!!)
            assertTrue(a.underline(aAuto) > 180, "counting to the next days off: Automatic has its white line (${a.underline(aAuto)})")
            assertTrue(a.underline(aPick) < 80, "and Pick your own date has none (${a.underline(aPick)})")
            assertTrue(a.underline(aTime) < 80, "nor has the time (${a.underline(aTime)})")
            val (pAuto, pPick) = picked.where("1.14.8")!! to picked.where("1.14.9")!!
            assertTrue(p.underline(pAuto) < 80, "a date picked: Automatic's line is out (${p.underline(pAuto)})")
            assertTrue(p.underline(pPick) > 180, "and Pick your own date has it (${p.underline(pPick)})")
            automatic.shot("dayoff_card_automatic_words")
            picked.shot("dayoff_card_picked_words")
        } finally {
            automatic.scene.close()
            picked.scene.close()
        }
    }

    @Test fun pressingPickYourOwnDatePutsAutomaticsLineOutAtOnceAndAutomaticPutsItBack() {
        // The fault of 2026-12-14: Automatic stayed lit while the calendar was armed, so two were lit at once.
        val r = rig(open = true)
        try {
            r.openPicker()
            r.pointerAway()
            var bitmap = r.settle().toBitmap()
            assertTrue(bitmap.underline(r.where("1.14.9")!!) > 180, "Pick your own date is lit as soon as it is pressed")
            assertTrue(bitmap.underline(r.where("1.14.8")!!) < 80, "and Automatic is not (${bitmap.underline(r.where("1.14.8")!!)})")
            r.clickGroup("1.14.8")
            r.pointerAway()
            bitmap = r.settle().toBitmap()
            assertTrue(bitmap.underline(r.where("1.14.8")!!) > 180, "Automatic again: its line is back")
            assertTrue(bitmap.underline(r.where("1.14.9")!!) < 80, "and Pick your own date's is out")
        } finally {
            r.scene.close()
        }
    }

    @Test fun pickYourOwnDateArmsTheMainCalendarAndAddsNothingToTheCardAndPressingItAgainPutsTheArmingAway() {
        val r = rig(open = true)
        try {
            val cardBefore = r.where("1.14")!!
            val vitalityBefore = r.where("1.15")!!
            val pick = r.where("1.14.9")!!
            r.pointerAway()
            val before = r.settle().toBitmap()
            r.openPicker()
            r.pointerAway()
            assertTrue(r.settle().toBitmap().pixelsDiffer(before, pick), "the words now say 'Press a day…' and are lit")
            assertEquals(cardBefore.height, r.where("1.14")!!.height, 1f, "arming adds nothing to the card: no hint line — it stays as short as it was")
            listOf("1.14.10", "1.14.11", "1.14.12", "1.14.14").forEach { assertNull(r.where(it), "$it is not down") }
            assertNull(r.where("1.14.7"), "and no calendar of its own — the main calendar is what is picked on")
            assertNull(r.timer.pickedDate, "arming it picks nothing")
            r.shot("dayoff_card_armed")
            r.openPicker()
            r.pointerAway()
            assertFalse(r.settle().toBitmap().pixelsDiffer(before, pick), "pressed again: the words are as they were")
            assertEquals(vitalityBefore.top, r.where("1.15")!!.top, 1f, "and the Vitality card has not moved")
            r.pressDay(nov(20))
            assertNull(r.timer.pickedDate, "no longer armed: a day pressed is only looked at")
        } finally {
            r.scene.close()
        }
    }

    @Test fun pressingTheTimeTurnsItIntoAPlaceToTypeInWhereItStandsAndNothingDropsDown() {
        val r = rig(open = true)
        try {
            val vitalityBefore = r.where("1.15")!!
            val cardBefore = r.where("1.14")!!
            val words = assertNotNull(r.where("1.14.16"), "the time (PC1.14.16)")
            assertNull(r.where("1.14.10"), "nothing to type in yet")
            assertNull(r.where("1.14.18"), "and no ✓")
            r.openTime()
            val box = assertNotNull(r.where("1.14.10"), "pressed: the time is a place to type in")
            val done = assertNotNull(r.where("1.14.18"), "with a ✓")
            assertEquals(words.center.y, box.center.y, 3f, "where the words were, not under the card")
            assertTrue(done.left >= box.right - 1f, "the ✓ is to the right of the time: $box, $done")
            assertEquals(cardBefore.height, r.where("1.14")!!.height, 1f, "nothing drops down: the card is as it was")
            assertEquals(vitalityBefore.top, r.where("1.15")!!.top, 1f, "and the Vitality card has not moved")
            r.shot("dayoff_card_time_being_typed")
            r.closeTime()
            listOf("1.14.10", "1.14.18").forEach { assertNull(r.where(it), "$it put away again") }
            assertNotNull(r.where("1.14.16"), "the words are back")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTimeNeverHasALineUnderItAndSaysTheTimeItCountsTo() {
        val early = rig(open = true)
        val late = rig(open = true, timer = DayOffTimerStore(null).also { it.changeTime(LocalTime.of(19, 45)) })
        try {
            early.pointerAway(); late.pointerAway()
            val area = early.where("1.14.16")!!
            assertTrue(early.settle().toBitmap().pixelsDiffer(late.settle().toBitmap(), area), "the words say 08:30 or 19:45")
            assertTrue(early.settle().toBitmap().underline(area) < 80, "no line under it at rest")
            early.openTime(); early.pointerAway()
            val box = early.where("1.14.10")!!
            val row = Rect(box.left, area.top, box.right, area.bottom)
            assertTrue(early.settle().toBitmap().underline(row) < 80, "and none while it is typed (${early.settle().toBitmap().underline(row)})")
        } finally {
            early.scene.close()
            late.scene.close()
        }
    }

    @Test fun theNextDayPressedOnTheMainCalendarIsTheDateAtTheSameTimeAndTheCalendarStaysArmedForTheNext() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.pressDay(nov(20))
            assertEquals(nov(20), r.timer.pickedDate, "the day pressed on the main calendar is the date")
            assertEquals(LocalTime.of(8, 30), r.timer.time, "at the time already set")
            r.pressDay(nov(21))
            assertEquals(nov(21), r.timer.pickedDate, "still armed (2026-11-27): the next day pressed is the new date")
            r.shot("dayoff_card_picked_on_calendar")
        } finally {
            r.scene.close()
        }
    }

    @Test fun everyDayPressedWhileArmedIsTheNewDateAndTheHoursAndMinutesOnTopChangeAtOnce() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.pressDay(nov(20))
            r.pointerAway()
            val first = r.settle().toBitmap()
            val top = r.where("1.14.1")!!
            r.pressDay(nov(25))
            assertEquals(nov(25), r.timer.pickedDate, "the next day pressed is the new date — no need to press Pick your own date again")
            r.pointerAway()
            assertTrue(r.settle().toBitmap().pixelsDiffer(first, top), "and the time left on top is the new one, at once")
            r.pressDay(nov(13))
            assertEquals(nov(13), r.timer.pickedDate, "and again, any day from today on")
            r.pressDay(nov(5))
            assertEquals(nov(13), r.timer.pickedDate, "a day that has gone is only looked at")
            r.pressDay(nov(14))
            assertEquals(nov(14), r.timer.pickedDate, "and the calendar stays armed: the next day pressed is the date")
        } finally {
            r.scene.close()
        }
    }

    @Test fun pressingPickYourOwnDateAgainPutsTheArmingAwayButKeepsTheDateAndTheCardCountingToIt() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.pressDay(nov(20))
            r.openPicker() // the words again: stop picking
            assertEquals(nov(20), r.timer.pickedDate, "the date stays")
            r.pressDay(nov(25))
            assertEquals(nov(20), r.timer.pickedDate, "no longer armed: a day pressed now is only looked at")
            r.openPicker() // arm again
            r.pressDay(nov(25))
            assertEquals(nov(25), r.timer.pickedDate, "armed again, it is the date")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aDayPressedOnTheMainCalendarWithNothingArmedJustShowsThatDay() {
        val r = rig(open = true)
        try {
            r.pressDay(nov(20))
            assertNull(r.timer.pickedDate, "nothing was armed: the countdown is untouched")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aDayBeforeTodayIsNotTakenAndTheCalendarStaysArmedForAnother() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.pressDay(nov(5))
            assertNull(r.timer.pickedDate, "a day that has gone can't be counted to")
            r.pressDay(nov(12))
            assertEquals(nov(12), r.timer.pickedDate, "tomorrow can be: the calendar stayed armed for another")
        } finally {
            r.scene.close()
        }
    }

    @Test fun automaticGoesBackToTheNextDaysOffAndPutsTheArmingAway() {
        val r = rig(open = true)
        val automatic = rig(open = true)
        try {
            r.openPicker()
            r.pressDay(nov(14))
            assertEquals(nov(14), r.timer.pickedDate)
            r.clickGroup("1.14.8")
            assertNull(r.timer.pickedDate, "counting to the next days off by itself again")
            r.click(r.gridCell(nov(11)).center) // look at today again, as the other card's page has it
            r.pointerAway(); automatic.pointerAway()
            val area = r.where("1.14")!!
            assertFalse(r.settle().toBitmap().pixelsDiffer(automatic.settle().toBitmap(), area), "the card is exactly as if nothing had ever been picked")
        } finally {
            r.scene.close()
            automatic.scene.close()
        }
    }

    @Test fun automaticWhileItIsAlreadyAutomaticJustPutsTheArmingAway() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.clickGroup("1.14.8")
            assertNull(r.timer.pickedDate)
            r.pressDay(nov(20))
            assertNull(r.timer.pickedDate, "the calendar is not armed any more")
        } finally {
            r.scene.close()
        }
    }

    @Test fun closingTheCardPutsTheArmingAwayToo() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.clickButton()          // the 👾 closes the card
            assertNull(r.where("1.14"), "the card is away")
            r.clickButton()          // and back
            r.pressDay(nov(20))
            assertNull(r.timer.pickedDate, "a day pressed now is only a day looked at: the arming did not wait behind")
        } finally {
            r.scene.close()
        }
    }

    // ---- the time: typed over its own words, with the colon put in by itself ----

    @Test fun pressingTheTimeGivesItTheKeyboardSoANewOneCanBeTypedAtOnce() {
        val r = rig(open = true)
        try {
            r.openPicker()
            r.pressDay(nov(14))
            r.openTime()
            r.type("1730") // nothing else clicked: the time has the keyboard, all of it selected
            assertEquals(LocalTime.of(17, 30), r.timer.time, "typed 1730: the colon went in by itself and the whole time was used at once")
            assertEquals(nov(14), r.timer.pickedDate, "the date stays")
            r.shot("dayoff_card_time_typed")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTimeCanBeTypedBeforeAnyDayIsPressedAndItIsTheTimeItCountsToOnTheDaysOff() {
        val r = rig(open = true)
        try {
            r.openTime()
            r.type("0745")
            assertEquals(LocalTime.of(7, 45), r.timer.time)
            assertNull(r.timer.pickedDate, "no day was pressed: it is the time of day it counts to on the days off")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aNewTimeTypedOverAWholeOneStartsAgainInsteadOfBeingLostOffTheEnd() {
        val r = rig(open = true)
        try {
            r.openTime()
            r.type("0830")
            r.type("945") // there was a whole time: this is a new one, 9:45, not "0830" with digits lost
            assertEquals(LocalTime.of(9, 45), r.timer.time)
            r.type("2000")
            assertEquals(LocalTime.of(20, 0), r.timer.time)
        } finally {
            r.scene.close()
        }
    }

    @Test fun aBurstOfKeysTypedBetweenTwoFramesAllCountEvenOverAWholeTime() {
        val r = rig(open = true)
        try {
            r.openTime()
            r.typeBurst("0830")
            assertEquals(LocalTime.of(8, 30), r.timer.time, "four keys at once into the selected time")
            r.typeBurst("1852")
            assertEquals(LocalTime.of(18, 52), r.timer.time, "and four more over the whole time that is now there: all four count, none is lost")
            r.typeBurst("945")
            assertEquals(LocalTime.of(9, 45), r.timer.time, "three keys make 9:45")
        } finally {
            r.scene.close()
        }
    }

    @Test fun enterUsesAShortTimeAndBringsTheWordsBack() {
        val r = rig(open = true)
        try {
            r.openTime()
            r.type("17")
            assertEquals(LocalTime.of(8, 30), r.timer.time, "17 alone is not a whole time yet")
            r.press(java.awt.event.KeyEvent.VK_ENTER, '\n')
            assertEquals(LocalTime.of(17, 0), r.timer.time, "Enter makes it 17:00")
            assertNull(r.where("1.14.10"), "and the words are back")
            assertNotNull(r.where("1.14.16"))
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTickAndLeavingTheTimeUseAShortTimeToo() {
        val byTick = rig(open = true)
        val byLeaving = rig(open = true)
        try {
            byTick.openTime()
            byTick.type("17")
            byTick.closeTime()
            assertEquals(LocalTime.of(17, 0), byTick.timer.time, "the ✓ makes it 17:00")
            byLeaving.openTime()
            byLeaving.type("19")
            byLeaving.clickGroup("1.14.8") // Automatic takes the keyboard
            assertEquals(LocalTime.of(19, 0), byLeaving.timer.time, "leaving it makes it 19:00")
            assertNull(byLeaving.where("1.14.10"), "and the words are back")
        } finally {
            byTick.scene.close()
            byLeaving.scene.close()
        }
    }

    @Test fun escPutsBackTheTimeThereWas() {
        val r = rig(open = true)
        try {
            r.openTime()
            r.type("2215")
            assertEquals(LocalTime.of(22, 15), r.timer.time, "used as it was typed")
            r.press(java.awt.event.KeyEvent.VK_ESCAPE)
            assertEquals(LocalTime.of(8, 30), r.timer.time, "Esc: the time there was")
            assertNull(r.where("1.14.10"), "and the words are back")
        } finally {
            r.scene.close()
        }
    }

    @Test fun anImpossibleTimeIsNotUsed() {
        val r = rig(open = true)
        try {
            r.openTime()
            r.type("1275")
            assertEquals(LocalTime.of(8, 30), r.timer.time, "12:75 is no time of day")
            r.type("1")
            r.type("200")
            assertEquals(LocalTime.of(12, 0), r.timer.time, "and a good one typed after it is used")
        } finally {
            r.scene.close()
        }
    }

    @Test fun anImpossibleTimeIsWrittenInRedAndAGoodOneIsNot() {
        val r = rig(open = true)
        try {
            r.openTime()
            val box = r.where("1.14.10")!!
            fun reds(): Int {
                val bitmap = r.settle().toBitmap()
                var count = 0
                for (y in box.top.toInt() until box.bottom.toInt()) for (x in box.left.toInt() until box.right.toInt()) {
                    val c = bitmap.getColor(x, y)
                    val red = (c shr 16) and 0xFF; val green = (c shr 8) and 0xFF; val blue = c and 0xFF
                    if (red > 180 && red - green > 60 && red - blue > 60) count++
                }
                return count
            }
            r.typeBurst("1830")
            assertEquals(0, reds(), "18:30 is a time: no red")
            r.typeBurst("1275")
            assertTrue(reds() > 20, "12:75 is not a time: it is written in red (${reds()} red pixels)")
        } finally {
            r.scene.close()
        }
    }

    // ---- picking, and keeping it ----

    @Test fun aPickedDateMakesTheCardCountToItAsIfItHadAlwaysBeenPicked() {
        val preset = rig(open = true, timer = DayOffTimerStore(null).also { it.pick(nov(14), LocalTime.of(8, 30)) })
        val byHand = rig(open = true)
        try {
            byHand.openPicker()
            byHand.pressDay(nov(14))
            byHand.openPicker() // stop picking (the calendar stays armed until then), so both cards are just counting to Sat 14
            byHand.pointerAway(); preset.pointerAway()
            val area = byHand.where("1.14.1")!!
            assertFalse(byHand.settle().toBitmap().pixelsDiffer(preset.settle().toBitmap(), area), "pressed Sat 14 = picked Sat 14 beforehand: the countdown reads the same")
            val automatic = rig(open = true)
            try {
                val bitmap = automatic.settle().toBitmap()
                assertTrue(bitmap.pixelsDiffer(preset.settle().toBitmap(), automatic.where("1.14.1")!!), "the countdown in the card changed")
            } finally {
                automatic.scene.close()
            }
        } finally {
            byHand.scene.close()
            preset.scene.close()
        }
    }

    @Test fun whatWasPickedIsKeptForNextTime() {
        val file = Files.createTempDirectory("a2-dayoff-ui").resolve("t.json").toFile()
        val r = rig(open = true, timer = DayOffTimerStore(file))
        try {
            r.openPicker()
            r.pressDay(nov(14))
            r.openTime()
            r.type("0915")
            val again = DayOffTimerStore(file)
            assertEquals(nov(14), again.pickedDate)
            assertEquals(LocalTime.of(9, 15), again.time)
        } finally {
            r.scene.close()
        }
    }

    @Test fun aPickedMomentThatHasPassedGoesBackToAutomaticByItselfAndTheCardCountsAgain() {
        // The real case of 2026-12-02: a date picked days before had gone by, and the card only said "That time has passed" — no hours and minutes, no 👾 on the calendar — until Automatic was pressed.
        val passed = DayOffTimerStore(null).also { it.pick(nov(10), LocalTime.of(8, 30)) }
        val r = rig(open = true, timer = passed)
        val automatic = rig(open = true)
        try {
            val bitmap = r.settle().toBitmap()
            val auto = automatic.settle().toBitmap()
            assertNull(passed.pickedDate, "the stale pick is let go as the card opens")
            assertFalse(bitmap.pixelsDiffer(auto, r.where("1.14.1")!!), "the card counts to the next days off, exactly as on Automatic: hours and minutes, not 'That time has passed'")
            r.pointerAway()
            assertTrue(r.settle().toBitmap().underline(r.where("1.14.8")!!) > 180, "and Automatic is the lit one")
            r.shot("dayoff_card_passed_back_to_automatic")
        } finally {
            r.scene.close()
            automatic.scene.close()
        }
    }

    @Test fun aPickedDateLaterOnIsKeptAndOneThatPassesWhileTheCardIsOpenIsLetGoWithin5Seconds() {
        val timer = DayOffTimerStore(null).also { it.pick(nov(11), LocalTime.of(15, 0)) } // today at 15:00: ahead of the frozen 14:00
        val r = rig(open = true, timer = timer)
        try {
            r.settle()
            assertEquals(nov(11), timer.pickedDate, "ahead of now: kept")
            r.clock.now = ZonedDateTime.of(2026, 11, 11, 15, 0, 1, 0, london) // the moment goes by
            Thread.sleep(5_600) // the card looks again every 5 seconds
            r.settle()
            assertNull(timer.pickedDate, "it has gone by: back to Automatic")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theCardKeepsTimeByItselfWhileItIsOpen() {
        val r = rig(open = true)
        try {
            val area = r.where("1.14.1")!!
            val before = r.settle().toBitmap()
            r.clock.now = r.clock.now.plusMinutes(5)
            Thread.sleep(1_400) // it looks at the clock again every second
            val after = r.settle().toBitmap()
            assertTrue(before.pixelsDiffer(after, area), "five minutes on, the time left has changed")
        } finally {
            r.scene.close()
        }
    }
}
