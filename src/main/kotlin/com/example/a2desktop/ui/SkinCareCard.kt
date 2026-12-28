package com.example.a2desktop.ui

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.drawText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2desktop.data.CardPrefsStore
import com.example.a2desktop.data.CustomSupplementStore
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.data.VitaminStore
import com.example.a2desktop.diag.AppLog
import com.example.a2desktop.logic.DayRoutine
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.Product
import com.example.a2desktop.logic.SKIN_WEIGHT
import com.example.a2desktop.logic.UvBasis
import com.example.a2desktop.logic.UvLookup
import com.example.a2desktop.logic.UvReading
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.logic.availableKinds
import com.example.a2desktop.logic.eveningProducts
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.YearMonth
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM")

/** The day on a row of the card: "Wed 9". */
internal val skinRowDayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d")
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

/** The width of the day column of the rows: "Wed 30" on one line (the month is in the date above the column), leaving the rest of the line to the product's name. */
internal const val SKIN_DATE_COLUMN_DP = 50

/** How far in from the card's left the rows of the opened list start. */
internal const val SKIN_LIST_START_DP = 6

/** "Rest" is a shade quieter than a product's name (2026-12-23: "not that faded … 75%"). */
internal const val SKIN_REST_ALPHA = 0.75f

private val otherMonthFmt = DateTimeFormatter.ofPattern("d MMM")

/** What a row of the card calls its day: "Today", else "Wed 23" — or "30 Nov" when [month] is given and the day is in another one. */
internal fun skinDayName(date: LocalDate, today: LocalDate, month: YearMonth? = null): String = when {
    date == today -> "Today"
    month != null && YearMonth.from(date) != month -> date.format(otherMonthFmt)
    else -> date.format(skinRowDayFmt)
}

/** The day column of a row: [skinDayName], with a thin line of white neon under "Today" (2026-12-23). */
@Composable
internal fun SkinDate(date: LocalDate, today: LocalDate, style: TextStyle, month: YearMonth? = null) {
    val now = date == today
    Box(modifier = Modifier.width(SKIN_DATE_COLUMN_DP.dp)) {
        Text(
            skinDayName(date, today, month),
            style = style,
            fontWeight = if (now) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = if (now) Modifier.neonUnderline(thickness = NEON_WORD_LINE_THICKNESS).padding(bottom = 1.dp) else Modifier,
        )
    }
}

/** How far one notch of the mouse wheel over the slider moves the earlier evenings, in rows. */
private const val SKIN_WHEEL_ROWS_PER_NOTCH = 2

/** The ✓ of a rest evening that has come, fainter than one that is waiting to be ticked (see [RestTick]). */
private val REST_IDLE_TICK = Color.White.copy(alpha = 0.18f)

/** The soft red of the "!" beside an evening that was missed, and how big it is ([MissedMark]). */
private val MissedRed = Color(0xFFFF7A6B)
private const val MISSED_MARK_DP = 14

/** The least room the points tag ("+30") keeps between the name and the buttons. */
private const val SKIN_POINTS_SLOT_DP = 26

/** The gaps and the "!" of the day's row, so the room left for the name can be worked out. */
private const val SKIN_NAME_GAP_DP = 6
private const val SKIN_INFO_DP = 14
private const val SKIN_TICK_GAP_DP = 2

/** The colours of the evening markers on the Calendar and on the Skin care page. */
internal val GlycolicColor = Color(0xFFEF8FA8)
internal val TonerColor = Color(0xFFB993F5)
internal val CalmColor = Color(0xFF63C7C1)
internal val BrightenColor = Color(0xFFF2B866)
internal val BothColor = Color(0xFFA3C77B)
internal val ArbutinColor = Color(0xFF7FB2F0)
internal val RestColor = Color(0xFF9AA0B4)

