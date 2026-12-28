@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.a2desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.a2desktop.diag.AppLog
import com.example.a2desktop.logic.clockTimeText
import com.example.a2desktop.logic.isWholeClock
import com.example.a2desktop.logic.parseClock
import com.example.a2desktop.logic.typedClock
import java.time.LocalTime

// The time of day on the PC 👾 card (2026-12-14): typed straight over its own words, written like the date at the top of the Calendar — no box, no number pad, nothing drops down and nothing lights under it (until
// then a floating box and a pad of round keys dropped down under the card). Desktop only; the typing rules are in logic/ClockEntry.kt.

/**
 * How the time treats what is typed in it, as each key goes in (it works on the field's own text, so a burst of keys or a paste can't be applied to a stale copy): only
 * digits are kept and the colon goes in by itself ([typedClock]); when a whole time is there, one digit typed into it starts a new time instead of being lost
 * off the end; a whole time is left selected, so the next digit or a paste replaces it, and a part-typed one has the cursor at its end.
 */
private val ClockTyping = InputTransformation {
    val before = originalText.toString()
    val now = asCharSequence().toString()
    val typed = if (isWholeClock(before) && now.length == before.length + 1 && changes.changeCount == 1) {
        now.getOrNull(changes.getRange(0).min)?.takeIf { it.isDigit() }
    } else {
        null
    }
    val shown = typedClock(typed?.toString() ?: now)
    if (shown != now) replace(0, length, shown)
    if (isWholeClock(shown)) selection = TextRange(0, length) else placeCursorAtEnd()
}

/** What is typed but is not a time of day ("25:99") is written in this red. */
private val TimeWrong = Color(0xFFFF5252)

/**
 * "🕒 08:30", one of the card's words (PC1.14.16). Press it and the time itself becomes a place to type in (PC1.14.10), all of it selected, with a ✓ to its right (PC1.14.18). A whole time ("0830", "830") is used the
 * moment its last digit goes in; Enter or the ✓ finishes (a short "17" counts as 17:00); Esc puts back the time there was. [time] is the time in use, [onTime] is told each new one.
 */
@Composable
internal fun TimeWord(time: LocalTime, onTime: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf(false) }
    val words = neonWordStyle()
    if (!editing) {
        val shown = clockTimeText(time)
        Box(
            modifier = modifier
                .height(30.dp)
                .devRef("1.14.16", "Time button")
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    editing = true
                    AppLog.info("action", "day-off time opened")
                }
                .semantics { role = Role.Button; contentDescription = "The time of day to count to: $shown — press to type another" }
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) { Text("🕒 $shown", style = words, maxLines = 1, softWrap = false) }
        return
    }

    val timeInUse by rememberUpdatedState(time)
    val tellTime by rememberUpdatedState(onTime)
    val timeBefore = remember { time }
    val box = rememberTextFieldState(clockTimeText(time))
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    /** Uses what is there now, if it is a time, and goes back to the words. */
    fun finish() {
        if (!editing) return
        editing = false
        parseClock(box.text.toString())?.let { if (it != timeInUse) tellTime(it) }
        AppLog.info("action", "day-off time closed")
    }

    fun cancel() {
        editing = false
        if (timeBefore != timeInUse) tellTime(timeBefore)
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.requestFocus()
        box.edit { selectAll() }
    }
    // Whatever gets in — keys or a paste — a whole time that is a time of day and isn't the one in use is used at once.
    LaunchedEffect(Unit) {
        snapshotFlow { box.text.toString() }.collect { text ->
            if (isWholeClock(text)) parseClock(text)?.let { if (it != timeInUse) tellTime(it) }
        }
    }

    val shownText = box.text.toString()
    val wrong = isWholeClock(shownText) && parseClock(shownText) == null
    // The place to type is exactly as wide as the time it stands in for (and a little for the cursor), and the ✓ takes no room of its own: so the card's words never move when the time is pressed.
    val measurer = rememberTextMeasurer()
    val fieldWidth = with(LocalDensity.current) { measurer.measure("00:00", words, maxLines = 1, softWrap = false).size.width.toDp() } + 2.dp
    Row(modifier = modifier.height(30.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🕒 ", style = words, maxLines = 1, softWrap = false)
        BasicTextField(
            state = box,
            modifier = Modifier
                .width(fieldWidth)
                .focusRequester(focus)
                .onFocusChanged { state ->
                    if (focused && !state.isFocused) finish()
                    focused = state.isFocused
                }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        cancel()
                        true
                    } else {
                        false
                    }
                }
                .devRef("1.14.10", "Time box"),
            inputTransformation = ClockTyping,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = if (wrong) words.copy(color = TimeWrong) else words,
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler { finish() },
        )
        Box(Modifier.width(0.dp).wrapContentSize(Alignment.CenterStart, unbounded = true)) {
            Box(
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(24.dp)
                    .devRef("1.14.18", "Time done button")
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() }
                    .semantics { role = Role.Button; contentDescription = "Use this time" },
                contentAlignment = Alignment.Center,
            ) { Text("✓", style = words, maxLines = 1) }
        }
    }
}
