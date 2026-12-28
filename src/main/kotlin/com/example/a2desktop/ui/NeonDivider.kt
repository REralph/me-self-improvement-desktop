package com.example.a2desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The phone's white neon line (its ui/theme/HabitNeon.kt), brought to the PC's Calendar on 2026-12-08 in place of the boxes round the sections: a thin bright rim with a soft haze on both sides of it. The same colour,
// brightness and stack of strokes as the phone, so the two look alike; PhoneNeonDividerParityTest fails if the numbers ever differ. Three things are drawn with it: the line between two sections of a side column
// ([NeonDivider]), the two upright lines between the side columns and the month grid ([drawColumnLines]), and the line where a month begins (drawMonthLine in MonthScroll.kt) — which reaches those upright lines, so
// everything on the page that is a line of light is joined to the rest.

/** The colour of the line: a white neon, the pale cold white of the glow round the boxes. */
internal val NeonLineWhite = Color(0xFFE4EEFF)

/** How bright the whole faded line is: half. */
internal const val NEON_DIVIDER_STRENGTH = 0.5f

/** The strokes a neon line is built from, widest and faintest first: (width in dp, how strong it is at full brightness). The last is the crisp rim. */
internal val NEON_DIVIDER_LAYERS: List<Pair<Float, Float>> = listOf(7f to 0.10f, 4.5f to 0.18f, 3f to 0.30f, 1.6f to 1f)

/** How tall the space a line between two sections is drawn in, in dp: the line itself with its haze above and below. */
internal const val NEON_DIVIDER_HEIGHT_DP = 9

/** How far a line fades out at an end that touches nothing (the edge of the window), in dp. At an end that meets another line it does not fade. */
internal const val NEON_FADE_DP = 24

/** The upright lines fade over this much at the top of the page (under the top bar, above where any month line can be) and this much at the bottom, in dp. */
internal const val COLUMN_LINE_TOP_FADE_DP = 48
internal const val COLUMN_LINE_BOTTOM_FADE_DP = 16

/**
 * One line of white neon along [path], drawn as the stack of strokes into one layer shown at [NEON_DIVIDER_STRENGTH] (so where a wide stroke lies under a narrow one the light doesn't add up). [bounds] is the area the
 * layer covers: it must hold the line and its haze. [brush] colours it (a gradient fades an end out).
 */
internal fun DrawScope.drawNeonPath(path: Path, brush: Brush, bounds: Rect) {
    drawIntoCanvas { it.saveLayer(bounds, Paint().apply { alpha = NEON_DIVIDER_STRENGTH }) }
    for ((width, strength) in NEON_DIVIDER_LAYERS) {
        // Butt caps: a line stops exactly where it is told to, so one that ends on another line does not stick out past it. Round joins: the month line's corners are soft.
        drawPath(path, brush, alpha = strength, style = Stroke(width.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Round))
    }
    drawIntoCanvas { it.restore() }
}

/**
 * The line between two sections of a side column: it takes the width of the column (up to the upright line beside it) and [NEON_DIVIDER_HEIGHT_DP] of height. The end that faces the window's edge fades out; the other end
 * meets the upright line, so it stays bright up to it. [fadeStart] for the left column, [fadeEnd] for the right.
 */
@Composable
internal fun NeonDivider(modifier: Modifier = Modifier, fadeStart: Boolean = false, fadeEnd: Boolean = false) {
    Canvas(modifier.fillMaxWidth().height(NEON_DIVIDER_HEIGHT_DP.dp)) {
        val y = size.height / 2f
        val fade = (NEON_FADE_DP.dp.toPx() / size.width).coerceIn(0f, 0.5f)
        val brush = Brush.horizontalGradient(
            0f to if (fadeStart) Color.Transparent else NeonLineWhite,
            fade to NeonLineWhite,
            1f - fade to NeonLineWhite,
            1f to if (fadeEnd) Color.Transparent else NeonLineWhite,
            startX = 0f,
            endX = size.width,
        )
        drawNeonPath(Path().apply { moveTo(0f, y); lineTo(size.width, y) }, brush, Rect(0f, 0f, size.width, size.height))
    }
}

/**
 * The two upright lines of the Calendar page, at [leftX] and [rightX] (pixels): between the left column and the month grid, and between the grid and the right column. Each fades out at the top and the bottom — except
 * that the left one, which begins at [leftTop], under the header's line (2026-12-13), meets that line and so starts bright.
 */
internal fun DrawScope.drawColumnLines(leftX: Float, rightX: Float, leftTop: Float = 0f) {
    if (size.height <= 0f) return
    val bottom = (COLUMN_LINE_BOTTOM_FADE_DP.dp.toPx() / size.height).coerceIn(0f, 0.5f)
    val reach = NEON_DIVIDER_HEIGHT_DP.dp.toPx()
    for ((x, from) in listOf(leftX to leftTop, rightX to 0f)) {
        val top = (COLUMN_LINE_TOP_FADE_DP.dp.toPx() / size.height).coerceIn(0f, 0.5f)
        val brush = Brush.verticalGradient(
            0f to if (from > 0f) NeonLineWhite else Color.Transparent,
            top to NeonLineWhite,
            1f - bottom to NeonLineWhite,
            1f to Color.Transparent,
            startY = 0f,
            endY = size.height,
        )
        drawNeonPath(Path().apply { moveTo(x, from); lineTo(x, size.height) }, brush, Rect(x - reach, 0f, x + reach, size.height))
    }
}

/**
 * A side column of the Calendar: its sections one under another with a [NeonDivider] between them, scrolling with a desktop scrollbar. The column itself reaches from the window's edge to the upright line beside it, so the
 * lines between the sections can too; each section goes in a [SideSection], which gives it the room it has always had. [scrollbarEnd] is how far the scrollbar sits from the column's right-hand side.
 */
@Composable
internal fun SectionColumn(modifier: Modifier, scrollbarEnd: Dp, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberScrollState()
    Box(modifier) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(state), content = content)
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(state),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = scrollbarEnd),
        )
    }
}

/** One section of a [SectionColumn], [inset] from the column's sides. */
@Composable
internal fun SideSection(inset: PaddingValues, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(inset)) { content() }
}

/**
 * A section of the Calendar with no box round it (2026-12-08; it was a GlassCard with a white glow): just its contents, in the same text colour, with the same room at the sides as the box gave them. The white neon lines
 * ([NeonDivider]) say where one section ends and the next begins. Only the Calendar's side sections are like this: everything else on the PC keeps its boxes.
 */
@Composable
internal fun OpenSection(modifier: Modifier = Modifier, sidePadding: Dp = 16.dp, verticalPadding: Dp = OPEN_SECTION_PADDING_DP.dp, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(modifier = modifier.padding(horizontal = sidePadding, vertical = verticalPadding), content = content)
    }
}

/** The room above and below the contents of an [OpenSection], in dp (the line between two sections adds its own [NEON_DIVIDER_HEIGHT_DP]). */
internal const val OPEN_SECTION_PADDING_DP = 10