internal fun EveningKind.color(): Color = when (this) {
    EveningKind.GLYCOLIC -> GlycolicColor
    EveningKind.TONER -> TonerColor
    EveningKind.CALM -> CalmColor
    EveningKind.BRIGHTEN -> BrightenColor
    EveningKind.BOTH -> BothColor
    EveningKind.REST -> RestColor
    EveningKind.ARBUTIN -> ArbutinColor
}

/** A short code: G(lycolic treatment), T(oner), N(iacinamide), A(lpha arbutin), C (Vitamin C), NC (niacinamide with Vitamin C), R(est). */
internal fun EveningKind.letter(): String = when (this) {
    EveningKind.GLYCOLIC -> "G"
    EveningKind.TONER -> "T"
    EveningKind.CALM -> "N"
    EveningKind.BRIGHTEN -> "C"
    EveningKind.BOTH -> "NC"
    EveningKind.REST -> "R"
    EveningKind.ARBUTIN -> "A"
}

/** What an evening's row says: the products in order, or that nothing active goes on. */
internal fun eveningText(kind: EveningKind): String =
    if (kind == EveningKind.REST) "Rest night — nothing active" else eveningProducts(kind).joinToString(" · ") { it.short }

private fun List<Product>.short() = joinToString(" · ") { it.short }

/** The room [EveningChip]'s letter takes across, in dp. */
internal fun eveningChipWidth(kind: EveningKind, small: Boolean = false): Int = (if (small) 13 else 16).let { side -> if (kind == EveningKind.BOTH) side * 3 / 2 else side }

/**
 * A short code that says which product an evening is, written as a neon letter in the product's colour with nothing behind it (2026-12-21: "let's get rid of the background and give the letter a neon colour") —
 * on the Calendar's days, in the lists and in the legend.
 */
