package com.example.a2desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The three window buttons are red; close turns solid red, with a white cross, while the mouse is on it. */
val WindowRed = Color(0xFFFF4D4D)
val WindowRedHover = Color(0xFFE5342B)
val WindowButtonWidth = 46.dp

/** The room between the ⚙ and the minimise button. */
internal val WindowButtonsGap = 10.dp

/**
 * What the app's top bar needs from the window around it: what the three buttons do, and [drag], which makes an empty part of the bar move the window. The window has no bar of Windows' own, and since 2026-12-15 no
 * second bar of the app's above the tabs either: it is all one row. The app gives this to [A2App]; previews and page tests give none, and the bar then has no window buttons.
 */
class WindowControls(
    val maximised: Boolean,
    val onMinimise: () -> Unit,
    val onToggleMaximise: () -> Unit,
    val onClose: () -> Unit,
    val drag: Modifier = Modifier,
)

private enum class Glyph { MINIMISE, MAXIMISE, RESTORE, CLOSE }

/** Minimise, maximise / restore and close, at the right-hand end of the top bar, each [height] tall. */
@Composable
internal fun WindowButtons(window: WindowControls, height: Dp) {
    Row {
        WindowButton(Glyph.MINIMISE, "Minimise", height, window.onMinimise)
        WindowButton(if (window.maximised) Glyph.RESTORE else Glyph.MAXIMISE, if (window.maximised) "Restore" else "Maximise", height, window.onToggleMaximise)
        WindowButton(Glyph.CLOSE, "Close", height, window.onClose)
    }
}

/**
 * Lies BEHIND the top bar's buttons and does what a window's own bar does wherever no button is on top of it: dragging there moves the window, and a double-click maximises or restores it.
 */
@Composable
internal fun WindowDragArea(window: WindowControls, modifier: Modifier = Modifier) {
    val toggle by rememberUpdatedState(window.onToggleMaximise)
    Box(modifier.then(window.drag).pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggle() }) })
}

@Composable
private fun WindowButton(glyph: Glyph, description: String, height: Dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val closing = glyph == Glyph.CLOSE
    val background = when {
        !hovered -> Color.Transparent
        closing -> WindowRedHover
        else -> WindowRed.copy(alpha = 0.18f)
    }
    val ink = if (hovered && closing) Color.White else WindowRed

    Box(
        modifier = Modifier
            .size(WindowButtonWidth, height)
            .background(background)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(12.dp)) {
            val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Square)
            val w = size.width
            val h = size.height
            when (glyph) {
                Glyph.MINIMISE -> drawLine(ink, Offset(0f, h / 2), Offset(w, h / 2), stroke.width, StrokeCap.Square)
                Glyph.MAXIMISE -> drawRect(ink, topLeft = Offset(0.5f, 0.5f), size = Size(w - 1f, h - 1f), style = stroke)
                Glyph.RESTORE -> {
                    // Two overlapping squares: the front one low-left, the back one peeking up-right.
                    val side = w * 0.72f
                    drawRect(ink, topLeft = Offset(0.5f, h - side - 0.5f), size = Size(side, side), style = stroke)
                    drawLine(ink, Offset(w * 0.28f, 0.5f), Offset(w - 0.5f, 0.5f), stroke.width, StrokeCap.Square)
                    drawLine(ink, Offset(w - 0.5f, 0.5f), Offset(w - 0.5f, h * 0.72f), stroke.width, StrokeCap.Square)
                    drawLine(ink, Offset(w * 0.72f, h * 0.72f), Offset(w - 0.5f, h * 0.72f), stroke.width, StrokeCap.Square)
                    drawLine(ink, Offset(w * 0.28f, 0.5f), Offset(w * 0.28f, h - side), stroke.width, StrokeCap.Square)
                }
                Glyph.CLOSE -> {
                    drawLine(ink, Offset(0f, 0f), Offset(w, h), stroke.width, StrokeCap.Square)
                    drawLine(ink, Offset(w, 0f), Offset(0f, h), stroke.width, StrokeCap.Square)
                }
            }
        }
    }
}
