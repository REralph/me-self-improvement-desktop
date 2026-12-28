package com.example.a2desktop.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// The Calendar's month grid scrolls: one long list of week rows (Monday to Sunday) from five years back to five years ahead, drawn lazily, so the mouse wheel moves
// smoothly down through the months instead of a button flipping one month at a time. Where a month begins a white neon line (the phone's, see NeonDivider.kt) is drawn between its days and the days of the month
// before — a staircase along the cell edges, since a week row usually holds the end of one month and the start of the next. The helpers here are plain functions of dates.

/** How many years before this one the grid goes back, and how many years after it goes on. */
internal const val GRID_YEARS_BACK = 5
internal const val GRID_YEARS_AHEAD = 5

/** The Monday of the week [date] is in — the grid starts its rows on Mondays, like every calendar in the app. */
internal fun mondayOf(date: LocalDate): LocalDate = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

/** The Monday of the first week row of the grid: the week with 1 January, [GRID_YEARS_BACK] years before [today]'s year. */
internal fun gridAnchor(today: LocalDate): LocalDate = mondayOf(LocalDate.of(today.year - GRID_YEARS_BACK, 1, 1))

/** How many week rows the grid has: through the week with 31 December, [GRID_YEARS_AHEAD] years after [today]'s year. */
internal fun gridWeeks(today: LocalDate): Int =
    ChronoUnit.WEEKS.between(gridAnchor(today), mondayOf(LocalDate.of(today.year + GRID_YEARS_AHEAD, 12, 31))).toInt() + 1

/** The row of the grid that holds [date]. */
internal fun gridRowOf(anchor: LocalDate, date: LocalDate): Int = ChronoUnit.WEEKS.between(anchor, mondayOf(date)).toInt()

/** The row that holds the 1st of [month]: put at the top of the grid it shows that month from its first day, as the grid always did. */
internal fun monthStartRow(anchor: LocalDate, month: YearMonth): Int = gridRowOf(anchor, month.atDay(1))

/** The Monday that row [row] of the grid starts on. */
internal fun gridRowMonday(anchor: LocalDate, row: Int): LocalDate = anchor.plusWeeks(row.toLong())

/**
 * The month the grid is showing when row [topRow] is the first in view: the month of the Thursday of the third row — six rows are in view, so that is the month
 * most of them belong to. With a month's first row at the top (the grid's resting place for a month) it is always that month.
 */
internal fun monthShownAt(anchor: LocalDate, topRow: Int): YearMonth = YearMonth.from(gridRowMonday(anchor, topRow + 2).plusDays(3))

/** Where in the week starting [monday] a new month begins: the column (0 = Monday … 6 = Sunday) of the 1st, or null when no 1st falls in that week. */
internal fun firstOfMonthColumn(monday: LocalDate): Int? = (0..6).firstOrNull { monday.plusDays(it.toLong()).dayOfMonth == 1 }

/** Asks the grid to scroll to a month ([nonce] is new each time, so asking for the same month twice still scrolls). */
internal data class MonthJump(val month: YearMonth, val nonce: Int)

/** How many week rows are in view at once: any month, from its first week to its last. */
internal const val GRID_VISIBLE_ROWS = 6

/**
 * Asks the grid to show [day]'s week (going to today does): it scrolls only when that week is not already in view, and then only as far as it takes to bring it in
 * (to the top of the grid when it is above, to the bottom when it is below). [nonce] is new each time.
 */
internal data class DayReveal(val day: LocalDate, val nonce: Int)

/** The row to put at the top of the grid to bring [row] into view when row [first] is at the top now, or null when [row] is in view already. */
internal fun topRowToReveal(row: Int, first: Int): Int? = when {
    row < first -> row
    row > first + GRID_VISIBLE_ROWS - 1 -> row - (GRID_VISIBLE_ROWS - 1)
    else -> null
}

/**
 * How much room, in dp, the cells next to the white month line give up on the side that faces it (2026-12-01: "keep a gap at the line between the months … make both boxes smaller"): the last days of a month and
 * the first days of the next are smaller by this much on the edge toward the line, so the line has air on both sides of it. (The user said "2 centimetres" each side, which can't be meant literally; this is about
 * 2 mm on the screen. One number to change if it should be more or less.) The phone's file has its own number for its own cell size.
 */
internal const val MONTH_LINE_MARGIN_DP = 5

/** Which edges of a day's cell face the white month line. */
internal data class MonthLineEdges(val top: Boolean = false, val bottom: Boolean = false, val start: Boolean = false, val end: Boolean = false) {
    val any: Boolean get() = top || bottom || start || end
}

/**
 * Which sides of [date]'s cell face the month line (a staircase along the cell edges between the last days of a month and the first of the next, so a cell has none, one or two): the top of a day in the first seven
 * days of its month (the cell above it is last month's), the bottom of one in the last seven, the left of the 1st and the right of the month's last day (unless that is the edge of the week, where the line is the one
 * above or below). Plain function of the date: the phone's MonthScroll.kt has the same one.
 */
internal fun monthLineEdges(date: LocalDate): MonthLineEdges {
    val column = date.dayOfWeek.value - 1
    val length = date.lengthOfMonth()
    return MonthLineEdges(
        top = date.dayOfMonth <= 7,
        bottom = date.dayOfMonth > length - 7,
        start = date.dayOfMonth == 1 && column > 0,
        end = date.dayOfMonth == length && column < 6,
    )
}