@Composable
internal fun EveningChip(kind: EveningKind, modifier: Modifier = Modifier, strength: Float = 1f, small: Boolean = false) {
    // [small]: the letter of an evening already gone on the Skin care card.
    val both = kind == EveningKind.BOTH
    val ink = kind.color()
    val glow = with(LocalDensity.current) { 1.dp.toPx() }
    val written = LocalTextStyle.current.copy(
        fontSize = if (small) (if (both) 10.sp else 11.sp) else if (both) 12.sp else 14.sp,
        lineHeight = if (small) 13.sp else 16.sp,
        fontWeight = FontWeight.ExtraBold,
    )
    // Like a neon tube: a wide soft halo painted behind (paint only, so there is still one letter on the page), then the bright letter with a tight glow of its own.
    val halo = rememberTextMeasurer().measure(kind.letter(), written.copy(color = ink.copy(alpha = strength), shadow = Shadow(ink.copy(alpha = strength), blurRadius = 16f * glow)), softWrap = false, maxLines = 1)
    Box(
        modifier = modifier
            .size(eveningChipWidth(kind, small).dp, (if (small) 13 else 16).dp)
            .drawBehind { drawText(halo, topLeft = Offset((size.width - halo.size.width) / 2f, (size.height - halo.size.height) / 2f)) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            kind.letter(),
            style = written.copy(color = lerp(ink, Color.White, 0.2f).copy(alpha = strength.coerceAtLeast(0.6f)), shadow = Shadow(ink.copy(alpha = strength), blurRadius = 6f * glow)),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** How many nights past today the Kindle page's plan reaches (the Calendar's card works its own out for the wheel: see [SKIN_WHEEL_AHEAD]). */
internal const val SKIN_DAYS_AHEAD = 2

/**
 * The Calendar's Skin care card: a small wheel round the day selected on the Calendar (2026-12-13; SkinWheel.kt) — the last evening with something on above it, then the day's own, then the next one below,
 * with the thinnest "rest" lines where rest evenings lie between. It turns to the day picked. Nothing on it is faded (2026-12-23). The day's own row is where the routine is confirmed: a night with something to do has a
 * round tick from the past to tonight (a night still to come has a faint one that can't be pressed); tick it once you've done it, tap a ticked night to take the tick back. A night with no tick was not done, and the plan
 * moves on without it (see [planRoutine]): tonight shows faded on the Calendar until it is ticked, and one that passes unticked reads "Rest" with a slightly red "!" ([MissedMark]), which says what was meant to go on and
 * records it, while the nights after it are planned without it. Pick another day (its date is at the top of the column, PC1.19) to tick it late. Each evening's UV stands straight after its date (2026-12-21), and the
 * present day reads "Today" ([SkinDate]). The slider down the left (2026-12-22), the mouse wheel while the pointer is on the slider (2026-12-23; anywhere else the wheel is the column's) and the clock button beside the
 * gear go back to the earlier evenings INSIDE the small box, which keeps its size (2026-12-24). The title opens the card: ONE list, every date once and in the same columns (2026-12-23, "not split in two"; SkinList in
 * SkinHistory.kt), with the coming week, and the slider scrolls that too without resizing it.
 * A rest evening that has come has a faint tick too, which asks what was used ([RestTick]). The Skin care page (left menu)
 * keeps the long version with the reasons, the weather and the notes. The record is kept on the phone — see [SkinCareStore].
 */
@Composable
fun SkinCareCard(
    skin: SkinCareStore,
    work: WorkSchedule,
    uv: UvLookup,
    today: LocalDate,
    selected: LocalDate,
    // How the card is shown (full size always, or minimised with an arrow) — chosen in the settings window (the ⚙ here or on the Supplements card).
    prefs: CardPrefsStore = remember { CardPrefsStore(null, cardsStartExpanded()) },
    // What the settings window's Supplements part works on (the same stores the Supplements card uses).
    vitamins: VitaminStore = remember { VitaminStore() },
    mine: CustomSupplementStore = remember { CustomSupplementStore() },
) {
    val log = skin.log
    val confirmFrom = skin.confirmFrom
    // The plan reaches [SKIN_WHEEL_AHEAD] nights past the day selected, which may be far ahead of today (as far as the month grid's own plan, [GRID_PLAN_DAYS], at the most).
    val ahead = (ChronoUnit.DAYS.between(today, selected).toInt() + SKIN_WHEEL_AHEAD).coerceIn(SKIN_WHEEL_AHEAD, GRID_PLAN_DAYS)
    val routine = remember(today, ahead, skin.startedOn, confirmFrom, log, skin.retired, work, uv) {
        skin.plan(today, ahead, work, uv)
    }
    var settings by remember { mutableStateOf(false) }
    // Whether the coming evenings are dropped down (a press on the title).
    var more by remember { mutableStateOf(false) }
    // Whether the card has been taken back to the earlier evenings (the slider, the wheel on it, or the clock button).
    var history by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<EveningKind?>(null) }
    val earlier = remember(routine, log, selected, today) { skinHistory(routine, log, selected, today) }
    val coming = remember(routine, log, selected, today, more) { if (more) skinComing(routine, log, selected, today) else emptyList() }
    // Going back through the days never changes the card's size (2026-12-24, "be able to scroll when it is small"): shut, the list of them stands in the wheel's place at the wheel's height; opened by the title it is a
    // window of one size. [above]: how many earlier rows stand over the day picked while the list is on the newest; [maxFirst]: its top row then.
    val above = if (more) skinSinceLastUsed(earlier).size else SKIN_SMALL_ROWS - 1
    val maxFirst = (earlier.size - above).coerceAtLeast(0)
    val rows = if (more) above + (if (history && earlier.isEmpty()) 1 else 0) + 1 + coming.size else SKIN_SMALL_ROWS
    val density = LocalDensity.current
    var shutPx by remember { mutableIntStateOf(0) } // how tall the shut wheel is
    val rowDp = with(density) { (shutPx / SKIN_SMALL_ROWS).toDp() }.let { shared -> if (more || shared < SKIN_HISTORY_ROW_DP.dp) SKIN_HISTORY_ROW_DP.dp else shared }
    val rowPx = with(density) { rowDp.toPx() }
    val historyList = rememberLazyListState(initialFirstVisibleItemIndex = maxFirst)
    val showUv = uvKnown(uv, today) || ((history || more) && (earlier + coming).any { uvFigure(uv.on(it.date)) != null })

    // Where the slider's button sits.
    val sliderAt by remember(maxFirst, rowPx) { derivedStateOf { skinSliderAt(history, historyList.firstVisibleItemIndex + historyList.firstVisibleItemScrollOffset / rowPx, maxFirst) } }
    // Another day picked (or a new day begun): back to the newest evenings.
    LaunchedEffect(earlier.lastOrNull()?.date) { historyList.requestScrollToItem(maxFirst) }

    fun showEarlier(open: Boolean) {
        // The shut card turns into the list on the newest evenings; the opened one, a list already, goes back to the five before the day. Putting them away: the newest again.
        if (open != history) historyList.requestScrollToItem(if (open && more) (earlier.size - SKIN_HISTORY_VISIBLE).coerceIn(0, maxFirst) else maxFirst)
        history = open
        if (open) AppLog.info("action", "skin care: the earlier evenings shown")
    }

    // The mouse wheel while the pointer is on the slider, and only there (2026-12-23, "only … when I'm hovering over the slider … don't make it scroll when I'm scrolling above the skincare"): up goes back through the
    // evenings (shut, the first notch turns the card into the list of them), down comes forward again and, at the newest, puts them away. With nothing gone back to, a turn downwards is left to the column.
    fun wheel(notches: Float): Boolean {
        when {
            !history && notches >= 0f -> return false
            !history && !more -> showEarlier(true)
            history && notches > 0f && !historyList.canScrollForward -> showEarlier(false)
            else -> {
                if (!history) {
                    history = true
                    AppLog.info("action", "skin care: the earlier evenings shown")
                }
                // Moved directly: the list takes no scrolling of its own.
                historyList.dispatchRawDelta(notches * rowPx * SKIN_WHEEL_ROWS_PER_NOTCH)
            }
        }
        return true
    }

    // The slider: at the bottom the earlier evenings are away; anywhere above, they are open and that far back.
    fun slideTo(value: Float) {
        if (value < SKIN_SLIDER_OPEN / 2f) {
            if (history) showEarlier(false)
        } else {
            if (!history) showEarlier(true)
            historyList.requestScrollToItem(skinSliderRow(value, maxFirst))
        }
    }

    OpenSection(modifier = Modifier.fillMaxWidth().devRef("1.5", "Skin care card"), sidePadding = 0.dp, verticalPadding = LEFT_CARD_PADDING_DP.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        more = !more
                        history = false
                        if (more) {
                            historyList.requestScrollToItem((earlier.size - skinSinceLastUsed(earlier).size).coerceAtLeast(0))
                            AppLog.info("action", "skin care: the coming evenings shown")
                        }
                    }
                    .semantics { role = Role.Button; contentDescription = if (more) "Hide the coming evenings" else "Show the coming evenings" }
                    .devRef("1.5.20", "Skin care title: the coming evenings"),
            ) {
                SectionTitle("Skin care")
                Text(if (more) "▴" else "▾", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            }
            Spacer(Modifier.weight(1f))
            SkinHistoryButton(open = history, modifier = Modifier.devRef("1.5.23", "Skin care: earlier evenings button")) { showEarlier(!history) }
            Spacer(Modifier.width(6.dp))
            SkinSettingsButton { settings = true }
        }
        // The evenings, with the slider down their left side once there are earlier ones to go back to (2026-12-22).
        val slider = earlier.isNotEmpty()
        val indent = if (slider) SKIN_SLIDER_ROOM_DP.dp else 0.dp // the slider stands wholly inside the card: beside it, half of it could not be hit
        // Shut and gone back, the list stands where the wheel was and is no shorter, so nothing under the card moves.
        val least = maxOf(if (slider) SKIN_SLIDER_DP.dp else 0.dp, if (history && !more) with(density) { shutPx.toDp() } else 0.dp)
        Box(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(start = indent).heightIn(min = least).onSizeChanged { if (!history && !more) shutPx = it.height }) {
        val noPlan: @Composable () -> Unit = {
            Text(
                "No skin-care plan for this day",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp).devRef("1.5.17", "Skin care: no plan for this day"),
            )
        }
        if (history || more) {
            // One list (2026-12-23, "it's split in two halves … it should have just one date"): the earlier evenings, the day picked, then the ones after it.
            SkinList(earlier, coming, rows, rowDp, history, more, selected, skin, uv, showUv, historyList, if (more) Modifier.padding(top = 4.dp, bottom = 2.dp) else Modifier) {
                val day = routine.firstOrNull { it.date == selected }
                if (day == null) noPlan() else ScheduleRow(day, skin, today, uv, showUv, onInfo = { kind -> info = kind }, inList = true)
            }
        } else {
            TurningWheel(selected) { day ->
                val kindOf = { routineDay: DayRoutine -> log.usedOn(routineDay.date) ?: routineDay.eveningKind }
                SkinWheelColumn(
                    wheel = skinWheel(routine, day) { kindOf(it) != EveningKind.REST && !it.missed },
                    kindOf = kindOf,
                    today = today,
                    uv = uv,
                    showUv = showUv,
                    onRecord = { skin.setUsed(it.date, it.planned) },
                    dayRow = { ScheduleRow(it, skin, today, uv, showUv, onInfo = { kind -> info = kind }) },
                    noPlan = noPlan,
                )
            }
        }
        }
        // The slider runs the whole height of the evenings beside it, however many rows they are.
        if (slider) Box(Modifier.matchParentSize()) {
            SkinSlider(sliderAt, onSlide = ::slideTo, onClick = { showEarlier(!history) }, modifier = Modifier.fillMaxHeight().mouseWheel(::wheel).devRef("1.5.28", "Skin care slider: earlier evenings"))
        }
        }
        skin.problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
    }

    CardSettings(open = settings, startTab = CardSettingsTab.SKIN_CARE, prefs = prefs, vitamins = vitamins, mine = mine, skin = skin, today = today, onClose = { settings = false })
    info?.let { SkinInfoDialog(it, skin, onClose = { info = null }) }
}

