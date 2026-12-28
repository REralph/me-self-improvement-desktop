package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.a2.care.DoseState
import com.example.a2.care.Slot
import com.example.a2.ui.calendar.CellWork
import com.example.a2.ui.calendar.DayCellBody
import com.example.a2.vitality.CellPoints
import com.example.a2.ui.calendar.DayEmoji
import com.example.a2.ui.calendar.DoseView
import com.example.a2.ui.calendar.JournalHabitView
import com.example.a2.ui.calendar.RecordSection
import com.example.a2.ui.calendar.SECTION_PAD_DP
import com.example.a2.ui.calendar.SECTION_SIDE_DP
import com.example.a2.ui.calendar.SkinSideView
import com.example.a2.ui.calendar.SkinNextView
import com.example.a2.ui.calendar.UvView
import com.example.a2.ui.calendar.LocalSectionRef
import com.example.a2.ui.calendar.SkinChoiceView
import com.example.a2.ui.calendar.SkinHalf
import com.example.a2.ui.calendar.SkinHalfView
import com.example.a2.ui.calendar.SkinMissedView
import com.example.a2.ui.calendar.SupplementsSection
import com.example.a2.ui.calendar.TaskRowView
import com.example.a2.ui.calendar.TasksHalf
import com.example.a2.ui.theme.NeonDivider
import com.example.a2.ui.theme.SELECT_FILL_ALPHA
import com.example.a2.ui.theme.habitNeon
import com.example.a2.ui.theme.selectedDay
import com.example.a2.ui.theme.todayRestSize
import com.example.a2desktop.theme.A2Theme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/**
 * The phone's Calendar page under the month, drawn at the phone's size (411 dp across, like a Galaxy S21): the day cells with their neon lines and emoji, and the stack of sections — Supplements, Skin care, To do and
 * Record (2026-12-13), each under its own title, a line of white neon between one and the next. The files are the phone's own (DayCellBody.kt, SectionsContent.kt, HabitNeon.kt), compiled here; the pictures are in build/test-shots.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhoneCalendarSectionsTest {
    private val green = Color(0xFF4CAF50)
    private val red = Color(0xFFF44336)
    private val purple = Color(0xFF9C27B0)
    private val amber = Color(0xFFFDD835)

    private class Rig(val scene: ImageComposeScene) {
        val bounds = mutableMapOf<String, Rect>()
        private var time = 0L
        fun frames(n: Int = 3): Bitmap {
            repeat(n) { time += 50_000_000; scene.render(time) }
            return Bitmap.makeFromImage(scene.render(time + 50_000_000))
        }
        fun at(id: String): Rect = assertNotNull(bounds[id], "number $id is on screen (have ${bounds.keys.sorted()})")
        /** A press and release at [at] (pixels). */
        fun tap(at: Offset) {
            time += 100_000_000
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.render(time).close()
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            time += 16_000_000
            scene.render(time).close()
        }
        fun shot(name: String): Bitmap {
            val bitmap = frames(2)
            File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return bitmap
        }
    }

    private fun rig(widthDp: Int, heightDp: Int, scale: Float = 2f, content: @Composable () -> Unit): Rig {
        lateinit var rig: Rig
        val scene = ImageComposeScene(width = (widthDp * scale).toInt(), height = (heightDp * scale).toInt(), density = Density(scale)) {
            A2Theme {
                CompositionLocalProvider(
                    LocalSectionRef provides { id -> Modifier.onGloballyPositioned { rig.bounds[id] = it.boundsInRoot() } },
                    androidx.compose.material3.LocalContentColor provides Color(0xFFF2F2F4),
                ) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
                }
            }
        }
        rig = Rig(scene)
        return rig
    }

    private fun Bitmap.rgb(x: Int, y: Int): Triple<Int, Int, Int> {
        val c = getColor(x.coerceIn(0, width - 1), y.coerceIn(0, height - 1))
        return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    // ---- the day cells ----

    /** One cell as the month grid draws it (the frame and today's neon are the phone's own Android drawing and are not here): the neon lines at the edges and the words inside. */
    @Composable
    private fun Cell(day: Int, colors: List<Color>, work: CellWork? = null, emojis: List<DayEmoji> = emptyList(), isToday: Boolean = false, modifier: Modifier = Modifier) {
        Box(modifier.padding(1.5.dp).height(46.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF14151A)).habitNeon(colors, corner = 8.dp)) {
            DayCellBody(day = day, isToday = isToday, work = work, emojis = emojis)
        }
    }

    private fun cellsRow(): Rig = rig(411, 60) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 6.dp)) {
            val w = Modifier.weight(1f)
            Cell(12, emptyList(), modifier = w.onGloballyPositioned { })
            Cell(13, listOf(green), modifier = w)
            Cell(14, listOf(red, green, purple), CellWork(start = "08:00", end = "16:30"), modifier = w)
            Cell(15, listOf(amber), emojis = listOf(DayEmoji("🧴", false), DayEmoji("💧", true)), modifier = w)
            Cell(16, listOf(red, purple), emojis = listOf(DayEmoji("🧴", false), DayEmoji("💧", false), DayEmoji("✂️", false)), modifier = w)
            Cell(17, listOf(green, amber), CellWork(off = true), modifier = w)
            Cell(18, listOf(red, green, purple), CellWork(start = "09:00", end = "17:30"), emojis = listOf(DayEmoji("🧴", false), DayEmoji("💧", true)), modifier = w)
        }
    }

    @Test fun aDayWithOneHabitHasTwoLinesOfItsColourDownItsEdgesAndNothingElseDoes() {
        val r = cellsRow()
        try {
            val pic = r.shot("phone_day_cells")
            // Cell 13 (the second): 411 dp over 7 columns of 8 dp padding each side... measure by scanning: the green must be near the left and right edges of that cell, not in the middle.
            val cell = 2f * (8f + 1.5f + 395f / 7f * 1) // left edge of the second cell, px (scale 2)
            val width = 2f * (395f / 7f - 3f)
            val y = (6f + 1.5f + 23f).times(2f).toInt()
            fun greenness(x: Float): Int = pic.rgb(x.toInt(), y).let { (rr, g, b) -> g - maxOf(rr, b) }
            val leftLine = (0..14).maxOf { greenness(cell + it) }
            val rightLine = (0..14).maxOf { greenness(cell + width - 1 - it) }
            val middle = greenness(cell + width / 2f)
            assertTrue(leftLine > 20, "a green line near the left edge ($leftLine)")
            assertTrue(rightLine > 20, "a green line near the right edge ($rightLine)")
            assertTrue(middle < 6, "none in the middle ($middle)")
            // The first cell has no habit: nothing coloured anywhere along its edges.
            val plain = (0..14).maxOf { pic.rgb((2f * (8f + 1.5f) + it).toInt(), y).let { (rr, g, b) -> maxOf(rr, g, b) - minOf(rr, g, b) } }
            assertTrue(plain < 12, "no coloured line on a day with no habit ($plain)")
        } finally {
            r.scene.close()
        }
    }

    // ---- the day's total in its cell (2026-11-30; one number since 2026-12-07) ----

    private val cellScale = 4f

    /** One day's cell as the month grid draws its inside, drawn big (scale 4) in a box 53 dp wide — a cell on a 411 dp phone is about that — with the cell and the points label found by their bounds. */
    private fun pointsCell(points: CellPoints?, work: CellWork? = null, emojis: List<DayEmoji> = emptyList()): Rig {
        lateinit var r: Rig
        r = rig(75, 70, scale = cellScale) {
            Box(Modifier.padding(10.dp).width(53.dp).height(46.dp).onGloballyPositioned { r.bounds["cell"] = it.boundsInRoot() }.clip(RoundedCornerShape(8.dp)).background(Color(0xFF14151A))) {
                DayCellBody(day = 21, isToday = false, work = work, emojis = emojis, points = points, pointsModifier = Modifier.onGloballyPositioned { r.bounds["points"] = it.boundsInRoot() })
            }
        }
        r.frames(3)
        return r
    }

    private fun dp(value: Float) = value * cellScale

    private fun Bitmap.count(x0: Float, y0: Float, x1: Float, y1: Float, test: (r: Int, g: Int, b: Int) -> Boolean): Int {
        var n = 0
        for (x in x0.toInt().coerceAtLeast(0) until x1.toInt().coerceAtMost(width)) for (y in y0.toInt().coerceAtLeast(0) until y1.toInt().coerceAtMost(height)) {
            val c = getColor(x, y)
            if (test((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)) n++
        }
        return n
    }

    private fun Bitmap.differing(x0: Float, y0: Float, x1: Float, y1: Float, other: Bitmap): Int {
        var n = 0
        for (x in x0.toInt().coerceAtLeast(0) until x1.toInt().coerceAtMost(width)) for (y in y0.toInt().coerceAtLeast(0) until y1.toInt().coerceAtMost(height)) if (getColor(x, y) != other.getColor(x, y)) n++
        return n
    }

    private fun isGreen(r: Int, g: Int, b: Int) = g > 170 && r < 150 && b < 200
    private fun isAmber(r: Int, g: Int, b: Int) = r > 200 && g > 160 && b < 130
    private fun isRed(r: Int, g: Int, b: Int) = r > 200 && g < 130 && b < 140

    /** An emoji's ink (not the label's green or red, not the text's grey): the blue of the drop and the white of the bottle. */
    private fun isEmojiInk(r: Int, g: Int, b: Int) = (b > g + 12 && b > r + 12 && b > 90) || minOf(r, g, b) > 150

    /** The first and last rows (px) with emoji ink in the right-hand strip of the cell (where the emoji go), or null when there is none. */
    private fun Bitmap.emojiRows(cell: Rect): Pair<Int, Int>? {
        val rows = (cell.top.toInt() until cell.bottom.toInt()).filter { y -> count(cell.right - dp(22f), y.toFloat(), cell.right - dp(4f), y + 1f, ::isEmojiInk) > 0 }
        return if (rows.isEmpty()) null else rows.first() to rows.last()
    }

    private val shift = CellWork(start = "08:00", end = "16:30")
    private val twoEmoji = listOf(DayEmoji("🧴", true), DayEmoji("💧", true))

    @Test fun theDaysTotalIsAtTheTopRightOfItsCellOnOneLine() {
        val r = pointsCell(CellPoints(85, 15), shift, twoEmoji)
        try {
            val pic = r.shot("phone_cell_points")
            val cell = r.at("cell")
            val label = r.at("points")
            assertTrue(kotlin.math.abs((cell.right - label.right) - dp(6.5f)) <= dp(1.5f), "the same 6.5 dp in from the right edge as the emoji: ${(cell.right - label.right) / cellScale} dp")
            assertTrue(kotlin.math.abs((label.top - cell.top) - dp(3f)) <= dp(1.5f), "3 dp down from the top: ${(label.top - cell.top) / cellScale} dp")
            assertTrue(label.height in dp(8f)..dp(12f), "one line: ${label.height / cellScale} dp")
            assertTrue(pic.count(label.left, label.top, label.right, label.bottom, ::isGreen) > 20, "85 is written in green")
            assertEquals(0, pic.count(label.left, label.top, label.right, label.bottom, ::isRed), "with nothing red: what was missed is not written")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theTotalIsGreenFromSeventyAmberFromFortyAndRedBelow() {
        listOf(100 to ::isGreen, 70 to ::isGreen, 55 to ::isAmber, 40 to ::isAmber, 39 to ::isRed, 0 to ::isRed).forEach { (total, colour) ->
            val r = pointsCell(CellPoints(total, 100 - total), shift) // (no emoji: some of them have a little red in them)
            try {
                val pic = r.frames(2)
                val label = r.at("points")
                assertTrue(pic.count(label.left, label.top, label.right, label.bottom, colour) > 8, "$total is written in its colour")
                assertTrue(label.height <= dp(12f), "one line for $total: ${label.height / cellScale} dp")
            } finally {
                r.scene.close()
            }
        }
    }

    @Test fun theEmojiMoveDownUnderThePointsAndStillFitInTheCell() {
        val without = pointsCell(null, shift, twoEmoji)
        val both = pointsCell(CellPoints(85, 15), shift, twoEmoji)
        val plusOnly = pointsCell(CellPoints(100, 0), shift, twoEmoji)
        try {
            val a = without.frames(2).let { without.at("cell") to it }
            val b = both.frames(2).let { both.at("cell") to it }
            val c = plusOnly.frames(2).let { plusOnly.at("cell") to it }
            val none = assertNotNull(a.second.emojiRows(a.first), "the emoji are drawn")
            val withBoth = assertNotNull(b.second.emojiRows(b.first), "and still are with the points")
            val withPlus = assertNotNull(c.second.emojiRows(c.first), "and with only the plus")
            assertTrue((none.first - a.first.top) in dp(2f)..dp(8f), "with no points they start where they always did, near the top: ${(none.first - a.first.top) / cellScale} dp")
            val labelBoth = both.at("points")
            val labelPlus = plusOnly.at("points")
            assertTrue(withBoth.first >= labelBoth.bottom - dp(1f), "under the two lines: they start at ${withBoth.first} px, the points end at ${labelBoth.bottom}")
            assertTrue(withPlus.first >= labelPlus.bottom - dp(1f), "under the one line: they start at ${withPlus.first} px, the points end at ${labelPlus.bottom}")
            assertTrue(withBoth.first - none.first in (labelBoth.height - dp(2f)).toInt()..(labelBoth.height + dp(2f)).toInt(), "moved down by the label's height: ${(withBoth.first - none.first) / cellScale} dp against ${labelBoth.height / cellScale}")
            assertTrue(withBoth.second <= b.first.bottom - dp(1f), "the last emoji is all inside the cell, not cut off at its edge: ends at ${withBoth.second}, the cell at ${b.first.bottom}")
        } finally {
            without.scene.close()
            both.scene.close()
            plusOnly.scene.close()
        }
    }

    @Test fun thePointsNeverTouchTheDayNumberOrTheShiftTimesOnTheLeft() {
        val without = pointsCell(null, shift, twoEmoji)
        try {
            val base = without.frames(2)
            val cell = without.at("cell")
            // The worst cases for width: a full day ("100", with no "pts") and two figures with "pts".
            listOf(CellPoints(100, 0), CellPoints(0, 100), CellPoints(85, 15), CellPoints(9, 91)).forEach { points ->
                val with = pointsCell(points, shift, twoEmoji)
                try {
                    val pic = with.frames(2)
                    val label = with.at("points")
                    assertEquals(0, base.differing(cell.left, cell.top, cell.left + dp(26f), cell.bottom, pic), "the number and the start of the times are exactly as before for $points")
                    assertEquals(0, base.differing(cell.left, label.bottom + dp(0.5f), cell.left + dp(33f), cell.bottom, pic), "so are the times under the points for $points")
                    assertTrue(label.left >= cell.left + dp(26f), "the label starts clear of the number: ${(label.left - cell.left) / cellScale} dp for $points")
                } finally {
                    with.scene.close()
                }
            }
        } finally {
            without.scene.close()
        }
    }

    @Test fun aDayWithNoPointsHasNoLabelAndNothingIsGreenOrRedInIt() {
        val r = pointsCell(null, shift)
        try {
            val pic = r.frames(2)
            assertTrue(r.bounds["points"] == null, "no label is drawn")
            assertEquals(0, pic.count(0f, 0f, pic.width.toFloat(), pic.height.toFloat(), ::isGreen) + pic.count(0f, 0f, pic.width.toFloat(), pic.height.toFloat(), ::isRed))
        } finally {
            r.scene.close()
        }
    }

    // ---- today ----

    /** Today's cell as the month grid draws it (the same chain of drawing as CalendarDayCell): a little bigger, lit the way a pressed day is, no line round it and its habit lines where every day has them. */
    @Composable
    private fun TodayCell(colors: List<Color>) {
        Box(
            Modifier.padding(10.dp).padding(1.5.dp).width(53.dp).height(46.dp)
                .todayRestSize(true)
                .selectedDay(true, corner = 8.dp, gap = 3.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = SELECT_FILL_ALPHA))
                .habitNeon(colors, corner = 8.dp),
        ) {
            DayCellBody(day = 27, isToday = true, work = CellWork(start = "08:00", end = "16:30"), emojis = listOf(DayEmoji("🧴", false)))
        }
    }

    @Test fun todayIsLitFromInsideWithNoWhiteLineRoundItAndItsHabitLinesStillShow() {
        // 2026-12-09: "remove the white box around the current date ... a permanent white glow, like when you click on different dates".
        val before = System.getProperty("a2desktop.select")
        System.setProperty("a2desktop.select", "on") // the tests' build switches the light off; this one is about it
        val scale = 4f
        val r = rig(75, 70, scale = scale) { TodayCell(listOf(amber, red)) }
        try {
            val pic = r.shot("phone_today_glow")
            val left = ((10f + 1.5f) * scale).toInt() // the cell's left edge, px
            val y = ((10f + 1.5f + 30f) * scale).toInt() // low in the cell, below the shift times
            fun white(c: Triple<Int, Int, Int>) = minOf(c.first, c.second, c.third) >= 130 && maxOf(c.first, c.second, c.third) - minOf(c.first, c.second, c.third) < 40
            assertTrue((-8..16).none { dx -> white(pic.rgb(left + dx, y)) }, "no white line along its edge")
            // The light comes up inside the box from its bottom edge.
            val low = pic.rgb(((10f + 1.5f + 26f) * scale).toInt(), ((10f + 1.5f + 43f) * scale).toInt())
            assertTrue(minOf(low.first, low.second, low.third) > 45, "a white light rises from the bottom of the box: $low")
            // Nothing is lit outside it.
            val outside = pic.rgb(left - (4f * scale).toInt(), y)
            assertTrue(maxOf(outside.first, outside.second, outside.third) < 12, "and nothing glows outside the box: $outside")
            // The habit's line is where it is on every day (amber on top, red lower down: the first colour's share).
            val line = (2..14).map { dx -> pic.rgb(left + (dx * scale / 1.5f).toInt(), (10f + 1.5f + 14f).times(scale).toInt()) }.maxByOrNull { it.first - it.third }!!
            assertTrue(line.first - line.third > 50, "the habit's line is still there, in its colour: $line")
        } finally {
            r.scene.close()
            if (before == null) System.clearProperty("a2desktop.select") else System.setProperty("a2desktop.select", before)
        }
    }

    // ---- the stack of sections ----

    private val taskRows = listOf(
        TaskRowView("task-1", "🛏️", "Change Bed Cover", null, "in 2 days", false, 0.6f),
        TaskRowView("task-2", "💧", "10% Water Change", null, "4 days overdue", true, 1f),
        TaskRowView("event-3", "✂️", "Haircut", "10:00–11:00", "Tomorrow", false, 1f),
    )

    private fun skinView(rest: Boolean = false, done: Boolean = false, tickable: Boolean = true) = SkinHalfView(
        dayLabel = "Wed 9 Dec", isToday = true, letter = if (rest) "R" else "NC", label = if (rest) "Rest" else "Vit C + Niacinamide", color = Color(0xFFA3C77B),
        rest = rest, skipped = false, done = done, tickable = tickable && !rest,
        choices = listOf(SkinChoiceView("CALM", "N", "Niacinamide", Color(0xFF63C7C1), false), SkinChoiceView("BOTH", "NC", "Vit C + Niacinamide", Color(0xFFA3C77B), true)),
        picked = false,
    )

    private val habitViews = listOf(
        JournalHabitView(2, "☁️", Color(0xFF81D4FA), on = false, points = null),
        JournalHabitView(3, "🛑", red, on = true, points = -23),
        JournalHabitView(4, "🍬", green, on = true, points = -30),
        JournalHabitView(5, "🍟", purple, on = false, points = -15),
        JournalHabitView(6, "🏋️", amber, on = false, points = 15),
        JournalHabitView(7, "🥃", Color(0xFFFB8C00), on = false, points = -15),
    )
    private val doseViews = listOf(
        DoseView("VITAMIN_D3", "Vitamin D3", Slot.MORNING, DoseState.TAKEN, 5),
        DoseView("VITAMIN_K2", "Vitamin K2", Slot.MORNING, DoseState.TAKEN, 3),
        DoseView("CREATINE", "Creatine", Slot.MORNING, DoseState.PLANNED, 3),
        DoseView("BEEF", "Beef organs", Slot.MIDDAY, DoseState.PLANNED, 3),
        DoseView("ZINC", "Zinc", Slot.MIDDAY, DoseState.PLANNED, 4),
        DoseView("MAGNESIUM", "Magnesium + B6", Slot.EVENING, DoseState.PLANNED, 3),
        DoseView("THEANINE", "L-Theanine + Lemon Balm", Slot.EVENING, DoseState.PLANNED, 2),
        DoseView("AMINO", "Amino acids", Slot.TRAINING, DoseState.NOT_TAKEN, 2),
    )

    @Composable
    private fun Stack(recordOpen: Boolean, supplementsOpen: Boolean, skin: SkinHalfView = skinView()) {
        Column(Modifier.fillMaxWidth()) {
            NeonDivider()
            // The Calendar page's order since 2026-12-13: To do, Record, Skin care, Supplements, a line of neon between them (each with the padding the page gives it).
            Box(Modifier.fillMaxWidth().padding(horizontal = SECTION_SIDE_DP.dp, vertical = SECTION_PAD_DP.dp)) {
                TasksHalf(taskRows, doneNote = null, expanded = true, onToggleExpanded = {}, onAdd = {}, onRowClick = {}, onTick = {}, onEdit = {})
            }
            NeonDivider()
            RecordSection(recordOpen, {}, habitViews, {}, onNotes = {})
            NeonDivider()
            Box(Modifier.fillMaxWidth().padding(horizontal = SECTION_SIDE_DP.dp, vertical = SECTION_PAD_DP.dp)) { SkinHalf(skin, {}, {}, {}, {}) }
            NeonDivider()
            SupplementsSection(supplementsOpen, {}, doseViews, tickable = true, onDose = {}, onSettings = {})
            NeonDivider()
        }
    }

    @Test fun theSectionsAreOneStackInThePagesOrderWithOneButtonOnTheToDo() {
        val r = rig(411, 620) { Stack(recordOpen = false, supplementsOpen = false) }
        try {
            r.shot("phone_sections_closed")
            val supplements = r.at("0.24.8")
            val skin = r.at("0.23.1")
            val todo = r.at("0.3.1")
            val record = r.at("0.35.1")
            assertTrue(todo.bottom < record.top && record.bottom < skin.top && skin.bottom < supplements.top, "in this order (To do, Record, Skin care, Supplements): $todo $record $skin $supplements")
            assertTrue(supplements.height / 2f in 22f..36f, "the Supplements' closed row is thin: ${supplements.height / 2f} dp")
            assertTrue(record.height / 2f in 24f..40f, "and the Record's title: ${record.height / 2f} dp")
            // One button at the top right of the To do box; no pencil, no + beside the title and no row of the repeating things.
            val button = r.at("0.14.10")
            assertTrue(button.right / 2f > 411f - 14f - 4f, "at the right: ${button.right / 2f} dp")
            assertTrue(kotlin.math.abs(button.center.y - todo.center.y) < 8f, "on the To do title's row: $button $todo")
            listOf("0.3.2", "0.14.6", "0.14.7", "0.14.8", "0.14.9").forEach { assertTrue(r.bounds[it] == null, "$it is gone") }
            val texts = r.scene.texts()
            assertTrue("4 days" in texts && "4 days overdue" !in texts, "an overdue thing says how many days, in red, on its own line: $texts")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theToDosButtonAddsAThingOrChangesWhenTheRepeatingOnesShowUp() {
        val r = rig(411, 300) { TasksHalf(taskRows, doneNote = null, expanded = true, onToggleExpanded = {}, onAdd = {}, onRowClick = {}, onTick = {}, onEdit = {}, menuOpen = true) }
        try {
            r.frames(4)
            assertNotNull(r.bounds["0.14.11"], "add a task or event")
            assertNotNull(r.bounds["0.14.12"], "when recurring things show up")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theRecordOpensToTheHabitsAndAHeldOneShowsItsFigures() {
        val r = rig(411, 640) { Stack(recordOpen = true, supplementsOpen = false) }
        try {
            r.shot("phone_sections_record_open")
            assertNotNull(r.bounds["0.35.2"], "the habits")
            assertTrue(r.at("0.35.2").top > r.at("0.35.1").bottom - 2f, "under the Record's title")
            assertTrue(r.bounds["0.3.6"] == null, "no figures until one is held")
            assertTrue(r.bounds["0.35.3"] == null, "no repeating things here")
        } finally {
            r.scene.close()
        }
        val held = rig(411, 200) { RecordSection(true, {}, habitViews.map { it.copy(figures = "☁️ 3 days") }, {}, heldAtFirst = 2L) }
        try {
            held.shot("phone_record_held")
            assertNotNull(held.bounds["0.3.6"], "the held habit's figures")
            assertTrue("☁️ 3 days" in held.scene.texts())
        } finally {
            held.scene.close()
        }
    }

    @Test fun pressingARecordEmojiRecordsThatHabit() {
        var pressed: Long? = null
        val r = rig(411, 200) { RecordSection(true, {}, habitViews, { pressed = it }) }
        try {
            r.frames()
            r.tap(r.at("0.35.4").center) // the last habit drawn
            assertEquals(7L, pressed)
        } finally {
            r.scene.close()
        }
    }

    @Test fun aRestEveningOnThePhoneHasAFaintTickThatAsksWhatWasUsed() {
        val used = mutableListOf<String>()
        var ticked = 0
        val view = skinView(rest = true).copy(
            askUsed = true, day = 20_000L,
            choices = listOf(SkinChoiceView("CALM", "N", "Niacinamide", Color(0xFF63C7C1), false), SkinChoiceView("REST", "R", "Rest night", Color(0xFF9AA0B4), true), SkinChoiceView("TONER", "T", "Glycolic toner", Color(0xFFB993F5), false)),
        )
        val r = rig(360, 400) { Box(Modifier.padding(horizontal = 14.dp)) { SkinHalf(view, { ticked++ }, {}, {}, {}, onUsed = { used += it }) } }
        try {
            r.frames(6)
            assertTrue("0.23.2" !in r.bounds, "not an ordinary tick: there is no product to tick yet")
            r.tap(r.at("0.23.19").center)
            r.frames(12)
            r.shot("phone_skin_rest_menu")
            val texts = r.scene.texts()
            assertTrue("Niacinamide" in texts && "Glycolic toner" in texts && "Rest night" !in texts, "the products, without the rest night: $texts")
            r.tap(r.at("0.23.20").center) // the last one listed
            r.frames(6)
            assertEquals(listOf("TONER"), used, "what was used is reported")
            assertEquals(0, ticked)
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSkinCareIsOneRowTheEveningBeforeAndAfterEachSideOfTheDays() {
        val view = skinView().copy(before = SkinSideView("Toner", Color(0xFFE76F51)), after = SkinSideView("Vit C", Color(0xFFF4A261)), short = "C+Niacin.", day = 20_000L)
        val r = rig(360, 120) { Box(Modifier.padding(horizontal = 14.dp)) { SkinHalf(view, {}, {}, {}, {}) } }
        try {
            r.shot("phone_skin_row")
            val before = r.at("0.23.12")
            val day = r.at("0.23.1")
            val after = r.at("0.23.13")
            val tick = r.at("0.23.2")
            assertTrue(before.right <= day.left + 1f && day.right <= after.left + 1f && after.right <= tick.left + 1f, "in a row: $before $day $after $tick")
            assertTrue(listOf(before, after, tick).all { it.center.y in day.top..day.bottom }, "on one line")
            val texts = r.scene.texts()
            assertTrue("Toner" in texts && "Vit C" in texts && "C+Niacin." in texts, "$texts")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theRestNightsBetweenAreAnRForEachBetweenTheEveningsAndTheDay() {
        val view = skinView(rest = true).copy(
            before = SkinSideView("Toner", Color(0xFFE76F51)), after = SkinSideView("Vit C", Color(0xFFF4A261)), day = 20_000L,
            restBefore = listOf(26, 27), restAfter = listOf(29, 30, 31), restDay = "Mon 28", isToday = false,
        )
        val r = rig(360, 120) { Box(Modifier.padding(horizontal = 14.dp)) { SkinHalf(view, {}, {}, {}, {}) } }
        try {
            r.shot("phone_skin_row_rest")
            val before = r.at("0.23.14")
            val after = r.at("0.23.15")
            assertTrue(r.at("0.23.12").right <= before.left + 1f && before.right <= r.at("0.23.1").left + 1f, "between the evening before and the day: $before")
            assertTrue(r.at("0.23.1").right <= after.left + 1f && after.right <= r.at("0.23.13").left + 1f, "between the day and the evening after: $after")
            val texts = r.scene.texts()
            assertTrue(listOf("26", "27", "\u00d73", "Mon 28", "R").all { it in texts }, "two nights each with its date, three or more as one: $texts")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSkinCareTitleDropsDownTheComingEveningsAndHasTheUvInIt() {
        val view = skinView().copy(
            uv = listOf(UvView(1, Color(0xFF9FD6A8)), UvView(4, Color(0xFFF2C14E)), null),
            next = listOf(
                SkinNextView("Thu 17", "T", "Glycolic toner", Color(0xFFB993F5), rest = false, uv = UvView(4, Color(0xFFF2C14E))),
                SkinNextView("Fri 18", "R", "Rest", Color(0xFF9AA0B4), rest = true, uv = null),
            ),
        )
        val r = rig(360, 200) { Box(Modifier.padding(horizontal = 14.dp)) { SkinHalf(view, {}, {}, {}, {}) } }
        try {
            r.shot("phone_skin_uv")
            val title = r.at("0.23.16")
            val sun = r.at("0.23.18")
            assertTrue(sun.left >= title.right && sun.right <= r.at("0.23.11").left + 1f, "in the middle of the title row: $title $sun")
            assertTrue("0.23.17" !in r.bounds, "shut until the title is pressed")
            assertTrue(listOf("UV", "1", "4", "\u2013").all { it in r.scene.texts() }, "today, tomorrow and the day after: ${r.scene.texts()}")
            r.tap(title.center)
            r.shot("phone_skin_more")
            val texts = r.scene.texts()
            assertTrue(listOf("Thu 17", "Glycolic toner", "Fri 18", "Rest", "UV 4").all { it in texts }, "$texts")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSupplementsOpenToTheTabletsCloseTogetherByTimeOfDay() {
        val r = rig(411, 620) { Stack(recordOpen = false, supplementsOpen = true) }
        try {
            r.shot("phone_sections_supplements_open")
            val list = r.at("0.24.12")
            // Eight tablets by four times of the day, side by side and wrapping: about 165 dp (the old full-size card, a line to each, was well over 220).
            assertTrue(list.height / 2f < 185f, "the open list is compact: ${list.height / 2f} dp")
        } finally {
            r.scene.close()
        }
    }

    @Test fun theSupplementsRowHasAPlusForAddingYourOwnJustBeforeTheGearAndPressingItAsks() {
        var adds = 0
        val r = rig(411, 100) { SupplementsSection(false, {}, doseViews, tickable = true, onDose = {}, onSettings = {}, onAdd = { adds++ }) }
        try {
            r.shot("phone_supplements_plus")
            val plus = r.at("0.24.13")
            val gear = r.at("0.24.11")
            assertTrue(plus.right <= gear.left + 1f, "the + is just before the gear: $plus $gear")
            assertTrue(plus.left > r.at("0.24.8").left, "and after the title row's start")
            assertEquals(0, adds)
            r.tap(plus.center)
            assertEquals(1, adds, "pressing it asks to add a supplement")
        } finally {
            r.scene.close()
        }
    }

    @Test fun withoutAnAddActionTheSupplementsRowHasNoPlus() {
        val r = rig(411, 100) { SupplementsSection(false, {}, doseViews, tickable = true, onDose = {}, onSettings = {}) }
        try {
            r.frames()
            assertNotNull(r.bounds["0.24.11"], "the gear is there")
            assertTrue(r.bounds["0.24.13"] == null, "the + is not")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aMissedEveningOnThePhoneHasARedMarkThatListsWhatWasMeantAndRecordsIt() {
        val recorded = mutableListOf<SkinMissedView>()
        val night = SkinMissedView(19_999L, "Tue 27", "BRIGHTEN", "C", "Vitamin C", Color(0xFFF2B866))
        val own = night.copy(day = 20_000L, date = "Mon 28")
        val later = night.copy(day = 20_001L, date = "Wed 29", key = "CALM", letter = "N", name = "Niacinamide")
        val view = skinView(rest = true).copy(
            day = 20_000L, restDay = "Mon 28", tickable = true, before = SkinSideView("Toner", Color(0xFFE76F51)), after = SkinSideView("Vit C", Color(0xFFF4A261)),
            restBefore = listOf(27), missedBefore = listOf(night), missed = listOf(own),
            next = listOf(SkinNextView("Wed 29", "R", "Rest", Color(0xFF9AA0B4), rest = true, uv = null, missed = later)),
        )
        val r = rig(360, 400) { Box(Modifier.padding(horizontal = 14.dp)) { SkinHalf(view, {}, {}, {}, {}, onRecord = { recorded += it }) } }
        try {
            r.frames(6)
            r.shot("phone_skin_missed")
            val before = r.at("0.23.22")
            val mine = r.at("0.23.21")
            val day = r.at("0.23.1")
            assertTrue(before.right <= day.left + 1f && mine.left >= day.left && mine.right <= day.right + 1f, "a mark beside the rest night before, and one beside the day's R: $before $mine $day")
            assertNotNull(r.bounds["0.23.2"], "a missed evening keeps its tick")
            r.tap(mine.center)
            r.frames(12)
            r.shot("phone_skin_missed_menu")
            assertTrue("Vitamin C" in r.scene.texts(), "the menu names what was meant to go on: ${r.scene.texts()}")
            r.tap(r.at("0.23.25").center)
            r.frames(6)
            assertEquals(listOf(own), recorded, "pressing it records that evening")
            r.tap(r.at("0.23.16").center) // the coming evenings
            r.frames(8)
            r.tap(r.at("0.23.24").center)
            r.frames(12)
            r.tap(r.at("0.23.25").center)
            r.frames(6)
            assertEquals(listOf(own, later), recorded, "and so does the one in the coming evenings")
        } finally {
            r.scene.close()
        }
    }

    @Test fun thePresentDayReadsTodayAndTheComingListIsNotSaidTwice() {
        val view = skinView(rest = true).copy(
            isToday = true, restDay = "Mon 28", after = SkinSideView("Vit C", Color(0xFFF4A261)),
            next = listOf(SkinNextView("Wed 30", "N", "Niacinamide", Color(0xFF63C7C1), rest = false, uv = null)),
        )
        val r = rig(360, 300) { Box(Modifier.padding(horizontal = 14.dp)) { SkinHalf(view, {}, {}, {}, {}) } }
        try {
            r.shot("phone_skin_today")
            val shut = r.scene.texts()
            assertTrue("Today" in shut && "Mon 28" !in shut && "Vit C" in shut, "Today for the date, and the next evening beside it: $shut")
            r.tap(r.at("0.23.16").center)
            r.frames(8)
            r.shot("phone_skin_today_more")
            val open = r.scene.texts()
            assertTrue("Niacinamide" in open && "Vit C" !in open, "the list says what follows, so the row no longer does: $open")
        } finally {
            r.scene.close()
        }
    }

    @Test fun aRestNightIsAnRWithNoTick() {
        val r = rig(411, 200) { Stack(recordOpen = false, supplementsOpen = false, skin = skinView(rest = true)) }
        try {
            r.shot("phone_skin_rest")
            assertTrue("R" in r.scene.texts())
            assertTrue(r.bounds["0.23.2"] == null, "no tick on a rest night")
            assertNotNull(r.bounds["0.23.1"], "the evening is still there to hold and change")
        } finally {
            r.scene.close()
        }
    }
}
