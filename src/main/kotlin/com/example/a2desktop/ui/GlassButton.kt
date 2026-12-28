package com.example.a2desktop.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** How long the neon of a [flash] button takes to fade after a press, in milliseconds. */
internal const val GLASS_FLASH_MS = 900

/**
 * The app's glass button (2026-12-13: the same style for Today, Year and the 👾 card's choices): a narrow see-through pill with no coloured box round it. [lit] (it is the choice in force) stands it up a little and
 * puts a line of [neon] light under it, like the one under Reference mode. [flash] lights that line for a moment when it is pressed and lets it fade (the Today button).
 */
@Composable
internal fun GlassButton(
    label: String,
    modifier: Modifier = Modifier,
    neon: Color = Color.White,
    lit: Boolean = false,
    flash: Boolean = false,
    height: Dp = 30.dp,
    description: String = label,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pressed = remember { Animatable(0f) }
    val standing by animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "glass")
    val glow = { maxOf(standing, pressed.value) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .scale(1f + 0.03f * standing + 0.05f * pressed.value)
            .height(height)
            .neonUnderline(enabled = lit || flash, color = neon, strength = glow)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (lit) 0.18f else 0.10f), Color.White.copy(alpha = if (lit) 0.07f else 0.03f))))
            .border(1.dp, Color.White.copy(alpha = if (lit) 0.28f else 0.14f), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (flash) scope.launch {
                    pressed.snapTo(1f)
                    pressed.animateTo(0f, tween(GLASS_FLASH_MS))
                }
                onClick()
            }
            .semantics { role = Role.Button; selected = lit; contentDescription = description }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = if (lit) 1f else 0.85f), maxLines = 1, softWrap = false)
    }
}

/** The white glow of the date line at the top of the Calendar; the 👾 card's words wear the same. */
internal val HeaderNeonShadow = Shadow(color = Color.White.copy(alpha = 0.85f), blurRadius = 14f)

/** The size of the 👾 card's words, in sp: the date line's style at a size that fits three of them on a line. */
internal const val NEON_WORD_SP = 14

/** How thick the white line under a [NeonWordButton] — and under "Today" on the Skin care card — is, against the usual neon underline, tube and glow (2026-12-23: "the white neon line to be more thinner"; it was 0.7). The phone's is the same (ui/theme/GlassButton.kt). */
internal const val NEON_WORD_LINE_THICKNESS = 0.45f

/**
 * A button that is only its words, written like the date at the top of the Calendar (2026-12-14: "keep it ... like the date same text format, but the correct size"): no box round them. [lit] (it is the choice in
 * force) puts a line of white neon under it, the same as under Reference mode. It was bubble writing with a green line for one day (2026-12-13).
 */
@Composable
internal fun NeonWordButton(label: String, modifier: Modifier = Modifier, lit: Boolean = false, description: String = label, onClick: () -> Unit) {
    val standing by animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "word")
    Box(
        modifier = modifier
            .height(30.dp)
            .neonUnderline(enabled = lit, color = Color.White, strength = { standing }, thickness = NEON_WORD_LINE_THICKNESS)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics { role = Role.Button; selected = lit; contentDescription = description }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = neonWordStyle(), maxLines = 1, softWrap = false)
    }
}

/** The date line's style (bold white in a white glow) at [NEON_WORD_SP]. */
@Composable
internal fun neonWordStyle(): TextStyle =
    MaterialTheme.typography.headlineSmall.copy(fontSize = NEON_WORD_SP.sp, lineHeight = (NEON_WORD_SP + 4).sp, fontWeight = FontWeight.SemiBold, color = Color.White, shadow = HeaderNeonShadow)
