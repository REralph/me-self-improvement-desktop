package com.example.a2desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.a2desktop.logic.UvLookup
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.logic.DayRoutine
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.SkinCareLog
import com.example.a2desktop.logic.availableKinds
import java.time.LocalDate
import java.time.YearMonth

// The Skin care card's "earlier evenings" (2026-12-21, PC only: "give it a button on the side of the box that I can click on, and slide up and down to see previous skin-care routine dates, even when the box is in the small
// mode … I'm not able to see if I've ticked it off, which is very bad"). The card is a wheel round the one day picked on the Calendar, and only that day's row shows a tick: the evening above it is a faded name with no tick
// and the evenings that were never ticked are folded into a faded "rest" line, so what had been ticked could only be seen by picking each day in turn. The clock button next to the gear opens a window of the evenings before the
// day picked, newest at the bottom, each with its date, what it was, a pencil to change it and its tick (a rest night's tick is faint and asks what was used). The slider down the left of the card (2026-12-22), and the
// mouse wheel while the pointer is on it (2026-12-23), move it back through the days, so the button is not needed. Going back never changes the card's size (2026-12-24, "be able to scroll when it is small"): shut, the
// list of those evenings stands in the wheel's place; opened by the title, the card is ONE list, those evenings, the day picked and the week after it, each date once (2026-12-23, "it's split in two halves").

/** How many earlier evenings the clock button takes the opened card back to; the rest are a scroll away. */
internal const val SKIN_HISTORY_VISIBLE = 5

/** How many rows the shut card shows while gone back, sharing the wheel's height between them. */
internal const val SKIN_SMALL_ROWS = 4

/** How tall a row of the window is, in dp: the height of a tick, so the ticks sit in an even column. */
internal const val SKIN_HISTORY_ROW_DP = TICK_BUTTON_DP

/**
 * The mouse wheel over what this is on (the card's slider): [onWheel] gets the notches (up is negative) of a turn that nothing under the pointer used, and says whether it used them; if not, the column round the card
 * scrolls.
 */
@Composable
internal fun Modifier.mouseWheel(onWheel: (Float) -> Boolean): Modifier {
    val current by rememberUpdatedState(onWheel)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll || event.changes.any { it.isConsumed }) continue
                val notches = event.changes.first().scrollDelta.y
                if (notches != 0f && current(notches)) event.changes.forEach { it.consume() }
            }
        }
    }
}

/**
 * One earlier evening: [kind] is what it was (what was recorded, else what the plan had for it), [done] whether it was ticked (or recorded), [missed] that the plan dropped it because nobody ticked it (it reads "Rest"
 * with a red "!"), [today] the card's today. A [kind] that is a rest night has no tick; so has an evening still to come (a later day picked on the Calendar), as on the day's own row; every other evening has one, so one that was done but never
 * ticked can still be given late.
 */
internal data class SkinHistoryRow(val date: LocalDate, val kind: EveningKind, val planned: EveningKind, val done: Boolean, val missed: Boolean, val today: LocalDate) {
    val rest: Boolean get() = kind == EveningKind.REST
    val tickable: Boolean get() = !rest && !date.isAfter(today)
}

/** The evenings of [routine] before [before], oldest first, each as the record [log] has it ([today] is the card's today). */
internal fun skinHistory(routine: List<DayRoutine>, log: SkinCareLog, before: LocalDate, today: LocalDate): List<SkinHistoryRow> =
    routine.filter { it.date.isBefore(before) }.sortedBy { it.date }.map { skinRow(it, log, today) }

private fun skinRow(day: DayRoutine, log: SkinCareLog, today: LocalDate) =
    SkinHistoryRow(date = day.date, kind = log.usedOn(day.date) ?: day.eveningKind, planned = day.eveningKind, done = log.doneOn(day.date), missed = day.missed && !log.doneOn(day.date), today = today)

/** Of [earlier], the rows from the last one with something on: what stands above the day when only the coming evenings are opened. */
internal fun skinSinceLastUsed(earlier: List<SkinHistoryRow>): List<SkinHistoryRow> =
    earlier.indexOfLast { !it.rest && !it.missed }.let { at -> if (at < 0) emptyList() else earlier.drop(at) }

/** The week of evenings after [picked], as rows (the card's title opens them). */
internal fun skinComing(routine: List<DayRoutine>, log: SkinCareLog, picked: LocalDate, today: LocalDate): List<SkinHistoryRow> =
    routine.filter { it.date.isAfter(picked) }.sortedBy { it.date }.take(SKIN_AHEAD_ROWS).map { skinRow(it, log, today) }

/**
 * The clock button on the Skin care card's title (PC1.5.23), next to the gear, the same round [CARD_BUTTON_DP] button: it opens and closes the earlier evenings. [open] lights it up while they are shown.
 * The clock with its arrow running back is drawn as strokes, so it looks the same whatever fonts the PC has.
 */
