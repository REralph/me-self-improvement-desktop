package com.example.a2desktop.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2desktop.data.DayOffTimerStore
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.diag.AppLog
import com.example.a2desktop.logic.DayOffCountdown
import com.example.a2desktop.logic.clockTimeText
import com.example.a2desktop.logic.dayOffCountdown
import com.example.a2desktop.logic.dayOffDetail
import com.example.a2desktop.logic.dayOffHeadline
import com.example.a2desktop.logic.dayOffNote
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.composed
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot

/** The size of the countdown's big line, in sp: 20 (it was 30; "I don't need it to be that big in the text", 2026-11-29). */
internal const val DAY_OFF_HEADLINE_SP = 20

/**
 * Words longer than this many letters — "1 month 26 days 6 hours 49 minutes" is 34 — are set a little smaller ([DAY_OFF_HEADLINE_LONG_SP], 2026-12-06), so even a date months away keeps to one line on the card
 * (at 20 sp about 28 letters fit across it).
 */
internal const val DAY_OFF_HEADLINE_LONG_AFTER = 28
internal const val DAY_OFF_HEADLINE_LONG_SP = 16

/** The size of the countdown's big line for these [words], in sp. */
internal fun dayOffHeadlineSp(words: String): Int = if (words.length > DAY_OFF_HEADLINE_LONG_AFTER) DAY_OFF_HEADLINE_LONG_SP else DAY_OFF_HEADLINE_SP

/** The purple of the glow behind the 👾 — the button's while the countdown card is showing (2026-12-01), the flying one's and the one on its day (12-09) — the phone's own (its `DayOffPurple`). */
internal val DayOffPurple = Color(0xFFB45CFF)

/** The size of the 👾 button beside the Phone, in dp, and of its alien, in sp. */
internal const val ALIEN_BUTTON_WIDTH_DP = 40
internal const val ALIEN_BUTTON_EMOJI_SP = 24

/**
 * The 👾 beside the Phone in the top bar (PC0.11, 2026-12-02: "the emoji on the desktop for the hours and minutes is not there — the alien should be beside the phone, just how it is on the phone app"): just
 * the alien, as on the phone's top row. It shows and hides the countdown card (PC1.14) — from another page it goes to the Calendar with the card showing — and while the card is showing it is lit by the soft
 * purple glow and nothing else (no circle, no ripple), like the Phone button beside it. It tells [flight] where it is, so the flying 👾 takes off from here. It is the only 👾 button since 2026-12-07 (the Habits
 * section's chip, PC1.6.1, was taken away; its number and the old top-bar 👾's, PC0.5, are retired).
 */
@Composable
internal fun AlienNavButton(lit: Boolean, onClick: () -> Unit, flight: DayOffFlightState? = null) {
    Box(
        modifier = Modifier
            .width(ALIEN_BUTTON_WIDTH_DP.dp)
            .height(PHONE_BUTTON_HEIGHT_DP.dp)
            .onGloballyPositioned { flight?.home = it.boundsInRoot() }
            .devRef("0.11", "Days-off countdown button (the alien beside the phone)")
            .emojiGlow(lit, DayOffPurple)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .semantics { role = Role.Button; selected = lit; contentDescription = "Countdown to your days off — press to " + if (lit) "hide it" else "show it" },
        contentAlignment = Alignment.Center,
    ) { Text("👾", fontSize = ALIEN_BUTTON_EMOJI_SP.sp) }
}

