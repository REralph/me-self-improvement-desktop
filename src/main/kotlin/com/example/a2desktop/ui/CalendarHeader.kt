package com.example.a2desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val clockFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

/** The sizes the date line is tried at, biggest first: it is made smaller rather than ever break on to a second row. */
private val HEADER_SIZES_SP = listOf(24, 22, 20, 18, 16)

/** The room between the year and the time on the date line, in dp. */
private const val HEADER_CLOCK_GAP_DP = 16

/** [title] with the month's number in brackets drawn very small. */
internal fun smallMonthNumber(title: String): AnnotatedString = buildAnnotatedString {
    val open = title.indexOf('(')
    val close = title.indexOf(')')
    if (open < 0 || close < open) {
        append(title)
    } else {
        append(title.substring(0, open))
        withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)) { append(title.substring(open, close + 1)) }
        append(title.substring(close + 1))
    }
}

/**
 * The Calendar's header (PC1.1, 2026-12-13: stretched from the window's left edge to the line beside the right column, over the left column and the month grid): the date in white neon — "Monday 14th December(12)  2026",
 * see [calendarTitle] — with the time and its seconds on the same row, then the Year and Life buttons (Life was a tab of the top bar until 2026-12-14). The date is the picked day's (2026-12-16, [headerTitle]; it took
 * over from the day header of the left column, PC1.19, and its Today button). Pressing it goes to today.
 */
@Composable
internal fun CalendarHeader(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    clock: () -> ZonedDateTime,
    onToday: () -> Unit,
    onYear: () -> Unit,
    onLife: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentClock by rememberUpdatedState(clock)
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = currentClock()
            delay(1_000L - now.nano / 1_000_000L + 10L)
        }
    }
    val words = MaterialTheme.typography.headlineSmall.copy(shadow = HeaderNeonShadow, color = Color.White, fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val date = smallMonthNumber(headerTitle(month, today, selected))
    val time = clockFmt.format(now)
    val title = @Composable { size: Int ->
        val sized = words.copy(fontSize = size.sp, lineHeight = (size + 8).sp)
        Row(
            modifier = Modifier
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Go to today", onClick = onToday),
        ) {
            Text(date, style = sized, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().devRef("1.1.4", "Header date"))
            Spacer(Modifier.width(HEADER_CLOCK_GAP_DP.dp))
            Text(time, style = sized.copy(fontWeight = FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().devRef("1.1.3", "Header clock"))
        }
    }
    val buttons = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Year", modifier = Modifier.devRef("1.1.1", "Year button"), onClick = onYear)
            Spacer(Modifier.width(10.dp))
            GlassButton("Life", modifier = Modifier.devRef("1.1.5", "Life button"), onClick = onLife)
            Spacer(Modifier.width(12.dp))
        }
    }
    // Side by side while both fit; in a narrow window the buttons go under the date instead of squeezing it.
    SubcomposeLayout(modifier = modifier.fillMaxWidth().devRef("1.1", "Page header")) { constraints ->
        val maxWidth = constraints.maxWidth
        val controls = subcompose("buttons", buttons).first().measure(Constraints())
        // The biggest size the whole line fits in (the time measured with its widest digits, so it never changes size as the seconds go by).
        val clockGap = HEADER_CLOCK_GAP_DP.dp.roundToPx()
        val gap = HEADER_GAP_DP.dp.roundToPx()
        fun fits(candidate: Int, room: Int): Boolean {
            val sized = words.copy(fontSize = candidate.sp)
            return measurer.measure(date, sized, softWrap = false, maxLines = 1).size.width + clockGap + measurer.measure("00:00:00", sized, softWrap = false, maxLines = 1).size.width <= room
        }
        // Smaller writing before a second row: the line beside the buttons at any size is better than the buttons under it.
        val size = HEADER_SIZES_SP.firstOrNull { fits(it, maxWidth - controls.width - gap) } ?: HEADER_SIZES_SP.firstOrNull { fits(it, maxWidth) } ?: HEADER_SIZES_SP.last()
        val heading = subcompose("title") { title(size) }.first().measure(Constraints(maxWidth = maxWidth))
        val beside = headerFitsBeside(heading.width, controls.width, gap, maxWidth)
        val under = if (beside) 0 else heading.height + 4.dp.roundToPx()
        val height = if (beside) maxOf(heading.height, controls.height) else under + controls.height
        layout(maxWidth, height) {
            heading.placeRelative(0, if (beside) (height - heading.height) / 2 else 0)
            controls.placeRelative(if (beside) maxWidth - controls.width else 0, if (beside) (height - controls.height) / 2 else under)
        }
    }
}