/**
 * The evening of the day picked, the middle of the wheel, in one line and in this order (2026-12-21): its day ("Wed 9", tonight's in bold), that day's UV, the neon letter and name of what goes on (or a quiet "Rest"),
 * the "!" straight after the name, what it is worth half-way along to the buttons, then the pencil (another product: [EveningChoices]) close against the tick. Its Reference mode numbers are those of the middle row of
 * the card as it was (the ".2" ones). [inList]: it is the day picked in the opened list, lined up with the other rows and kept to their height, so its name stays on one line.
 */
@Composable
private fun ScheduleRow(day: DayRoutine, skin: SkinCareStore, today: LocalDate, uv: UvLookup, showUv: Boolean, onInfo: (EveningKind) -> Unit, inList: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val log = skin.log
    val kind = log.usedOn(day.date) ?: day.eveningKind
    val rest = kind == EveningKind.REST
    val dropped = day.missed
    // An evening nobody ticked counts as a rest night (2026-11-29): it reads "Rest" like one, but its tick stays, so a forgotten evening can still be given late. A red "!" says it was missed (2026-12-23).
    val restLook = rest || dropped
    val done = log.doneOn(day.date)
    // Something to do, and not still to come: it can be ticked.
    val tickable = !rest && !day.date.isAfter(today)
    val text = MaterialTheme.typography.bodySmall
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(start = if (inList) SKIN_LIST_START_DP.dp else 0.dp)) {
        // What the name may take before it wraps: the line less everything else, so the points and the buttons always keep their places.
        val used = SKIN_DATE_COLUMN_DP + (if (showUv) SKIN_UV_SLOT_DP else 0) + eveningChipWidth(kind) + SKIN_NAME_GAP_DP + SKIN_INFO_DP + SKIN_POINTS_SLOT_DP + EDIT_BUTTON_DP + SKIN_TICK_GAP_DP + TICK_BUTTON_DP
        val nameRoom = (maxWidth - used.dp).coerceAtLeast(60.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            // No box behind it (2026-12-14: "let's remove the box and minimize the space up and down").
            modifier = Modifier.fillMaxWidth(),
        ) {
            SkinDate(day.date, today, text)
            if (showUv) UvSlot(uv.on(day.date), Modifier.devRef("1.5.26", "Skin care UV (the day's evening)"))
            if (restLook) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text("Rest", style = text, color = colors.onSurface.copy(alpha = SKIN_REST_ALPHA))
                    if (dropped) MissedMark(listOf(MissedEvening(day.date, day.eveningKind)), { skin.setUsed(it.date, it.planned) }, Modifier.padding(start = 6.dp).devRef("1.5.29", "Skin care: a missed evening"))
                }
            } else {
                EveningChip(kind)
                // The name shrinks a size at a time in a narrow column, so a long word ("glycolic") is not cut in two, and is only as wide as its longest line, so the "!" stands straight after it.
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val named = text.copy(fontWeight = FontWeight.SemiBold)
                val room = with(density) { nameRoom.roundToPx() }
                val lines = if (inList) 1 else Int.MAX_VALUE // a row of the list is one line high
                val size = listOf(named.fontSize, 11.sp, 10.sp).firstOrNull { candidate ->
                    (if (inList) listOf(kind.label) else kind.label.split(' ')).maxOf { measurer.measure(it, named.copy(fontSize = candidate), softWrap = false, maxLines = 1).size.width } <= room
                } ?: 9.sp
                val laid = measurer.measure(kind.label, named.copy(fontSize = size), overflow = TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = room))
                val wide = (0 until laid.lineCount).maxOf { laid.getLineRight(it) }.toInt() + 1
                Text(kind.label, style = named.copy(fontSize = size), color = colors.onSurface, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = SKIN_NAME_GAP_DP.dp).width(with(density) { wide.toDp() }).devRef("1.5.11.4", "Skin care name (the day's evening)"))
                InfoButton(
                    tip = "What ${kind.label} is and when it is used",
                    // No taller than the pencil, so a week of rows stays as short as it was.
                    modifier = Modifier.height(EDIT_BUTTON_DP.dp).devRef("1.5.11.2", "Skin care info (the day's evening)"),
                ) { onInfo(kind) }
                // What the evening is worth (its share of the day's 100): a small muted "+30", half-way between the name and the buttons.
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { PointsTag(SKIN_WEIGHT, Modifier.devRef("1.5.14.2", "Skin care points (the day's evening)")) }
            }
            var choosing by remember { mutableStateOf(false) }
            Box {
                EditButton(
                    tip = if (rest) "Change this evening — put a product on it" else "Change the product for this evening",
                    modifier = Modifier.devRef("1.5.7.2", "Skin care edit (the day's evening)"),
                ) { choosing = true }
                EveningChoices(
                    expanded = choosing,
                    date = day.date,
                    current = kind,
                    kinds = availableKinds(skin.retired),
                    chosen = day.date in log.chosenKinds,
                    onChoose = { skin.chooseEvening(day.date, it, today); choosing = false },
                    onClose = { choosing = false },
                )
            }
            Spacer(Modifier.width(SKIN_TICK_GAP_DP.dp))
            if (tickable) {
                NeonTick(
                    done = done,
                    presumed = false,
                    tip = when {
                        done -> "Done — tap to take the tick back"
                        day.date == today -> "Tap when you've done tonight's routine"
                        else -> "Not done — tap if you did it"
                    },
                    // Tonight 1.5.5, last night 1.5.6, the night before 1.5.6.2 and an older day picked on the Calendar 1.5.6.1 (the card's one tick is the day picked's).
                    modifier = when (day.date) {
                        today -> Modifier.devRef("1.5.5", "Skin care tick (tonight)")
                        today.minusDays(1) -> Modifier.devRef("1.5.6", "Skin care tick (last night)")
                        today.minusDays(2) -> Modifier.devRef("1.5.6.2", "Skin care tick (the night before last)")
                        else -> Modifier.devRef("1.5.6.1", "Skin care tick (an older day)")
                    },
                ) { skin.toggleEvening(day.date, day.eveningKind) }
            } else if (rest && !day.date.isAfter(today)) {
                RestTick(day.date, skin, Modifier.devRef("1.5.25", "Skin care tick (a rest evening: what did you use?)"))
            } else {
                LaterTick(day.date, Modifier.devRef("1.5.27", "Skin care tick (an evening still to come)"))
            }
        }
    }
}