/**
 * The 👾 countdown card (PC1.14), at the top of the Calendar's right-hand column. It says the hours and minutes left until your next days off (or the moment you
 * picked) and what that is, and under it there are three words, written like the date at the top of the Calendar: **Automatic** (count to your next days off, from
 * the work times the phone shares), **Pick your own date** and the time. The one in force has a line of white neon under it, as Reference mode does. Pick your own
 * date arms **the main calendar** — [picking] — so the date is picked straight on the month grid, which scrolls as always; the next day pressed there is the date —
 * and it STAYS armed (2026-11-27), so the next day pressed is the new date, at once, until Automatic is pressed, the Pick button is pressed again or the card is
 * closed. While it is armed, Pick your own date is the lit one and Automatic is not (2026-12-14). The time is typed straight over its own words ([TimeWord]; no
 * box drops down and nothing lights under it), and is the time the countdown aims at on the days off and on a picked date alike. [clock] is the time now (a fake
 * one in tests); the card looks at it again every second. [picking] / [onPicking] are the card's half of the arming (the Calendar page holds the state and takes
 * the pressed day).
 */
@Composable
internal fun DayOffCard(
    store: DesktopStore,
    timer: DayOffTimerStore,
    clock: () -> ZonedDateTime,
    modifier: Modifier = Modifier,
    picking: Boolean = false,
    onPicking: (Boolean) -> Unit = {},
    // The day the pointer is over on the calendar while it is armed (2026-11-29): the countdown shows the time left to THAT day, as a preview, until the pointer leaves it.
    previewDate: LocalDate? = null,
) {
    val currentClock by rememberUpdatedState(clock)
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = currentClock()
        }
    }
    val schedule = store.workSchedule
    // A day that has gone can't be counted to (pressing one only looks at it), so the pointer over one previews nothing — the same as on the chip.
    val previewing = if (picking) previewDate?.takeIf { !it.isBefore(now.toLocalDate()) } else null
    val state = dayOffCountdown(schedule, now, timer.time, previewing ?: timer.pickedDate)

    val focusManager = LocalFocusManager.current
    OpenSection(modifier = modifier.fillMaxWidth().devRef("1.14", "Day-off countdown card"), sidePadding = 18.dp) {
        // The countdown comes first (2026-12-13: the line saying where it comes from and the ✕ are gone — the 👾 in the top bar puts the card away).
        Column(modifier = Modifier.fillMaxWidth().devRef("1.14.1", "Time left")) {
            // Smaller than it was (2026-11-29: "I don't need it to be that big in the text"): 20 sp, it was 30. While a day is being looked at on the calendar it is dimmer and says so.
            val headline = dayOffHeadline(state)
            val headlineSp = dayOffHeadlineSp(headline)
            Text(
                headline,
                fontSize = if (state is DayOffCountdown.Counting) headlineSp.sp else 15.sp,
                lineHeight = if (state is DayOffCountdown.Counting) (headlineSp + 5).sp else 20.sp,
                fontWeight = FontWeight.Bold,
                color = if (state is DayOffCountdown.Counting) WheelGreen.copy(alpha = if (previewing != null) 0.7f else 1f) else MaterialTheme.colorScheme.onSurface,
            )
            Text(dayOffDetail(state), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            dayOffNote(state)?.let { note ->
                Spacer(Modifier.height(4.dp))
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
        Spacer(Modifier.height(8.dp))
        // (A second line only if the column has been dragged too narrow for the three.)
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NeonWordButton(
                "👾 Automatic",
                description = "Automatic: count to my next days off",
                lit = !picking && timer.pickedDate == null,
                modifier = Modifier.devRef("1.14.8", "Automatic button"),
            ) {
                focusManager.clearFocus() // a time half typed is used first
                timer.useAutomatic()
                onPicking(false)
                AppLog.info("action", "day-off automatic chosen")
            }
            NeonWordButton(
                if (picking) "📅 Press a day…" else "📅 Pick your own date",
                description = if (picking) "Pick your own date: stop picking on the calendar" else "Pick your own date: pick it on the calendar",
                lit = picking || timer.pickedDate != null,
                modifier = Modifier.devRef("1.14.9", "Pick your own date button"),
            ) {
                focusManager.clearFocus()
                onPicking(!picking)
                AppLog.info("action", "day-off pick " + if (!picking) "armed" else "put down")
            }
            TimeWord(time = timer.time, onTime = { time ->
                timer.pickedDate?.let { timer.pick(it, time) } ?: timer.changeTime(time)
                AppLog.info("action", "day-off time typed")
            })
        }
    }
}

/**
 * The 👾 on the day the countdown goes to (2026-11-29), so it is plain where that day is on the month grid: the 👾 flies there from its button at the top (see DayOffFlight.kt) and, when it lands, pops
 * at the bottom of the cell (2026-12-13: it was in the middle) — a little big, settling on a spring — and stays, glowing purple; the cell has a purple light inside it, breathing slowly (2026-12-09: it was a green ring round the cell). It is drawn for the
 * day on the Calendar page's grid (see [dayOffGlow] for the light in the cell). While a flight is on its way it is hidden, so there is only ever one 👾.
 */
@Composable
internal fun DayOffMarker(modifier: Modifier = Modifier, size: TextUnit = 22.sp) {
    val flight = LocalDayOffFlight.current
    val hidden = flight?.flying == true
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(hidden) {
        if (!hidden) {
            pop.snapTo(1f)
            pop.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = androidx.compose.animation.core.Spring.StiffnessLow))
        }
    }
    var mine by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    Text(
        "👾",
        fontSize = size,
        lineHeight = size * 1.15f,
        modifier = modifier
            .onGloballyPositioned { c ->
                mine = c.boundsInRoot()
                flight?.marker = mine
            }
            // Its purple glow, the button's own: outside the layer below, so it is never cut off at the emoji's edges.
            .emojiGlow(!hidden, DayOffPurple)
            .graphicsLayer {
                val p = pop.value.coerceIn(0f, 1f)
                alpha = if (hidden) 0f else 1f - 0.6f * p
                val grow = 1f + 0.9f * p
                scaleX = grow
                scaleY = grow
            }
            .devRef("1.2.2", "Day off marker"),
    )
    // A cell that stops being the day (or scrolls away) takes its place off the page's note, so the flight never aims at a cell that is gone.
    androidx.compose.runtime.DisposableEffect(flight) { onDispose { if (flight != null && flight.marker == mine) flight.marker = null } }
}

