package com.example.a2desktop.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.a2desktop.data.LEFT_COLUMN_MIN_DP
import com.example.a2desktop.data.RIGHT_COLUMN_MIN_DP
import java.awt.Cursor

/** How wide the grip on a line is and how much of the top of the line it covers (about 2 cm), in dp. */
internal const val RESIZE_HANDLE_WIDTH_DP = 14
internal const val RESIZE_HANDLE_HEIGHT_DP = 76

/** The narrowest the month grid is left while the window has the room, in dp: the side columns give way first. */
internal const val MIN_GRID_DP = 460

/** The room the page takes besides the grid and the two columns: an edge and a gap each side. */
private const val FIXED_DP = 2 * PAGE_EDGE_DP + 2 * COLUMN_GAP_DP

/**
 * The widths the columns are drawn at in a page [total] dp wide, when the user has chosen [left] and [right]: as chosen while the month grid keeps [MIN_GRID_DP]; in a narrower window the right column gives way
 * first and then the left, neither below its narrowest.
 */
internal fun fitColumns(total: Float, left: Float, right: Float): Pair<Float, Float> {
    var l = left
    var r = right
    var short = MIN_GRID_DP - (total - l - r - FIXED_DP)
    if (short > 0f) {
        val cut = minOf(short, (r - RIGHT_COLUMN_MIN_DP).coerceAtLeast(0f))
        r -= cut
        short -= cut
    }
    if (short > 0f) l -= minOf(short, (l - LEFT_COLUMN_MIN_DP).coerceAtLeast(0f))
    return l to r
}

/** The widest a column may be dragged in a page [total] dp wide when the other column is [other] wide: the grid keeps [MIN_GRID_DP]. */
internal fun widestColumn(total: Float, other: Float): Float = total - other - FIXED_DP - MIN_GRID_DP

/**
 * The grip at the top of one of the upright lines (2026-12-13: "only the top part ... about 2 centimetres" of the line): the pointer turns into the sideways arrows over it, the line brightens, and dragging it makes
 * the column beside it wider or narrower. [onStart] is called as the drag begins, [onDrag] with each movement in dp (to the right is positive) and [onDone] when it is let go.
 */
@Composable
internal fun ColumnHandle(onStart: () -> Unit, onDrag: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .width(RESIZE_HANDLE_WIDTH_DP.dp)
            .height(RESIZE_HANDLE_HEIGHT_DP.dp)
            .hoverable(source)
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; start() },
                    onDragEnd = { dragging = false; done() },
                    onDragCancel = { dragging = false; done() },
                ) { change, amount ->
                    change.consume()
                    drag(amount / density)
                }
            }
            .drawBehind {
                if (hovered || dragging) {
                    val x = size.width / 2f
                    drawLine(Color.White.copy(alpha = 0.28f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                }
            },
    )
}
