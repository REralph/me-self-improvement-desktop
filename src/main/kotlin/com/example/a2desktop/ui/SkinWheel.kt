package com.example.a2desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2desktop.logic.DayRoutine
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.UvLookup
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How far past the day picked the routine is worked out for the wheel (rest nights in a row are few). */
internal const val SKIN_WHEEL_AHEAD = 10

/**
 * The wheel round the day picked (2026-12-13: "only the current one in the middle, the last one used above, the next one below, the rest rows as small as possible"): [before] is the last evening before it with
 * something on, [after] the next one after it, [day] its own evening (null before the routine began), and [restBefore] / [restAfter] the rest evenings that lie between, of which [missedBefore] / [missedAfter] were
 * in fact missed (2026-12-23).
 */
internal data class SkinWheelRows(
    val before: DayRoutine?, val restBefore: List<LocalDate>, val day: DayRoutine?, val restAfter: List<LocalDate>, val after: DayRoutine?,
    val missedBefore: List<MissedEvening> = emptyList(), val missedAfter: List<MissedEvening> = emptyList(),
)

/** [active]: whether an evening has something on (not a rest night, and not one that was missed). */
internal fun skinWheel(routine: List<DayRoutine>, selected: LocalDate, active: (DayRoutine) -> Boolean): SkinWheelRows {
    val before = routine.lastOrNull { it.date.isBefore(selected) && active(it) }
    val after = routine.firstOrNull { it.date.isAfter(selected) && active(it) }
    val restBefore = before?.let { daysBetween(it.date, selected) }.orEmpty()
    val restAfter = after?.let { daysBetween(selected, it.date) }.orEmpty()
    return SkinWheelRows(
        before = before,
        restBefore = restBefore,
        day = routine.firstOrNull { it.date == selected },
        restAfter = restAfter,
        after = after,
        missedBefore = missedAmong(routine, restBefore),
        missedAfter = missedAmong(routine, restAfter),
    )
}

/** The days strictly between [from] and [to], oldest first. */
private fun daysBetween(from: LocalDate, to: LocalDate): List<LocalDate> = (1 until ChronoUnit.DAYS.between(from, to)).map(from::plusDays)

/** Rest evenings' dates, short: "Fri 12", "Fri 12, Sat 13", or the first to the last for more; [today] reads "Today". */
internal fun restDates(dates: List<LocalDate>, today: LocalDate? = null): String {
    fun name(date: LocalDate) = if (date == today) "Today" else date.format(skinRowDayFmt)
    return if (dates.size <= 2) dates.joinToString(", ") { name(it) } else "${name(dates.first())} – ${name(dates.last())}"
}

/** Turns [content] like a wheel when the day picked changes: up to a later day, down to an earlier one (held still in the tests, whose build switches the selection animation off). */
@Composable
internal fun TurningWheel(selected: LocalDate, content: @Composable (LocalDate) -> Unit) {
    if (System.getProperty("a2desktop.select") == "off") {
        content(selected)
        return
    }
    AnimatedContent(
        targetState = selected,
        transitionSpec = {
            val way = if (targetState > initialState) 1 else -1
            (slideInVertically(tween(320)) { way * it / 2 } + fadeIn(tween(320))) togetherWith (slideOutVertically(tween(320)) { -way * it / 2 } + fadeOut(tween(220))) using SizeTransform(clip = true)
        },
        label = "skinWheel",
    ) { content(it) }
}

/** The evening above or below the day picked: its day, chip and name, a little narrower than the middle, like the far side of a wheel (at full strength: not faded, 2026-12-23). */
@Composable
internal fun WheelSideRow(day: DayRoutine, kind: EveningKind, today: LocalDate, uv: UvLookup, showUv: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = 0.96f }
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        SkinDate(day.date, today, MaterialTheme.typography.labelSmall)
        if (showUv) UvSlot(uv.on(day.date))
        EveningChip(kind, small = true)
        Text(kind.label, style = MaterialTheme.typography.labelMedium, color = colors.onSurface, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
    }
}

/** The rest evenings between, in the thinnest line: their dates under the other dates (2026-12-14), at [SKIN_REST_ALPHA] (2026-12-23), with a red "!" after them when any of them was in fact missed ([MissedMark]). */
@Composable
internal fun WheelRestLine(dates: List<LocalDate>, missed: List<MissedEvening>, onRecord: (MissedEvening) -> Unit, modifier: Modifier = Modifier, markModifier: Modifier = Modifier, today: LocalDate? = null) {
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = SKIN_REST_ALPHA)
    Row(modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(restDates(dates, today), fontSize = 10.sp, lineHeight = 12.sp, color = ink, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = SKIN_DATE_COLUMN_DP.dp).padding(end = 4.dp))
        Text("rest", fontSize = 10.sp, lineHeight = 12.sp, color = ink, maxLines = 1, softWrap = false)
        if (missed.isNotEmpty()) MissedMark(missed, onRecord, Modifier.padding(start = 6.dp).then(markModifier))
    }
}

/** The column the wheel's rows stack in. */
internal val SKIN_WHEEL_SPACING = Arrangement.spacedBy(2.dp)

/** The wheel: the last evening with something on, the rest between, the day picked ([dayRow]), the rest after it and the next evening. [kindOf] says what an evening has on. */
@Composable
internal fun SkinWheelColumn(wheel: SkinWheelRows, kindOf: (DayRoutine) -> EveningKind, today: LocalDate, uv: UvLookup, showUv: Boolean, onRecord: (MissedEvening) -> Unit, dayRow: @Composable (DayRoutine) -> Unit, noPlan: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = SKIN_WHEEL_SPACING) {
        wheel.before?.let { WheelSideRow(it, kindOf(it), today, uv, showUv, Modifier.devRef("1.5.18", "Skin care: the last evening used")) }
        if (wheel.restBefore.isNotEmpty()) WheelRestLine(wheel.restBefore, wheel.missedBefore, onRecord, Modifier.devRef("1.5.18.1", "Skin care: rest before"), Modifier.devRef("1.5.29.2", "Skin care: missed, before"), today)
        wheel.day?.let { dayRow(it) } ?: noPlan()
        if (wheel.restAfter.isNotEmpty()) WheelRestLine(wheel.restAfter, wheel.missedAfter, onRecord, Modifier.devRef("1.5.19.1", "Skin care: rest after"), Modifier.devRef("1.5.29.3", "Skin care: missed, after"), today)
        wheel.after?.let { WheelSideRow(it, kindOf(it), today, uv, showUv, Modifier.devRef("1.5.19", "Skin care: the next evening")) }
    }
}