/** How strong the faint purple ring round the cell of the day the countdown goes to is (2026-12-13: "very faint ... not the whole box a very bright purple"), and the soft halo just inside it. */
internal const val DAY_OFF_RING_ALPHA = 0.45f
internal const val DAY_OFF_HALO_ALPHA = 0.14f

/**
 * The day the countdown goes to ([enabled]): a very faint purple glow round its box — a thin line at the edge with a soft halo just inside — breathing slowly (still when the tests switch the pulse off). Put it
 * after the cell's own fill.
 */
internal fun Modifier.dayOffGlow(enabled: Boolean, corner: androidx.compose.ui.unit.Dp): Modifier = if (!enabled) this else composed {
    val breathing = System.getProperty("a2desktop.pulse") != "off"
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "dayOffGlow")
    val breathState: State<Float> = if (breathing) transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1_800, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "breath",
    ) else remember { androidx.compose.runtime.mutableStateOf(1f) }
    this.drawBehind {
        val breath = breathState.value
        val radius = corner.toPx()
        // The halo: three strokes, each a little narrower and stronger, then the thin line at the very edge.
        listOf(7.dp to 0.35f, 4.5.dp to 0.6f, 2.5.dp to 1f).forEach { (width, share) ->
            val w = width.toPx()
            drawRoundRect(DayOffPurple.copy(alpha = DAY_OFF_HALO_ALPHA * share * breath), Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius((radius - w / 2f).coerceAtLeast(0f)), style = Stroke(w))
        }
        val line = 1.dp.toPx()
        drawRoundRect(DayOffPurple.copy(alpha = DAY_OFF_RING_ALPHA * breath), Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line), CornerRadius((radius - line / 2f).coerceAtLeast(0f)), style = Stroke(line))
    }
}
