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
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.Product
import com.example.a2desktop.logic.SeasonalUv
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.DevMode
import com.example.a2desktop.ui.Page
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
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
 * The gear at the right of the Calendar's Skin care card (PC1.5.9) and the window it opens (PC1.5.10): taking a product off the list, putting it back, adding one of
 * your own; the "!" beside each evening's product (PC1.5.11.n) and the window it opens (PC1.5.12); and that the card, the pencil's choices, the Calendar's markers and the
 * Skin care page all follow what was taken off. Found by Reference-mode numbers, so nothing depends on a pixel position.
 */
@OptIn(ExperimentalComposeUiApi::class)
class SkinCareItemsUiTest {
    private val today = LocalDate.of(2026, 11, 11) // a Wednesday; UV is low in November, so tonight is an exfoliating night: the Findley treatment, first of the two
    private val dummy = java.awt.Panel()

    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private class Rig(val scene: ImageComposeScene, val dev: DevMode, val skin: SkinCareStore) {
        var time = 0L
    }

    private fun rig(skin: SkinCareStore = SkinCareStore(null), page: Page = Page.CALENDAR): Rig {
        val store = DesktopStore(today)
        // The Calendar only shows its cards once the phone has sent something; a bare snapshot (no work times) is enough.
        store.applySnapshot(LinkSnapshot(generatedAtMillis = 1, todayEpochDay = today.toEpochDay(), deviceName = "Phone"))
        val dir = Files.createTempDirectory("a2-skin-items-ui").toFile()
        val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
        val dev = DevMode()
        val scene = ImageComposeScene(width = 1360, height = 1700, density = Density(1f)) {
            A2Theme { A2App(store, link, page, skinCare = skin, dev = dev) }
        }
        return Rig(scene, dev, skin).also { it.settle() }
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

    private fun Rig.clickGroup(id: String) = click(assertNotNull(where(id), "group $id").center)

    /** Presses [date]'s cell on the month grid (which rests on the month of [today], six rows 6 px apart). */
    private fun Rig.clickDay(date: LocalDate) {
        val grid = assertNotNull(where("1.2.1"), "the month grid")
        val rowHeight = (grid.height - 5 * 6f) / 6f
        val cellWidth = (grid.width - 6 * 6f) / 7f
        val row = java.time.temporal.ChronoUnit.WEEKS.between(com.example.a2desktop.ui.mondayOf(today.withDayOfMonth(1)), com.example.a2desktop.ui.mondayOf(date)).toInt()
        click(Offset(grid.left + (date.dayOfWeek.value - 1) * (cellWidth + 6f) + cellWidth / 2f, grid.top + row * (rowHeight + 6f) + rowHeight / 2f))
    }

    private fun Rig.pointerAway() {
        scene.sendPointerEvent(PointerEventType.Move, Offset(5f, 1650f))
        settle(2)
    }

    private fun composeKeyEvent(awt: java.awt.event.KeyEvent): KeyEvent {
        val internal = Class.forName("androidx.compose.ui.input.key.KeyEvent_desktopKt")
            .getMethod("toComposeEvent", java.awt.event.KeyEvent::class.java).invoke(null, awt)
        return KeyEvent::class.java.getMethod("box-impl", Any::class.java).invoke(null, internal) as KeyEvent
    }

    private fun Rig.type(text: String) {
        for (c in text) {
            scene.sendKeyEvent(composeKeyEvent(java.awt.event.KeyEvent(dummy, java.awt.event.KeyEvent.KEY_TYPED, time / 1_000_000, 0, java.awt.event.KeyEvent.VK_UNDEFINED, c)))
            time += 16_000_000
            scene.render(time).close()
        }
        settle(3)
    }

    private fun Rig.shot(name: String) {
        File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(settle().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun Image.toBitmap(): Bitmap = Bitmap.makeFromImage(this)

    /** How many pixels are close to the Findley treatment's pink chip (EF8FA8 at 90% over the dark card). */
    private fun Bitmap.pinkPixels(): Int = pinkAt().size

    private fun Bitmap.pinkAt(): List<Pair<Int, Int>> {
        val found = mutableListOf<Pair<Int, Int>>()
        for (y in 70 until height) for (x in 0 until width) { // below the top bar: its 🧴 icon has pink in it
            val c = getColor(x, y)
            val red = (c shr 16) and 0xFF
            val green = (c shr 8) and 0xFF
            val blue = c and 0xFF
            // The neon letter itself: the pink lightened a touch (2026-12-21; it was a filled square).
            if (red > 190 && green.toDouble() / red in 0.55..0.72 && blue.toDouble() / red in 0.64..0.84) found += x to y
        }
        return found
    }

    /** Pixels in [area] the colour of the Findley treatment's pink code, solid or faded (a night still to come is drawn at about half strength): the same hue, a different brightness. */
    private fun Bitmap.pinkIn(area: Rect): Int {
        var count = 0
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val c = getColor(x, y)
            val red = ((c shr 16) and 0xFF).toDouble()
            val green = ((c shr 8) and 0xFF).toDouble()
            val blue = (c and 0xFF).toDouble()
            if (red in 90.0..245.0 && green / red in 0.52..0.72 && blue / red in 0.60..0.88) count++
        }
        return count
    }

    private fun Bitmap.pinkWhere(area: Rect): String {
        val hits = mutableListOf<Triple<Int, Int, Int>>()
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
            val c = getColor(x, y)
            val red = ((c shr 16) and 0xFF).toDouble(); val green = ((c shr 8) and 0xFF).toDouble(); val blue = (c and 0xFF).toDouble()
            if (red in 90.0..245.0 && green / red in 0.52..0.72 && blue / red in 0.60..0.88) hits += Triple(x, y, c and 0xFFFFFF)
        }
        return hits.take(8).joinToString { "(${it.first},${it.second}) #${it.third.toString(16)}" }
    }

    private fun Bitmap.differs(other: Bitmap, area: Rect): Boolean {
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) if (getColor(x, y) != other.getColor(x, y)) return true
        return false
    }