/** Half the height of the neon box that holds the month's name in the middle of its line, its room either side of the name, and the softness of its corners, in dp. */
internal const val MONTH_LABEL_HALF_DP = 9
private const val MONTH_LABEL_PAD_DP = 9
private const val MONTH_LABEL_CORNER_DP = 4

/** Where the box with the month's name sits on a month line: its [centre] across the grid, and whether that is on the upper run of the staircase ([onTop]) or the lower. */
internal data class MonthLabelSpot(val centre: Float, val onTop: Boolean)

/**
 * The middle of a grid [width] wide — unless the staircase's step, at [xEdge] (the 1st is in [column]), would be inside the box ([half] its half width, [margin] the room it keeps from the step): then just beside the
 * step, on the side nearer the middle.
 */
internal fun monthLabelSpot(column: Int, width: Float, xEdge: Float, half: Float, margin: Float): MonthLabelSpot {
    val middle = width / 2f
    if (column == 0) return MonthLabelSpot(middle, onTop = true)
    val centre = when {
        kotlin.math.abs(xEdge - middle) > half + margin -> middle
        xEdge <= middle -> xEdge + half + margin
        else -> xEdge - half - margin
    }
    return MonthLabelSpot(centre, onTop = centre > xEdge)
}

/**
 * Draws the soft white neon line for a month that begins in the week row at [top] (its y in the grid, [height] tall), between its cells and the cells of the month before:
 * if the 1st is a Monday, straight across the top of the row; otherwise along the top of the new month's cells to the right of the 1st, down the edge between the last day
 * of the old month and the 1st, and along the bottom of the old month's cells to its left. [gap] is the space between cells (the line runs down the middle of it). Both ends
 * go [reach] past the grid, to meet the upright lines either side of it, so the month line and the lines round the side sections are one piece (2026-12-08). It is the same
 * line as those and as the phone's (see NeonDivider.kt): a thin bright rim with a soft haze (it was a blurred line of its own until then).
 *
 * With [name] (2026-12-13: "in the center of it, the month"), the line opens in the middle into a square of neon round the month's name in white: it splits, one half goes over the name and one under it, and they
 * join again after it. [fill] is what the inside of the square is filled with, so the name reads over whatever is behind.
 */
internal fun DrawScope.drawMonthLine(column: Int, top: Float, height: Float, gap: Float, reach: Float, name: TextLayoutResult? = null, fill: Color = Color.Transparent) {
    val cellWidth = (size.width - 6 * gap) / 7f
    val yTop = top - gap / 2f
    val yBottom = top + height + gap / 2f
    val xEdge = column * (cellWidth + gap) - gap / 2f
    val left = -reach
    val right = size.width + reach
    val boxHalf = MONTH_LABEL_HALF_DP.dp.toPx()
    val corner = MONTH_LABEL_CORNER_DP.dp.toPx()
    val halfWidth = if (name == null) 0f else name.size.width / 2f + MONTH_LABEL_PAD_DP.dp.toPx()
    val spot = if (name == null) null else monthLabelSpot(column, size.width, xEdge, halfWidth, corner)
    val labelY = if (spot != null && !spot.onTop) yBottom else yTop
    if (spot != null && fill.alpha > 0f) {
        drawRoundRect(fill, Offset(spot.centre - halfWidth, labelY - boxHalf), Size(halfWidth * 2f, boxHalf * 2f), CornerRadius(corner))
    }
    val path = Path().apply {
        // One level run of the line from [from] to [to] (right to left or left to right), opened into the box when the name is on this run.
        fun run(from: Float, to: Float, y: Float, hasBox: Boolean) {
            if (!hasBox || spot == null) {
                moveTo(from, y)
                lineTo(to, y)
                return
            }
            val x0 = spot.centre - halfWidth
            val x1 = spot.centre + halfWidth
            val rightToLeft = from > to
            moveTo(from, y)
            lineTo(if (rightToLeft) x1 else x0, y)
            listOf(-boxHalf, boxHalf).forEach { side ->
                moveTo(x0, y)
                lineTo(x0, y + side - if (side > 0) corner else -corner)
                quadraticTo(x0, y + side, x0 + corner, y + side)
                lineTo(x1 - corner, y + side)
                quadraticTo(x1, y + side, x1, y + side - if (side > 0) corner else -corner)
                lineTo(x1, y)
            }
            moveTo(if (rightToLeft) x0 else x1, y)
            lineTo(to, y)
        }
        if (column == 0) {
            run(left, right, yTop, hasBox = true)
        } else {
            run(right, xEdge, yTop, hasBox = spot?.onTop == true)
            moveTo(xEdge, yTop)
            lineTo(xEdge, yBottom)
            run(xEdge, left, yBottom, hasBox = spot?.onTop == false)
        }
    }
    val haze = NEON_DIVIDER_HEIGHT_DP.dp.toPx() + boxHalf
    drawNeonPath(path, SolidColor(NeonLineWhite), Rect(left, yTop - haze, right, yBottom + haze))
    if (name != null && spot != null) {
        drawText(name, topLeft = Offset(spot.centre - name.size.width / 2f, labelY - name.size.height / 2f))
    }
}

/** How many days ahead of today the skin-care plan is worked out for the grid's evening codes (about three years; further on, days show no code). */
internal const val GRID_PLAN_DAYS = 3 * 366