/** The ✓ of an evening still to come (2026-12-21, "there should be a tick button as well on the right side"): it is there, faint, and says when it can be pressed. */
@Composable
private fun LaterTick(date: LocalDate, modifier: Modifier = Modifier) {
    var told by remember { mutableStateOf(false) }
    val words = "Not yet: tick it on ${date.format(dayFmt)}"
    Box {
        NeonTick(done = false, presumed = false, idle = REST_IDLE_TICK, tip = words, modifier = modifier) { told = true }
        DropdownMenu(expanded = told, onDismissRequest = { told = false }) {
            Text(words, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
    }
}

/**
 * The faint ✓ of a rest evening that has come: pressed, it asks what was used after all and records it. A rest night had nothing to press, so something used on one could not be ticked off and the plan offered it
 * again (2026-12-21, "even though I did glycolic acid yesterday, it's coming up today").
 */
@Composable
internal fun RestTick(date: LocalDate, skin: SkinCareStore, modifier: Modifier = Modifier, small: Boolean = false) {
    var asking by remember { mutableStateOf(false) }
    Box {
        NeonTick(done = false, presumed = false, small = small, idle = REST_IDLE_TICK, tip = "A rest night. Used something after all? Tap to say what", modifier = modifier) { asking = true }
        EveningChoices(
            expanded = asking,
            date = date,
            current = EveningKind.REST,
            chosen = false,
            onChoose = { kind -> kind?.let { skin.setUsed(date, it) }; asking = false },
            onClose = { asking = false },
            kinds = availableKinds(skin.retired).filter { it != EveningKind.REST },
            title = "What did you use on ${date.format(dayFmt)}?",
        )
    }
}

/** A missed evening: its day and what was meant to go on it. */
internal data class MissedEvening(val date: LocalDate, val planned: EveningKind)

/** Of [dates], the evenings that were missed, with what was meant to go on each. */
internal fun missedAmong(routine: List<DayRoutine>, dates: List<LocalDate>): List<MissedEvening> =
    routine.filter { it.missed && it.date in dates }.map { MissedEvening(it.date, it.eveningKind) }

/**
 * The slightly red "!" beside a "Rest" that is really a missed evening (2026-12-23: "put an exclamation mark beside the rest, slightly red … there'll be the item that was meant to be on it, and then I can click on it …
 * and reset it to what it should have been"): resting the pointer on it says what was meant to go on, a click lists it, and pressing it there records it as used that evening ([onRecord]), so it no longer reads
 * "Rest". One "!" can stand for several evenings (the wheel's thin "rest" line). Reference number PC1.5.29.
 */
@Composable
internal fun MissedMark(missed: List<MissedEvening>, onRecord: (MissedEvening) -> Unit, modifier: Modifier = Modifier) {
    var asking by remember { mutableStateOf(false) }
    val words = missed.joinToString("\n") { "Missed ${it.date.format(dayFmt)}: ${it.planned.label}" }
    Box {
        Tip(words) {
            Box(
                modifier = modifier
                    .size(MISSED_MARK_DP.dp)
                    .clip(CircleShape)
                    .background(MissedRed.copy(alpha = 0.22f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { asking = true }
                    .semantics { role = Role.Button; contentDescription = words },
                contentAlignment = Alignment.Center,
            ) { Text("!", fontSize = 11.sp, lineHeight = 11.sp, fontWeight = FontWeight.ExtraBold, color = MissedRed) }
        }
        DropdownMenu(expanded = asking, onDismissRequest = { asking = false }) {
            Text("Missed. Used it? Press it to put it back", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            missed.forEach { evening ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EveningChip(evening.planned)
                            Column(modifier = Modifier.padding(start = 10.dp)) {
                                Text(evening.planned.label, fontWeight = FontWeight.Bold)
                                Text("${evening.date.format(dayFmt)} · ${eveningText(evening.planned)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    onClick = { asking = false; onRecord(evening) },
                    modifier = Modifier.devRef("1.5.29.1", "Skin care: record a missed evening"),
                )
            }
        }
    }
}

/**
 * The drop-down list of what an evening can be: each product evening (the Findley treatment, the toner, niacinamide, Vitamin C, both
 * serums) and a rest night — the one it is now ticked ✓ — and, once a choice has been made, "Follow the plan" to take it back. Picking
 * one sets that evening and the plan works out the nights after it again at once ([SkinCareStore.setChosen]).
 */
@Composable
internal fun EveningChoices(
    expanded: Boolean,
    date: LocalDate,
    current: EveningKind,
    chosen: Boolean,
    onChoose: (EveningKind?) -> Unit,
    onClose: () -> Unit,
    kinds: List<EveningKind> = availableKinds(emptySet()),
    title: String = "Evening of " + date.format(dayFmt),
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onClose) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        kinds.forEach { kind ->
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EveningChip(kind)
                        Column(modifier = Modifier.padding(start = 10.dp)) {
                            Text(kind.label, fontWeight = if (kind == current) FontWeight.Bold else FontWeight.Normal)
                            Text(eveningText(kind), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (kind == current) Text("  ✓", fontWeight = FontWeight.Bold)
                    }
                },
                onClick = { onChoose(kind) },
                modifier = Modifier.devRef("1.5.8.${kind.ordinal + 1}", "Skin care choice (${kind.label})"),
            )
        }
        if (chosen) {
            DropdownMenuItem(
                text = { Text("Follow the plan again", color = MaterialTheme.colorScheme.primary) },
                onClick = { onChoose(null) },
                modifier = Modifier.devRef("1.5.8.0", "Skin care choice (follow the plan)"),
            )
        }
    }
}

/** "Work 12:30–21:00 · UV 2 · 14°C": the day's work and weather in plain words ("UV low (a guess)" until a town is set). */
internal fun infoLine(work: WorkSchedule, date: LocalDate, reading: UvReading, isPast: Boolean): String {
    val shift = work.shiftOn(date)
    val workText = when {
        shift != null -> "Work ${shift.start.format(timeFmt)}–${shift.end.format(timeFmt)}" + if (shift.endsNextDay) " (+1)" else ""
        work.isOff(date) -> "Day off"
        else -> "Work unknown"
    }
    val weather = when {
        reading.basis == UvBasis.FORECAST -> reading.short() + (reading.tempMaxC?.let { " · ${it.roundToInt()}°C" } ?: "")
        isPast -> "" // nothing is known about the weather on an old day
        else -> "${reading.short()} (a guess)"
    }
    return listOf(workText, weather).filter { it.isNotEmpty() }.joinToString("  ·  ")
}