    private fun plan(skin: SkinCareStore) = skin.plan(today, 40, WorkSchedule.EMPTY, SeasonalUv)

    // ---- the gear ----

    @Test fun theGearSitsAtTheRightOfTheSkinCareCardsTitleAndOpensTheItemsWindow() {
        val r = rig()
        try {
            val card = assertNotNull(r.where("1.5"), "the Skin care card (PC1.5)")
            val gear = assertNotNull(r.where("1.5.9"), "the gear (PC1.5.9)")
            assertTrue(gear.right <= card.right && gear.left > card.center.x, "at the right of the card: gear ${gear.left}..${gear.right}, card ${card.left}..${card.right}")
            assertTrue(gear.top - card.top < 40f, "in the title row: ${gear.top - card.top} dp below the card's top")
            assertNull(r.where("1.5.10"), "the window is not open yet")
            r.clickGroup("1.5.9")
            assertNotNull(r.where("1.5.10"), "the Skin care items window (PC1.5.10)")
            r.shot("skincare_items_window")
            r.clickGroup("1.17.99")
            assertNull(r.where("1.5.10"), "Close puts it away")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theGearIsDrawnAsAGearNotABlankBox() {
        val withGear = rig()
        try {
            val gear = withGear.where("1.5.9")!!
            withGear.pointerAway()
            val bitmap = withGear.settle().toBitmap()
            var bright = 0
            for (y in gear.top.toInt() until gear.bottom.toInt()) for (x in gear.left.toInt() until gear.right.toInt()) {
                val c = bitmap.getColor(x, y)
                if (((c shr 16) and 0xFF) > 170 && ((c shr 8) and 0xFF) > 170 && (c and 0xFF) > 170) bright++
            }
            assertTrue(bright in 15..250, "a light mark on the grey disc (not nothing, not a filled square): $bright bright pixels")
        } finally {
            withGear.scene.close()
        }
    }

    // ---- the items window ----

    @Test fun theWindowListsTheFiveProductsEachWithARemoveButtonAndAFormToAddOne() {
        val r = rig()
        try {
            r.clickGroup("1.5.9")
            (1..6).forEach { assertNotNull(r.where("1.5.10.$it"), "Remove for product $it (PC1.5.10.$it)") }
            (11..16).forEach { assertNull(r.where("1.5.10.$it"), "no Put back $it: nothing is taken off yet") }
            listOf("1.5.10.31", "1.5.10.32", "1.5.10.33", "1.17.99").forEach { assertNotNull(r.where(it), it) }
            assertNull(r.where("1.5.10.101"), "nothing added by you yet")
        } finally {
            r.scene.close()
        }
    }

    @Test fun removingTheFindleyTreatmentTakesItOffTheListAndTheWindowOffersToPutItBack() {
        val skin = SkinCareStore(null)
        val r = rig(skin)
        try {
            r.clickGroup("1.5.9")
            r.clickGroup("1.5.10.1") // Findley glycolic + Vitamin C
            assertEquals(setOf(Product.GLYCOLIC), skin.retired)
            assertNull(r.where("1.5.10.1"), "it has left the list of products")
            assertNotNull(r.where("1.5.10.11"), "and is under Taken off your list, with a Put back button")
            (2..5).forEach { assertNotNull(r.where("1.5.10.$it"), "the other products stay") }
            r.shot("skincare_items_window_findley_removed")
            r.clickGroup("1.5.10.11")
            assertTrue(skin.retired.isEmpty(), "Put back")
            assertNotNull(r.where("1.5.10.1"))
            assertNull(r.where("1.5.10.11"))
        } finally {
            r.scene.close()
        }
    }

    @Test fun removingAProductChangesNothingAlreadyRecorded() {
        val skin = SkinCareStore(null)
        skin.ensureStarted(today)
        skin.toggleEvening(today, EveningKind.GLYCOLIC)
        val before = skin.log
        val r = rig(skin)
        try {
            r.clickGroup("1.5.9")
            r.clickGroup("1.5.10.1")
            assertEquals(before, skin.log, "tonight was ticked as the Findley treatment: that stays what happened")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aProductYouAddIsListedAndCanBeRemoved() {
        val skin = SkinCareStore(null)
        val r = rig(skin)
        try {
            r.clickGroup("1.5.9")
            r.clickGroup("1.5.10.31")
            r.type("Sunscreen SPF 50")
            r.clickGroup("1.5.10.32")
            r.type("every morning")
            r.clickGroup("1.5.10.33")
            assertEquals(listOf("Sunscreen SPF 50"), skin.customProducts.map { it.name })
            assertEquals("every morning", skin.customProducts.single().note)
            val remove = assertNotNull(r.where("1.5.10.101"), "it is listed with its own Remove button")
            r.shot("skincare_items_window_added")
            r.click(remove.center)
            assertTrue(skin.customProducts.isEmpty(), "removed")
        } finally {
            r.scene.close()
        }
    }

    // ---- the plan follows ----

    @Test fun withTheFindleyTreatmentGoneTonightIsTheTonerEverywhere() {
        val skin = SkinCareStore(null)
        skin.ensureStarted(today)
        assertEquals(EveningKind.GLYCOLIC, plan(skin).first { it.date == today }.eveningKind, "to begin with, tonight is the Findley treatment")
        val full = rig(skin)
        try {
            full.pointerAway()
            assertTrue(full.settle().toBitmap().pinkPixels() > 20, "the Findley treatment's pink code is on the Skin care card and on the Calendar's days")
            // The rows after today's (Mon 16 onwards): today's own cell has a pink-red frame of its own, which is not a marker. Wed 18 and Wed 25 are Findley nights in the plan.
            val grid = assertNotNull(full.where("1.2"), "the month grid (PC1.2)").let { Rect(it.left, it.top + it.height * 0.58f, it.right, it.bottom) }
            assertTrue(full.settle().toBitmap().pinkIn(grid) > 15, "the month grid marks the Findley nights with its pink code (faded, as nights to come are)")
            full.clickGroup("1.5.9")
            full.clickGroup("1.5.10.1")
            full.clickGroup("1.17.99")
            full.pointerAway()
            // The Vitality card's companion emoji has some pink in it (its own colours, not a skin-care code), so that card is left out of the look — and so is the pink 🧴 beside the Skin care card's own title.
            val vitality = full.where("1.15")
            val bottle = full.where("1.5")!!.let { Rect(it.left, it.top, it.left + 40f, it.top + 40f) }
            val left = full.settle().toBitmap().pinkAt()
                .map { (x, y) -> androidx.compose.ui.geometry.Offset(x.toFloat(), y.toFloat()) }
                .filter { (vitality == null || !vitality.contains(it)) && !bottle.contains(it) }
            assertEquals(0, full.settle().toBitmap().pinkIn(grid), "and the month grid has moved on too: not one faded pink marker is left on any later day: ${full.settle().toBitmap().pinkWhere(grid)}")
            assertEquals(0, left.size, "after taking it off, no pink code is left anywhere: the card and the month grid have both moved on; left at ${left.take(12)}")
            assertTrue(plan(skin).none { it.eveningKind == EveningKind.GLYCOLIC })
            assertEquals(EveningKind.TONER, plan(skin).first { it.date == today }.eveningKind)
            full.clickGroup("1.5.5") // tick tonight
            assertEquals(setOf(today), skin.log.tonerNights, "ticked as the toner")
            assertEquals(setOf(today), skin.log.glycolicNights, "which is an exfoliating night, whichever product")
        } finally {
            full.scene.close()
        }
    }

    @Test fun thePencilOffersNoEveningThatNeedsAProductTakenOffTheList() {
        val skin = SkinCareStore(null)
        skin.retire(Product.GLYCOLIC)
        val r = rig(skin)
        try {
            r.clickGroup("1.5.7.2")
            // The choices are numbered by the evening's place in the list of all seven: 1 = Findley, 2 = toner, 3 = niacinamide, 4 = Vitamin C, 5 = both, 6 = rest, 7 = alpha arbutin.
            assertNull(r.where("1.5.8.1"), "no Findley evening to choose")
            (2..7).forEach { assertNotNull(r.where("1.5.8.$it"), "choice $it is still there") }
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSkinCarePageStopsListingAProductTakenOffAndSaysSo() {
        val kept = rig(page = Page.SKIN_CARE)
        val skin = SkinCareStore(null).also { it.retire(Product.GLYCOLIC) }
        val removed = rig(skin, page = Page.SKIN_CARE)
        try {
            assertNull(kept.where("4.2.1"), "nothing taken off: no note")
            val note = assertNotNull(removed.where("4.2.1"), "the page says what was taken off (PC4.2.1)")
            val products = assertNotNull(removed.where("4.2"))
            assertTrue(note.top >= products.top && note.bottom <= products.bottom, "inside the Your products card")
            kept.pointerAway(); removed.pointerAway()
            assertTrue(kept.settle().toBitmap().differs(removed.settle().toBitmap(), kept.where("4.2")!!), "the card itself is shorter by the Findley entry")
        } finally {
            kept.scene.close()
            removed.scene.close()
        }
    }

    @Test fun theSkinCarePagesEveningsListFollowsTheRemovedProductToo() {
        val kept = rig(page = Page.SKIN_CARE)
        val removed = rig(SkinCareStore(null).also { it.retire(Product.GLYCOLIC) }, page = Page.SKIN_CARE)
        try {
            kept.pointerAway(); removed.pointerAway()
            assertTrue(kept.settle().toBitmap().pinkPixels() > 10, "the page lists the Findley treatment: its pink code is on the page")
            val listed = assertNotNull(kept.where("4.6"), "the evenings list (PC4.6)")
            assertTrue(kept.settle().toBitmap().pinkIn(listed) > 15, "the evenings list marks the Findley nights with its pink code")
            assertEquals(0, removed.settle().toBitmap().pinkIn(removed.where("4.6")!!), "taken off: not one pink marker is left in the evenings list")
            assertEquals(0, removed.settle().toBitmap().pinkPixels(), "taken off: no pink code in the evenings list or the product list")
        } finally {
            kept.scene.close()
            removed.scene.close()
        }
    }

    /** A skin-care record whose routine began [days] days ago (so it has nights before tonight), with confirming from then. */
    private fun skinBeganDaysAgo(days: Long): SkinCareStore {
        val file = File(Files.createTempDirectory("a2-skin-window").toFile(), "skincare.json")
        file.writeText("""{"startedOn":${today.minusDays(days).toEpochDay()},"confirmFrom":${today.minusDays(days).toEpochDay()}}""")
        return SkinCareStore(file)
    }

    // ---- the wheel: the last evening used, the day picked and the next one (2026-12-13) ----

    /** The last evening before today with something on, ticked as done — so the wheel has one above tonight. */
    private fun tickTheLastEvening(skin: SkinCareStore) {
        val last = skin.plan(today, 2, WorkSchedule.EMPTY, SeasonalUv).last { it.date.isBefore(today) && it.eveningKind != EveningKind.REST }
        skin.toggleEvening(last.date, last.eveningKind)
    }

    @Test fun theCardShowsTheLastEveningUsedTonightAndTheNextAndNoMore() {
        val skin = skinBeganDaysAgo(10)
        tickTheLastEvening(skin)
        val r = rig(skin)
        try {
            val before = assertNotNull(r.where("1.5.18"), "the last evening used (PC1.5.18)")
            val pencil = assertNotNull(r.where("1.5.7.2"), "tonight's pencil (PC1.5.7.2)")
            val after = assertNotNull(r.where("1.5.19"), "the next evening (PC1.5.19)")
            assertTrue(before.bottom <= pencil.top && pencil.bottom <= after.top, "one above, one below: $before $pencil $after")
            listOf("1.5.7.1", "1.5.7.3", "1.5.6", "1.5.6.2").forEach { assertNull(r.where(it), "no other row has its own buttons: $it") }
            r.shot("skincare_card_wheel")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theEveningsEitherSideAreAsBrightAsTonight() {
        val skin = skinBeganDaysAgo(10)
        tickTheLastEvening(skin)
        val r = rig(skin)
        try {
            val card = assertNotNull(r.where("1.5"))
            val before = assertNotNull(r.where("1.5.18"))
            val after = assertNotNull(r.where("1.5.19"))
            val pencil = assertNotNull(r.where("1.5.7.2"))
            r.pointerAway()
            val bmp = r.settle().toBitmap()
            /** The brightest white-ish pixel (the text: a coloured chip is ignored by taking the lowest channel) in [area]. */
            fun brightest(area: Rect): Int {
                var best = 0
                for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) {
                    val c = bmp.getColor(x, y)
                    best = maxOf(best, minOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF))
                }
                return best
            }
            val tonight = brightest(Rect(card.left, pencil.top, pencil.left - 4f, pencil.bottom))
            listOf(before, after).forEach { side ->
                val dim = brightest(side)
                assertTrue(dim > tonight - 40, "not faded (2026-12-23): as bright as tonight's ($dim against $tonight)")
            }
        } finally {
            r.scene.close()
        }
    }

    @Test fun aRoutineThatBeganTodayHasNothingAboveTonightYet() {
        val r = rig(SkinCareStore(null))
        try {
            assertNotNull(r.where("1.5.7.2"), "tonight")
            assertNotNull(r.where("1.5.19"), "and the next evening under it")
            assertNull(r.where("1.5.18"), "nothing before tonight to show")
            assertNull(r.where("1.5.6"), "and no tick for a last night that is not in the routine")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theLeftColumnIsToDoThenRecordSkinCareAndSupplements() {
        val r = rig()
        try {
            val header = assertNotNull(r.where("1.1"), "the page header (PC1.1)")
            assertNull(r.where("1.19"), "the date block that was above the column is gone (2026-12-16)")
            val supplements = assertNotNull(r.where("1.8"), "the Supplements card (PC1.8)")
            val skin = assertNotNull(r.where("1.5"), "the Skin care card (PC1.5)")
            val todo = assertNotNull(r.where("1.16"), "the To do card (PC1.16)")
            val record = assertNotNull(r.where("1.4"), "the Record card (PC1.4)")
            assertTrue(todo.top - header.bottom in 0f..24f, "To do comes first, straight under the page header: ${header.bottom}, ${todo.top}")
            assertTrue(todo.bottom <= record.top && record.bottom <= skin.top && skin.bottom <= supplements.top, "then Record, Skin care and Supplements: $todo $record $skin $supplements")
            assertEquals(supplements.left, skin.left, 1f, "the same column")
        } finally {
            r.scene.close()
        }
    }

    // ---- the "!" beside each evening ----

    @Test fun everyEveningWithAProductHasABangAfterItsNameAndARestNightHasNone() {
        val skin = SkinCareStore(null)
        skin.ensureStarted(today)
        val r = rig(skin)
        try {
            val week = plan(skin).filter { !it.date.isBefore(today) }.take(3) // tonight and the two evenings after it
            assertEquals(3, week.size)
            week.forEachIndexed { index, day ->
                if (index > 0) r.clickDay(day.date)
                val bang = r.where("1.5.11.2")
                if (day.eveningKind == EveningKind.REST) {
                    assertNull(bang, "${day.date} is a rest night: nothing to ask about")
                } else {
                    val b = assertNotNull(bang, "${day.date} (${day.eveningKind}): a ! (PC1.5.11.2)")
                    val pencil = assertNotNull(r.where("1.5.7.2"), "its pencil")
                    assertTrue(b.right <= pencil.left + 1f, "the ! is before the pencil, at the end of the name: ! ends ${b.right}, pencil starts ${pencil.left}")
                    assertEquals(pencil.center.y, b.center.y, 4f, "on the same line")
                }
            }
            r.shot("skincare_card_with_bangs")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theBangOpensAWindowAboutThatEveningsProductsAndDifferentEveningsSayDifferentThings() {
        val skin = SkinCareStore(null)
        skin.ensureStarted(today)
        val r = rig(skin)
        try {
            val week = plan(skin).filter { !it.date.isBefore(today) }.take(5)
            val serum = week.indexOfFirst { it.eveningKind.serum }
            assertTrue(serum > 0, "a serum night follows the exfoliating one tonight")
            r.clickGroup("1.5.11.2")
            val findley = assertNotNull(r.where("1.5.12"), "the window about tonight's product (PC1.5.12)")
            r.pointerAway()
            val first = r.settle().toBitmap()
            r.shot("skincare_info_window")
            r.clickGroup("1.5.12.1")
            assertNull(r.where("1.5.12"), "Close puts it away")
            r.clickDay(week[serum].date)
            r.clickGroup("1.5.11.2")
            r.pointerAway()
            val second = r.settle().toBitmap()
            assertTrue(first.differs(second, findley), "the serum evening's window says other things than the Findley treatment's")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theBangIsJustAMarkLikeTheSupplementsOnesAndWhatItOpensLeavesOutATakenOffProduct() {
        val skin = SkinCareStore(null)
        skin.ensureStarted(today)
        val kept = rig(skin)
        val without = rig(SkinCareStore(null).also { it.ensureStarted(today); it.retire(Product.MOISTURISER) })
        try {
            kept.clickGroup("1.5.11.2"); without.clickGroup("1.5.11.2")
            val area = kept.where("1.5.12")!!
            kept.pointerAway(); without.pointerAway()
            assertTrue(kept.settle().toBitmap().differs(without.settle().toBitmap(), area), "with the moisturiser off the list, the window no longer describes it")
        } finally {
            kept.scene.close()
            without.scene.close()
        }
    }
}