@Composable
internal fun SkinHistoryButton(open: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tip = if (open) "Hide the earlier evenings" else "Earlier evenings — scroll back to see what you ticked"
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = if (open) 1f else 0.85f)
    Tip(tip) {
        Box(
            modifier = modifier
                .size(CARD_BUTTON_DP.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (open) 0.26f else 0.12f))
                .clickable(onClick = onClick)
                .semantics { role = Role.Button; contentDescription = if (open) "Hide the earlier evenings" else "Show the earlier evenings" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(14.dp)) {
                val w = size.width
                val line = 1.4.dp.toPx()
                val stroke = Stroke(width = line, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val centre = Offset(w / 2f, w / 2f)
                val radius = w * 0.40f
                // The dial: an open circle that runs round anticlockwise from the top-left, and an arrowhead at its start that points back in time ...
                drawArc(color = ink, startAngle = -60f, sweepAngle = -290f, useCenter = false, topLeft = Offset(centre.x - radius, centre.y - radius), size = Size(radius * 2, radius * 2), style = stroke)
                val begin = Math.toRadians(-60.0)
                val at = Offset(centre.x + radius * Math.cos(begin).toFloat(), centre.y + radius * Math.sin(begin).toFloat())
                val head = w * 0.26f
                drawLine(ink, at, Offset(at.x + head, at.y - head * 0.15f), strokeWidth = line, cap = StrokeCap.Round)
                drawLine(ink, at, Offset(at.x + head * 0.1f, at.y + head * 0.95f), strokeWidth = line, cap = StrokeCap.Round)
                // ... and the hands.
                drawLine(ink, centre, Offset(centre.x, centre.y - radius * 0.62f), strokeWidth = line, cap = StrokeCap.Round)
                drawLine(ink, centre, Offset(centre.x + radius * 0.5f, centre.y + radius * 0.2f), strokeWidth = line, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * The card's ONE list (2026-12-23): the evenings before the day picked ([past], oldest first), the day's own row ([pickedRow]) and the ones after it ([coming]) — every date once, in the same columns. It is a window of
 * [rows] rows of [rowHeight], whatever is in it, so going back through it never changes the card's size (2026-12-24). It moves with the slider down the left of the card ([SkinSlider]) and with the mouse wheel over that;
 * the wheel over the rows is left to the column round the card. [history]: gone back to the earlier ones; [more] (the title): a week of coming evenings is in it.
 */
@Composable
internal fun SkinList(
    past: List<SkinHistoryRow>, coming: List<SkinHistoryRow>, rows: Int, rowHeight: Dp, history: Boolean, more: Boolean, picked: LocalDate, skin: SkinCareStore, uv: UvLookup, showUv: Boolean,
    state: LazyListState, modifier: Modifier = Modifier, pickedRow: @Composable () -> Unit,
) {
    val named = if (history) modifier.devRef("1.5.24", "Skin care: earlier evenings") else modifier
    LazyColumn(state = state, userScrollEnabled = false, modifier = named.fillMaxWidth().height(rowHeight * rows)) {
        if (history && past.isEmpty()) item(key = "none") {
            Box(Modifier.height(rowHeight).padding(start = SKIN_LIST_START_DP.dp), contentAlignment = Alignment.CenterStart) {
                Text("No earlier evenings yet", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(past, key = { it.date.toEpochDay() }) { row -> SkinHistoryLine(row, picked, skin, uv, showUv, rowHeight) }
        item(key = "picked") { Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.CenterStart) { pickedRow() } }
        item(key = "coming") {
            Column(modifier = if (more) Modifier.devRef("1.5.21", "Skin care: the coming evenings") else Modifier) {
                coming.forEach { row -> SkinHistoryLine(row, picked, skin, uv, showUv, rowHeight) }
            }
        }
    }
}

/** The slider down the left of the card's evenings: the least height it has (it runs as tall as the evenings beside it), how wide it is, and its round button. */
internal const val SKIN_SLIDER_DP = 96
internal const val SKIN_SLIDER_ROOM_DP = 16
private const val SKIN_KNOB_DP = 12

/** The slider's value that shows the newest of the earlier evenings: below half of it they are shut, and the rest of the line above it goes back through them. */
internal const val SKIN_SLIDER_OPEN = 0.12f

/** Where the slider's button sits: 0 = shut (the card as usual), [SKIN_SLIDER_OPEN] = the earlier evenings open on the newest, 1 = the oldest. [first] is the list's top row, [maxFirst] its top row on the newest. */
internal fun skinSliderAt(open: Boolean, first: Float, maxFirst: Int): Float =
    if (!open) 0f else SKIN_SLIDER_OPEN + (1f - SKIN_SLIDER_OPEN) * (if (maxFirst <= 0) 0f else ((maxFirst - first) / maxFirst).coerceIn(0f, 1f))

/** The list's top row for the slider at [value]. */
internal fun skinSliderRow(value: Float, maxFirst: Int): Int = ((1f - ((value - SKIN_SLIDER_OPEN) / (1f - SKIN_SLIDER_OPEN)).coerceIn(0f, 1f)) * maxFirst).roundToInt()

/**
 * The slider down the left of the Skin care card (2026-12-22: "a slider button where I can just click on it and slide it … on the left side of it"). Its round button rests at the bottom; slid up it goes back through
 * the earlier evenings, slid to the bottom it puts them away. A press on the line jumps there; a click on the button alone does the same as the clock button. Reference number PC1.5.28.
 */
@Composable
internal fun SkinSlider(value: Float, onSlide: (Float) -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val now = rememberUpdatedState(value)
    val slide = rememberUpdatedState(onSlide)
    val click = rememberUpdatedState(onClick)
    // While the button is held it stays under the pointer; otherwise it shows where the list is.
    var held by remember { mutableStateOf<Float?>(null) }
    // No tip: it came up over the evenings being slid through (2026-12-24).
    Canvas(
        modifier = modifier
            .width(SKIN_SLIDER_ROOM_DP.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = "Slider for the earlier skin-care evenings" }
            .pointerInput(Unit) {
                val knob = SKIN_KNOB_DP.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val travel = size.height - knob
                    fun valueAt(y: Float) = (1f - (y - knob / 2f) / travel).coerceIn(0f, 1f)
                    var grab = down.position.y - (knob / 2f + (1f - now.value) * travel)
                    val onButton = abs(grab) <= knob
                    if (!onButton) {
                        grab = 0f
                        valueAt(down.position.y).let { held = it; slide.value(it) }
                    }
                    var moved = false
                    drag(down.id) { change ->
                        if (abs(change.position.y - down.position.y) > 2f) moved = true
                        if (moved) valueAt(change.position.y - grab).let { held = it; slide.value(it) }
                        change.consume()
                    }
                    held = null
                    if (onButton && !moved) click.value()
                }
            },
    ) {
        val knob = SKIN_KNOB_DP.dp.toPx()
        val x = size.width / 2f
        val foot = size.height - knob / 2f
        val at = Offset(x, knob / 2f + (1f - (held ?: value)) * (size.height - knob))
        drawLine(Color.White.copy(alpha = 0.18f), Offset(x, knob / 2f), Offset(x, foot), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        // The stretch gone back through, brighter.
        drawLine(Color.White.copy(alpha = 0.55f), at, Offset(x, foot), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), center = at, radius = knob * 0.8f), radius = knob * 0.8f, center = at)
        drawCircle(Color.White, radius = knob / 2f, center = at)
    }
}

/** One evening of the list: its date, what it was and, unless it is after the day picked and still to come, its pencil and tick. */
@Composable
private fun SkinHistoryLine(row: SkinHistoryRow, picked: LocalDate, skin: SkinCareStore, uv: UvLookup, showUv: Boolean, height: Dp) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().height(height).padding(start = SKIN_LIST_START_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        SkinDate(row.date, row.today, MaterialTheme.typography.labelSmall, YearMonth.from(picked))
        if (showUv) UvSlot(uv.on(row.date))
        if (row.rest || row.missed) {
            Row(modifier = Modifier.weight(1f).padding(start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Rest", style = MaterialTheme.typography.labelMedium, color = colors.onSurface.copy(alpha = SKIN_REST_ALPHA), maxLines = 1)
                if (row.missed) MissedMark(listOf(MissedEvening(row.date, row.planned)), { skin.setUsed(it.date, it.planned) }, Modifier.padding(start = 6.dp))
            }
        } else {
            EveningChip(row.kind, small = true)
            Text(row.kind.label, style = MaterialTheme.typography.labelMedium, color = colors.onSurface, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (row.date.isAfter(picked) && row.date.isAfter(row.today)) {
            Spacer(Modifier.width((EDIT_BUTTON_DP + 2 + TICK_BUTTON_DP).dp)) // still to come: nothing to press, the columns stay straight
        } else {
            // The pencil: what this evening really was. A product picked for one that has gone is recorded as used (see [SkinCareStore.chooseEvening]).
            var choosing by remember { mutableStateOf(false) }
            Box {
                EditButton(tip = "Change what this evening was") { choosing = true }
                EveningChoices(
                    expanded = choosing,
                    date = row.date,
                    current = row.kind,
                    kinds = availableKinds(skin.retired),
                    chosen = row.date in skin.log.chosenKinds,
                    onChoose = { skin.chooseEvening(row.date, it, row.today); choosing = false },
                    onClose = { choosing = false },
                )
            }
            Spacer(Modifier.width(2.dp))
            if (row.tickable) {
                NeonTick(
                    done = row.done,
                    presumed = false,
                    small = true,
                    tip = when {
                        row.done -> "Done — tap to take the tick back"
                        row.date == row.today -> "Tap when you've done tonight's routine"
                        else -> "Not ticked — tap if you did it"
                    },
                ) { skin.toggleEvening(row.date, row.planned) }
            } else if (row.rest && !row.date.isAfter(row.today)) {
                RestTick(row.date, skin, small = true)
            } else {
                Spacer(Modifier.width(TICK_BUTTON_DP.dp)) // an evening still to come: no tick, the column stays straight
            }
        }
    }
}
