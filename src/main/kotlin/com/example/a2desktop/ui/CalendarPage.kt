package com.example.a2desktop.ui

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import com.example.a2desktop.data.CardPrefsStore
import com.example.a2desktop.data.ColumnWidthStore
import com.example.a2desktop.data.DEFAULT_LEFT_COLUMN_DP
import com.example.a2desktop.data.DEFAULT_RIGHT_COLUMN_DP
import com.example.a2desktop.data.LEFT_COLUMN_MIN_DP
import com.example.a2desktop.data.RIGHT_COLUMN_MIN_DP
import com.example.a2desktop.data.CustomSupplementStore
import com.example.a2desktop.data.DayOffTimerStore
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.data.VitaminStore
import com.example.a2desktop.data.VitalityStore
import com.example.a2desktop.data.WeatherStore
import com.example.a2desktop.diag.AppLog
import com.example.a2desktop.link.EditResult
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkCareCommand
import com.example.a2desktop.link.LINK_OP_HABIT_BREAK
import com.example.a2desktop.logic.BREAK_CHOICES
import com.example.a2desktop.logic.ScoredHabit
import com.example.a2desktop.logic.breakDaysOf
import com.example.a2desktop.logic.breakLeft
import com.example.a2desktop.logic.breakTag
import com.example.a2desktop.logic.canBreak
import com.example.a2desktop.logic.habitPointsOn
import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.followCareDay
import com.example.a2desktop.logic.LAST_NIGHT_STRENGTH
import com.example.a2desktop.logic.UvLookup
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.logic.DayVitaminMark
import com.example.a2desktop.logic.ZincPlan
import com.example.a2desktop.logic.Supplement
import com.example.a2desktop.logic.supplementState
import com.example.a2desktop.logic.SmartDate
import com.example.a2desktop.logic.UpcomingShow
import com.example.a2desktop.logic.doneAgo
import com.example.a2desktop.logic.canCountNext
import com.example.a2desktop.logic.liveDayOffTarget
import com.example.a2desktop.logic.dueLabel
import com.example.a2desktop.logic.nextDueDate
import com.example.a2desktop.logic.recurs
import com.example.a2desktop.logic.upcomingShow
import com.example.a2desktop.logic.vitaminMarksOn
import com.example.a2desktop.data.CalendarEmojiStore
import com.example.a2desktop.data.DayEmoji
import com.example.a2desktop.data.DayItem
import com.example.a2desktop.logic.emojiCounts
import com.example.a2desktop.logic.frequentEmojis
import com.example.a2desktop.logic.labelRepeats
import com.example.a2desktop.model.UpcomingItem
import com.example.a2desktop.model.UpcomingKind
import java.time.DayOfWeek
import androidx.compose.ui.graphics.Shadow
import java.time.Month
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import com.example.a2desktop.logic.CellPoints
import com.example.a2desktop.logic.DayVitality
import com.example.a2desktop.logic.automaticDayOff
import com.example.a2desktop.logic.cellPoints

private val dayTitleFmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy")
private val shortDateFmt = DateTimeFormatter.ofPattern("EEE d MMM")

/**
 * Calendar — the phone's pages 0.1 (Main Calendar), 0.3 (Calendar Information) and 0.14 (Upcoming)
 * on one wide screen, in three columns: on the left, scrolling together, the Journal card (its habits), the Supplements card and the Skin care card,
 * in the middle the month grid, and on the right the To do card and the Vitality card (the 👾 countdown card above them when it is showing),
 * instead of everything being stacked below the grid. (The Habits section, PC1.6, was taken off the screen on 2026-12-09; its number is retired.)
 * Each day cell also carries the phone's work times (from Fourth Better); the skin-care routine and the vitamins are
 * planned and kept on this PC only. What is planned but not yet ticked (the tick in the Skin care card) is drawn faded on its
 * day, and a day that goes unticked drops off.
 */
@Composable
fun CalendarPage(
    store: DesktopStore,
    link: LinkController? = null,
    skinCare: SkinCareStore = remember { SkinCareStore() },
    weather: WeatherStore = remember { WeatherStore() },
    vitamins: VitaminStore = remember { VitaminStore() },
    emojis: CalendarEmojiStore = remember { CalendarEmojiStore() },
    // The supplements added with the + button on the Supplements card (kept on this PC only). Memory-only unless the app passes the real one.
    supplements: CustomSupplementStore = remember { CustomSupplementStore() },
    // Which habits count as bad for the Vitality card (kept on this PC only). Memory-only unless the app passes the real one.
    vitality: VitalityStore = remember { VitalityStore() },
    // How the Supplements and Skin care cards are shown: full size always, or minimised with an arrow (chosen in their settings window). Memory-only unless the app passes the real one.
    cardPrefs: CardPrefsStore = remember { CardPrefsStore(null, cardsStartExpanded()) },
    // The 👾 countdown card at the top of the right-hand column, above Habits: its settings, the clock it reads, and whether it is showing (null = no card).
    dayOff: DayOffTimerStore? = null,
    dayOffClock: () -> ZonedDateTime = ::defaultDayOffClock,
    dayOffOpen: Boolean = false,
    // The flying 👾 (DayOffFlight.kt): kept by the app so the top bar's 👾 (PC0.11, which shows and hides the countdown card) can send it off from itself; a page shown on its own keeps its own.
    flight: DayOffFlightState = remember { DayOffFlightState() },
    // How wide the two side columns are (dragged by the grips on the lines, and kept). Memory-only unless the app passes the real one.
    columns: ColumnWidthStore = remember { ColumnWidthStore() },
    // The header's Life button (2026-12-14: Life moved off the top bar to beside Year).
    onLife: () -> Unit = {},
) {
    // The emoji already in use, most used first: those typed into the phone's titles and those picked here.
    val frequent = frequentEmojis(emojiCounts(store.events.map { it.title } + store.upcoming.map { it.title }), emojis.uses)
    // The days a workout was recorded (on the phone): when the amino acids are taken. (Read as the list changes: a phone sync fills the same list again.)
    val trainedDays by remember(store) { derivedStateOf { store.sessions.map { it.date }.toSet() } }
    // When zinc is scheduled: worked out from what has been ticked and unticked, so a dose said no to moves the rest. The supplements and the skin care go by the CARE day (2026-11-28): it begins at midnight (2026-12-21; it was 03:00
    // before, so the evening still going stayed the day before's), so the cards and what is ticked go on to the new day at 00:00.
    val careToday = store.careToday
    val zinc = remember(careToday, vitamins.settings, vitamins.marks, vitamins.trackedFrom, vitamins.tickFrom) { vitamins.zincPlan(careToday) }
    // The sun the skin-care plan goes by: the forecast for the user's town, else the seasonal estimate.
    val forecast = weather.forecast
    val uv = remember(forecast) { weather.uvLookup() }
    // The Vitality record (worked out again only when something it reads changes): the Vitality card is drawn from it and so is the number in each day's cell (what the day banked, and what it was short of).
    val vitalityRecord = rememberVitalityRecord(store, vitamins, supplements, vitality, zinc, trainedDays, skinCare, uv, emojis)
    var month by remember { mutableStateOf(YearMonth.from(store.today)) }
    // A request for the grid to scroll to a month (the arrows and Today); scrolling by hand moves `month` along instead (MonthGrid's onMonthShown).
    var jump by remember { mutableStateOf(MonthJump(month, 0)) }
    fun showMonth(target: YearMonth) {
        month = target
        jump = MonthJump(target, jump.nonce + 1)
    }
    var selected by remember { mutableStateOf(careToday) }
    // The day selected moves on by itself when the care day does (midnight), if it is the one that was selected: a day picked by hand stays.
    var lastCareToday by remember { mutableStateOf(careToday) }
    LaunchedEffect(careToday) {
        selected = followCareDay(selected, lastCareToday, careToday)
        lastCareToday = careToday
    }
    // The white light of the grid (DayLight.kt): on today while today is picked; pick another day and it flies to that day, which lights up with a white neon glow, while today keeps a little less of its own.
    // The day selected by itself (the care day) is no pick: the light stays on today (2026-12-21), so it is never brighter on the day just left, even if the care day lags (it did until 03:00 stopped being its start). A new day starts a new light, at rest.
    val lightDay = lightDayOf(selected, store.today, careToday, lastCareToday)
    val light = remember(store.today) { DayLightState() }
    var lightOn by remember(store.today) { mutableStateOf(lightDay) }
    LaunchedEffect(lightDay) {
        val from = lightOn
        lightOn = lightDay
        light.run(from, lightDay)
    }
    // Going to today brings its week into view as well as its month (MonthScroll.kt).
    var reveal by remember { mutableStateOf(DayReveal(careToday, 0)) }
    // The 👾 card's "Pick your own date" arms the month grid (2026-11-26): while this is true the next day pressed on the grid is the countdown's date, not just the day shown.
    var pickingDayOff by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(dayOffOpen) { if (!dayOffOpen) pickingDayOff = false }
    // The day the pointer is over while the calendar is armed: the countdown shows the time left to it (a preview) until the pointer leaves it.
    var hoverDate by remember { mutableStateOf<LocalDate?>(null) }
    // The day the countdown goes to — the one picked, else the next days off — while the 👾 card is showing: the 👾 lands on it and its cell glows green. When it changes because of the card (Automatic, or the card
    // opening) the grid scrolls to it, so it is plain where it is; a day pressed on the grid itself needs no scrolling (it is already in view).
    // A date that has already gone (2026-12-01: the ring stayed round the 30th long after it) has neither the ring nor the 👾: the card says "That time has passed" and the calendar goes back to plain.
    val dayOffTarget: LocalDate? = liveDayOffTarget(if (dayOffOpen && dayOff != null) dayOff.pickedDate ?: automaticDayOff(store.workSchedule, dayOffClock(), dayOff.time) else null, store.today)
    var targetFromGrid by remember { mutableStateOf(false) }
    // The first look (ME starting with the card already showing) leaves the grid on the month it opened on; only a change after that takes it to the day.
    var dayOffSeen by remember { mutableStateOf(false) }
    // The 👾 flies from the 👾 beside the Phone to the day (DayOffFlight.kt) each time the day changes after that first look; closing the card calls it back.
    androidx.compose.runtime.LaunchedEffect(dayOffTarget) {
        val target = dayOffTarget
        if (target != null && !targetFromGrid && dayOffSeen) showMonth(YearMonth.from(target))
        if (target == null) flight.stop() else if (dayOffSeen) flight.launch()
        targetFromGrid = false
        dayOffSeen = true
    }
    /** To today: its month and week in view and the day the cards are on picked (the care day, which begins at midnight). */
    fun goToToday() {
        showMonth(YearMonth.from(store.today))
        selected = careToday
        reveal = DayReveal(careToday, reveal.nonce + 1)
    }
    // The year shown on the Month Overview (the phone's 0.7), or null while the month grid is showing.
    var overviewYear by remember { mutableStateOf<Int?>(null) }

    val year = overviewYear
    if (year != null) {
        YearOverview(store, year, onYearChange = { overviewYear = it }, onBack = { overviewYear = null })
        return
    }

    // The page and, over it, the 👾 on its way from the top bar to the day (nothing in the overlay takes a touch).
    androidx.compose.runtime.CompositionLocalProvider(LocalDayOffFlight provides flight) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The side columns are as wide as the grips on the lines were left (kept), less in a window too narrow to leave the month grid its room (ColumnResize.kt).
            val total = maxWidth.value
            val (leftWidth, rightWidth) = fitColumns(total, columns.left, columns.right)
            val leftLine = PAGE_EDGE_DP + leftWidth + COLUMN_GAP_DP / 2
            val rightLine = PAGE_EDGE_DP + rightWidth + COLUMN_GAP_DP / 2
            var headerPx by remember { mutableIntStateOf(0) }
            val headerDp = with(LocalDensity.current) { headerPx.toDp() }
            // No boxes round the sections (2026-12-08): white neon lines divide them, as on the phone — one under the header, an upright one each side of the month grid, one between every two sections, and the month
            // lines run into the upright ones.
            Row(
                modifier = Modifier.fillMaxSize()
                    .drawBehind { drawColumnLines(leftLine.dp.toPx(), size.width - rightLine.dp.toPx(), leftTop = headerPx - NEON_DIVIDER_HEIGHT_DP.dp.toPx() / 2f) },
            ) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // The header runs over the left column and the grid (2026-12-13), with its long line under it.
                    Column(modifier = Modifier.fillMaxWidth().onSizeChanged { headerPx = it.height }) {
                        CalendarHeader(
                            month = month,
                            today = store.today,
                            selected = selected,
                            clock = dayOffClock,
                            // The date names the day picked; pressing it goes to today.
                            onToday = { goToToday() },
                            onYear = { overviewYear = month.year },
                            onLife = onLife,
                            modifier = Modifier.padding(start = (PAGE_EDGE_DP + 8).dp, top = 8.dp, bottom = 4.dp),
                        )
                        NeonDivider(fadeStart = true)
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // On the left, scrolling together: the To do list, the Record, the Skin care and the Supplements (in this order since 2026-12-13), each following the day picked, which the page header names.
                        Column(modifier = Modifier.width(leftLine.dp).fillMaxHeight().padding(bottom = 8.dp)) {
                            SectionColumn(modifier = Modifier.weight(1f).fillMaxWidth(), scrollbarEnd = (COLUMN_GAP_DP / 2).dp) {
                                SideSection(LEFT_CARD_INSET) { TodoCard(store, selected, link, emojis, frequent) }
                                NeonDivider(fadeStart = true)
                                SideSection(LEFT_CARD_INSET) { RecordCard(store, selected, link, vitality) }
                                NeonDivider(fadeStart = true)
                                SideSection(LEFT_CARD_INSET) { SkinCareCard(skinCare, store.workSchedule, uv, careToday, selected, prefs = cardPrefs, vitamins = vitamins, mine = supplements) }
                                NeonDivider(fadeStart = true)
                                SideSection(LEFT_CARD_INSET) { VitaminsCard(vitamins, careToday, selected, trainedDays, supplements, points = vitality.points, prefs = cardPrefs, skin = skinCare) }
                                NeonDivider(fadeStart = true)
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(start = (COLUMN_GAP_DP / 2).dp, end = (COLUMN_GAP_DP / 2).dp, top = 4.dp, bottom = 14.dp)) {
                            // The weekday names and the grid are one group: the names are just its header row.
                            Column(modifier = Modifier.fillMaxSize().devRef("1.2", "Month grid")) {
                                WeekdayRow()
                                // Room for the month's name, which sits in the line above the first row of a month.
                                Spacer(Modifier.height(WEEKDAY_GAP_DP.dp))
                                MonthGrid(store, month, jump, onMonthShown = { month = it },
                                    selected = selected, lightDay = lightDay, light = light, reveal = reveal,
                                    dayOffTarget = dayOffTarget,
                                    onHoverDay = { date, on -> if (on) hoverDate = date else if (hoverDate == date) hoverDate = null },
                                    onSelect = { date ->
                                        selected = date
                                        // Armed by the 👾 card: this day is the countdown's date (at the time already set) and the card's hours and minutes change at once. The calendar STAYS armed (2026-11-27: "every time I
                                        // pick, it should change the hours and minutes on top, instantly"), so the next day pressed is the new date, and the next, until Automatic or the Pick button is pressed or the card is
                                        // closed. A day that has gone can't be counted to: it is only looked at, and the arming stays.
                                        if (pickingDayOff && dayOff != null && !date.isBefore(store.today)) {
                                            // Only when the target really moves (pressing the day it already counts to changes nothing, so nothing would clear the flag again).
                                            if (date != dayOffTarget) targetFromGrid = true
                                            dayOff.pick(date, dayOff.time)
                                            AppLog.info("action", "day-off date picked")
                                        }
                                    },
                                    skin = skinCare, uv = uv, zinc = zinc, vitamins = vitamins, emojis = emojis, trainedDays = trainedDays, vitality = vitality, vitalityRecord = vitalityRecord, modifier = Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                }

                SectionColumn(modifier = Modifier.width(rightLine.dp).fillMaxHeight().padding(vertical = 8.dp), scrollbarEnd = PAGE_EDGE_DP.dp) {
                    // On the right: the 👾 countdown card at the very top (PC1.14, when showing; the 👾 in the top bar shows and hides it), then the Vitality card.
                    if (dayOffOpen && dayOff != null) {
                        SideSection(RIGHT_SECTION_INSET) { DayOffCard(store, dayOff, dayOffClock, picking = pickingDayOff, onPicking = { pickingDayOff = it }, previewDate = hoverDate) }
                        NeonDivider(fadeEnd = true)
                    }
                    // The Vitality card (2026-11-25): the companion emoji and the 60-day record of vitamins taken and missed, hurt by bad habits and charged by the gym. A square shows that day.
                    SideSection(RIGHT_SECTION_INSET) {
                        VitalityCard(
                            store, vitamins, supplements, vitality, zinc, trainedDays, selected, onPick = { day -> selected = day; showMonth(YearMonth.from(day)) }, skin = skinCare, uv = uv, emojis = emojis,
                            phoneDataAgeDays = link?.lastSyncedMillis?.let { (System.currentTimeMillis() - it) / 86_400_000L }, sharedRecord = vitalityRecord,
                        )
                    }
                    NeonDivider(fadeEnd = true)
                }
            }
            // The grips at the top of the two upright lines, just under the header: about 2 cm of each line can be dragged to make a column wider or narrower (PC1.20, PC1.21).
            ColumnHandle(
                onStart = { columns.resize(leftDp = leftWidth, rightDp = rightWidth) },
                onDrag = { moved -> columns.resize(leftDp = minOf(columns.left + moved, maxOf(LEFT_COLUMN_MIN_DP.toFloat(), widestColumn(total, columns.right)))) },
                onDone = columns::save,
                modifier = Modifier.offset(x = (leftLine - RESIZE_HANDLE_WIDTH_DP / 2f).dp, y = headerDp).devRef("1.20", "Left column resize grip"),
            )
            ColumnHandle(
                onStart = { columns.resize(leftDp = leftWidth, rightDp = rightWidth) },
                onDrag = { moved -> columns.resize(rightDp = minOf(columns.right - moved, maxOf(RIGHT_COLUMN_MIN_DP.toFloat(), widestColumn(total, columns.left)))) },
                onDone = columns::save,
                modifier = Modifier.offset(x = (total - rightLine - RESIZE_HANDLE_WIDTH_DP / 2f).dp, y = headerDp).devRef("1.21", "Right column resize grip"),
            )
            DayOffFlight(flight, glow = DayOffPurple, ref = Modifier.devRef("1.2.3", "Flying day off marker"))
        }
    }
}

/** The room between the weekday names and the month grid, in dp: the month's name sits in the line above a month's first row. */
internal const val WEEKDAY_GAP_DP = 12

/**
 * The width of the column on the left of the Calendar (the Supplements and Skin care cards): as narrow as lets every row in them break
 * only between words ("Niacinamide" splits in the middle at 280), so the month grid gets the rest — it was 360.
 */
internal const val LEFT_COLUMN_DP = DEFAULT_LEFT_COLUMN_DP

/** The width of the column on the right (To do and Vitality), the room at the window's edges and between the columns, and the room each side column keeps for its scrollbar. */
internal const val RIGHT_COLUMN_DP = DEFAULT_RIGHT_COLUMN_DP
internal const val PAGE_EDGE_DP = 24
internal const val COLUMN_GAP_DP = 24
private const val SCROLLBAR_ROOM_DP = 12

/** Where the upright neon line beside a side column is: half way across the gap between it and the month grid — this far from the window's left edge for the left column, and from its right edge for the right one. */
internal const val LEFT_LINE_DP = PAGE_EDGE_DP + LEFT_COLUMN_DP + COLUMN_GAP_DP / 2
internal const val RIGHT_LINE_DP = PAGE_EDGE_DP + RIGHT_COLUMN_DP + COLUMN_GAP_DP / 2

/** The room a section keeps from the sides of its column (which reaches from the window's edge to the line), so the sections are where they always were. */
private val LEFT_SECTION_INSET = PaddingValues(start = PAGE_EDGE_DP.dp, end = (COLUMN_GAP_DP / 2 + SCROLLBAR_ROOM_DP).dp)

/** The left column's cards go almost to the window's edge and to the line, to save room (2026-12-14: "you're not using the complete edge"): only the scrollbar is kept clear. */
private val LEFT_CARD_INSET = PaddingValues(start = 8.dp, end = (COLUMN_GAP_DP / 2 + SCROLLBAR_ROOM_DP - 2).dp)

/** The room above and below what is in a left column card, in dp: close to the lines (2026-12-14: it was [OPEN_SECTION_PADDING_DP]). */
internal const val LEFT_CARD_PADDING_DP = 1
private val RIGHT_SECTION_INSET = PaddingValues(start = (COLUMN_GAP_DP / 2).dp, end = (PAGE_EDGE_DP + SCROLLBAR_ROOM_DP).dp)

@Composable
internal fun WeekdayRow() {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            Text(
                day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                // One line however narrow the column is: "MON" must never break into "MO" and "N".
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The month grid, as one long scrolling list of week rows (see MonthScroll.kt): the mouse wheel moves smoothly down (or up) through the months, and a white neon line is
 * drawn where each new month begins. It rests with [month]'s first week at the top, exactly as the grid always showed a month, and scrolls there again when [jump] asks (the
 * arrows and Today). [onMonthShown] is told which month is in view as the list moves (the title above shows it).
 */
@Composable
private fun MonthGrid(
    store: DesktopStore,
    month: YearMonth,
    jump: MonthJump,
    onMonthShown: (YearMonth) -> Unit,
    dayOffTarget: LocalDate?,
    onHoverDay: (LocalDate, Boolean) -> Unit,
    selected: LocalDate,
    // The day the light counts as picked (DayLight.kt, lightDayOf): today while the day selected is only the one the cards follow by themselves.
    lightDay: LocalDate,
    // The white light: how much of it each day's box has, the picked day's neon glow, and the glow that crosses the grid when it moves (DayLight.kt).
    light: DayLightState,
    // Going to today asks for that day's week to be on show.
    reveal: DayReveal,
    onSelect: (LocalDate) -> Unit,
    skin: SkinCareStore,
    uv: UvLookup,
    zinc: ZincPlan,
    vitamins: VitaminStore,
    emojis: CalendarEmojiStore,
    trainedDays: Set<LocalDate>,
    vitality: VitalityStore,
    vitalityRecord: List<DayVitality>,
    modifier: Modifier = Modifier,
) {
    // What each day's cell says about its points: the day's total (see CellPointsLabel).
    val cellPoints = remember(vitalityRecord) { vitalityRecord.associate { it.date to it.cellPoints() } }
    // Weeks start on Monday, like the phone: row 0 of the list is the first week of the grid, five years back.
    val anchor = remember(store.today.year) { gridAnchor(store.today) }
    val rowCount = remember(store.today.year) { gridWeeks(store.today) }
    // The evening's skin-care product for every day from today to the end of what the plan is worked out for (the grid goes further than that: later days just show no code).
    val log = skin.log
    // The routine from the day it began, as far ahead as [GRID_PLAN_DAYS] (a day nobody ticked counts as followed).
    val plan = remember(store.careToday, skin.startedOn, skin.confirmFrom, log, skin.retired, store.workSchedule, uv) {
        skin.plan(store.careToday, GRID_PLAN_DAYS, store.workSchedule, uv).associateBy { it.date }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = monthStartRow(anchor, month).coerceIn(0, rowCount - 1))
    // Scrolling to a month on request (the arrows, Today): a short way smoothly, a long way at once. While it runs the month in view isn't reported, so the title the button set stays.
    var jumping by remember { mutableStateOf(false) }
    LaunchedEffect(jump.nonce) {
        if (jump.nonce > 0) {
            jumping = true
            try {
                val target = monthStartRow(anchor, jump.month).coerceIn(0, rowCount - 1)
                if (kotlin.math.abs(target - listState.firstVisibleItemIndex) <= 8) listState.animateScrollToItem(target) else listState.scrollToItem(target)
            } finally {
                jumping = false
            }
        }
    }
    val reportMonth by rememberUpdatedState(onMonthShown)
    LaunchedEffect(listState, anchor) {
        snapshotFlow { monthShownAt(anchor, listState.firstVisibleItemIndex) }.collect { if (!jumping) reportMonth(it) }
    }
    // A day asked for (going to today): its week is brought into view only when it is not in view already, and only as far as it takes.
    var handledReveal by remember { mutableStateOf(reveal.nonce) }
    LaunchedEffect(reveal.nonce) {
        if (reveal.nonce != handledReveal) {
            handledReveal = reveal.nonce
            val top = topRowToReveal(gridRowOf(anchor, reveal.day).coerceIn(0, rowCount - 1), listState.firstVisibleItemIndex)
            if (top != null) {
                jumping = true
                try {
                    if (kotlin.math.abs(top - listState.firstVisibleItemIndex) <= 8) listState.animateScrollToItem(top) else listState.scrollToItem(top)
                } finally {
                    jumping = false
                }
                reportMonth(monthShownAt(anchor, listState.firstVisibleItemIndex))
            }
        }
    }
    val gap = 6.dp
    // Every ten to fifteen seconds today's cell grows a little, the two cells beside it give way and it shakes (see TodayPulse.kt), so today is easy to find.
    val pulse = rememberTodayPulse()
    // The months' names, in white neon, for the boxes in the month lines.
    val measurer = rememberTextMeasurer()
    val monthNames = remember(measurer) {
        val style = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, shadow = Shadow(color = NeonLineWhite, blurRadius = 9f))
        Month.entries.map { measurer.measure(it.getDisplayName(TextStyle.FULL, Locale.UK), style) }
    }
    val labelFill = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
    BoxWithConstraints(modifier = modifier.devRef("1.2.1", "Scrolling weeks")) {
        // Six rows fill the height, as the old grid's six rows did, so a month at rest looks exactly as it always did.
        val rowHeight = (maxHeight - gap * 5) / 6
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.fillMaxSize().drawWithContent {
                drawContent()
                // The white neon line where a month begins, over the rows (so the cells never cover half of it).
                val g = gap.toPx()
                val reach = (COLUMN_GAP_DP / 2).dp.toPx() // out to the upright lines either side of the grid
                // Kept inside the grid up and down (with just enough room above and below for the line, and the box with the month's name, between the first row and the weekday names and between the last row and
                // the edge): a month that begins in a row half scrolled out of view must not draw its line up over the title and the top bar.
                val overhang = g / 2f + MONTH_LABEL_HALF_DP.dp.toPx() + 1f
                clipRect(left = -reach, top = -overhang, right = size.width + reach, bottom = size.height + overhang) {
                    listState.layoutInfo.visibleItemsInfo.forEach { info ->
                        val monday = gridRowMonday(anchor, info.index)
                        firstOfMonthColumn(monday)?.let { column ->
                            drawMonthLine(column, info.offset.toFloat(), info.size.toFloat(), g, reach, monthNames[monday.plusDays(column.toLong()).monthValue - 1], labelFill)
                        }
                    }
                }
                // The light on its way from one day's box to another (DayLight.kt): between the middles of the two boxes, kept inside the grid.
                val moving = light.move
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                if (moving != null && first != null) {
                    val cellWidth = (size.width - 6 * g) / 7f
                    val pitch = first.size + g
                    fun middle(date: LocalDate) = Offset(
                        (date.dayOfWeek.value - 1) * (cellWidth + g) + cellWidth / 2f,
                        first.offset + (gridRowOf(anchor, date) - first.index) * pitch + first.size / 2f,
                    )
                    val from = middle(moving.from)
                    val to = middle(moving.to)
                    // A day far out of view has no box in sight to leave or come to: the light then just dims in the one and lights up in the other.
                    val room = pitch * 1.5f
                    if (from.y in -room..size.height + room && to.y in -room..size.height + room) {
                        clipRect { drawMovingLight(from, to, light.progress, minOf(cellWidth, first.size.toFloat()) * LIGHT_ORB_REACH) }
                    }
                }
            },
        ) {
        items(rowCount, key = { it }) { rowIndex ->
            val monday = gridRowMonday(anchor, rowIndex)
            // Which column of this week today is in (0 = Monday), or null if today is not in this week: the pulse needs it to find the two cells beside today's.
            val todayOffset = store.today.toEpochDay() - monday.toEpochDay()
            val todayColumn = if (todayOffset in 0..6) todayOffset.toInt() else null
            // The week with the selected day (and the one with today, which is lit all the time) is drawn above the others, so the box and the light in it are never covered by the row under it.
            val hasSelected = selected.toEpochDay() - monday.toEpochDay() in 0..6 || todayColumn != null
            Row(modifier = Modifier.fillMaxWidth().height(rowHeight).zIndex(if (hasSelected) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(7) { col ->
                    val date = monday.plusDays(col.toLong())
                    val habitColors = store.habits
                        .filter { it.linkedToCalendar && it.id in store.habitsOn(date) }
                        .map { it.color }
                    // The events and tasks of the day — the same list the Selected day card shows for it.
                    val items = emojis.itemsOn(date, store.events, store.upcoming, store.today, store.workSchedule)
                    // The light of the box by the light's own rules, and the fainter one the day just left keeps in the small hours (the stronger shows, and when it is the day just left's it trails off to the left).
                    val ownLight = light.strengthOf(date, store.today, lightDay)
                    val trail = if (date == store.lastNight) LAST_NIGHT_STRENGTH else 0f
                    DayCell(
                        date = date,
                        inMonth = true, // every day is a real day of its own month now; the neon line says where a month begins, so nothing is dimmed
                        isToday = date == store.today,
                        // How much of the white light this box has (DayLight.kt): today's, the day picked's, and — from midnight to 6 a.m. — the day just left keeps a fainter one of its own that trails off to the left.
                        light = maxOf(ownLight, trail),
                        trailing = trail > ownLight,
                        neon = light.neonOf(date, store.today, lightDay),
                        habitColors = habitColors,
                        // An event with no emoji is a small square marker; one with an emoji shows the emoji instead (below).
                        hasEvent = emojis.hasPlainEvent(items),
                        // What is on the day, as emoji: shaded until it is done, full colour once it is (see CalendarEmojiStore.itemsOn).
                        emojis = emojis.emojiMarks(items) + vitality.emojisOn(date), // + the bonus things done that day (the sauna, a massage), in full colour like a done event
                        // The supplements that are not every day: zinc and the amino acids (on days a workout was recorded) —
                        // solid when ticked, a little softer when only presumed, faded for a day to come, gone when said no to.
                        vitaminMarks = vitaminMarksOn(
                            date,
                            zinc,
                            supplementState(date, store.careToday, scheduled = !date.isAfter(store.careToday) && date in trainedDays, mark = vitamins.markOn(date, Supplement.AMINO_ACIDS), tickFrom = vitamins.tickFrom),
                        ),
                        // What the evening was or is: what was recorded, else the plan, faded until it is confirmed. A past day
                        // from after confirming began that wasn't confirmed has dropped off (nothing to show); one from before
                        // counts as followed. A rest night is left blank on purpose: nothing is put on, so there is nothing to mark.
                        evening = (log.usedOn(date) ?: plan[date]?.takeIf { !it.missed }?.eveningKind)?.takeIf { it != EveningKind.REST }?.let {
                            EveningMark(it, done = log.doneOn(date), assumed = date.isBefore(store.careToday) && !log.doneOn(date))
                        },
                        work = store.workSchedule.cellFor(date),
                        points = cellPoints[date],
                        onClick = { onSelect(date) },
                        dayOffMarker = date == dayOffTarget,
                        monthLine = monthLineEdges(date),
                        onHover = { on -> onHoverDay(date, on) },
                        modifier = Modifier.weight(1f).fillMaxHeight().todayPulse(pulse, pulseRole(col, todayColumn)),
                    )
                }
            }
        }
        }
    }
}

/** The skin-care product for a day's evening, and whether it has been done (solid) or is only planned (dimmer). */
private data class EveningMark(val kind: EveningKind, val done: Boolean, val assumed: Boolean = false)

private val cellTimeFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

/**
 * What a day's cell says about work: the first shift's times, or OFF on a day that has been read and has no shift, or nothing at all. The Calendar's
 * month grid and the 👾 card's calendar ([DayOffCalendar], the phone's file) show the same. ([CellWork] is in that file.)
 */
internal fun WorkSchedule.cellFor(date: LocalDate): CellWork? {
    val shift = shiftOn(date)
    return when {
        shift != null -> CellWork(start = shift.start.format(cellTimeFmt), end = shift.end.format(cellTimeFmt))
        isOff(date) -> CellWork(off = true)
        else -> null
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    // How much of the white light the box has, 0 to 1 (DayLight.kt): today's, the day picked's, the day just left in the small hours (2026-12-07; under half).
    light: Float,
    // How strong the white neon glow of a picked day is on this box, 0 to 1 (2026-12-16).
    neon: Float,
    // The day just left, in the small hours (2026-12-21): its light is the fainter kind that is strongest at the right-hand edge, next to today, and fades off to the left (SelectedDay.kt).
    trailing: Boolean,
    habitColors: List<Color>,
    hasEvent: Boolean,
    emojis: List<DayEmoji>,
    vitaminMarks: List<DayVitaminMark>,
    evening: EveningMark?,
    work: CellWork?,
    // What the day banked and what it was short of (null: no record, or a day still to come).
    points: CellPoints?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // The day the 👾 countdown goes to (2026-11-29): the 👾 lands in it, glowing purple, with a purple light inside the whole box (12-09; it was a green ring round it).
    dayOffMarker: Boolean = false,
    // Told when the pointer comes onto and leaves the cell (the countdown previews the day under the pointer while the calendar is armed).
    onHover: (Boolean) -> Unit = {},
    // Which edges of the cell face the white month line (see monthLineEdges): those sides of the cell are a little smaller.
    monthLine: MonthLineEdges = MonthLineEdges(),
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val hoverSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val reportHover by androidx.compose.runtime.rememberUpdatedState(onHover)
    androidx.compose.runtime.LaunchedEffect(hovered) { reportHover(hovered) }
    // A cell that scrolls out of the list while the pointer is on it never hears the pointer leave: it says so itself, so the countdown is not left previewing a day that is gone.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { reportHover(false) } }
    val fade = if (inMonth) 1f else 0.35f
    val numberSize = 24.dp
    val gap = 4.dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = LocalTextStyle.current // measure with the same font the Text will really use
    // The white light of a pressed day (2026-12-09: today has it all the time, the white neon line round its edge is gone): on today while today is picked; otherwise the day picked has it in full, with a white neon
    // glow, and today a little less of it. From midnight to 6 a.m. the day just left keeps a fainter one. The box rises with its light; its fill is the more white the more light it has.
    val lit = light > 0.001f
    val baseFill = if (work?.start != null) 0.08f else 0.04f
    val fillAlpha = baseFill + (SELECT_FILL_ALPHA - baseFill) * light
    BoxWithConstraints(
        modifier = modifier
            // The selected day RISES (2026-11-28): its box lifts and grows a very little (never more than a third of the 6 dp between the cells, so it touches neither the cell beside it nor the white month line) and a soft white light
            // comes up INSIDE it (2026-11-29; SelectedDay.kt, the phone's file) — first, so that everything on the cell goes up with it.
            // The cells beside the white month line give up a little room on the side that faces it, so the line has air on both sides (MONTH_LINE_MARGIN_DP, 2026-12-01).
            .padding(
                start = if (monthLine.start) MONTH_LINE_MARGIN_DP.dp else 0.dp, top = if (monthLine.top) MONTH_LINE_MARGIN_DP.dp else 0.dp,
                end = if (monthLine.end) MONTH_LINE_MARGIN_DP.dp else 0.dp, bottom = if (monthLine.bottom) MONTH_LINE_MARGIN_DP.dp else 0.dp,
            )
            .selectedDay(lit, corner = 14.dp, gap = 6.dp, fade = fade * light, neon = fade * neon, trailing = trailing)
            .clip(shape)
            // As on the phone, a day with a shift gets a faint extra tint.
            // (The day just left is whiter towards its right-hand side only, like its light.)
            .then(if (trailing) Modifier.background(Brush.horizontalGradient(listOf(Color.White.copy(alpha = baseFill), Color.White.copy(alpha = fillAlpha)))) else Modifier.background(Color.White.copy(alpha = fillAlpha))) // the lit fill was the lilac primaryContainer at 35%, with a lilac border: blue
            // The day the 👾 countdown goes to has a purple light inside its box.
            .dayOffGlow(dayOffMarker, 14.dp)
            // Two thin neon lines inside the cell, one near each side, in the colour of the habit(s) done that day (a quiet glow, not the shading the work days have).
            .habitNeon(habitColors, 14.dp, fade = fade)
            .hoverable(hoverSource)
            .clickable(onClick = onClick)
            .padding(7.dp),
    ) {
        // When the user works (from the phone): "start–end" on ONE line to the right of the day number, in the
        // biggest size that fits what is left of the cell's width (cells shrink with the window). Only when even
        // the smallest doesn't fit does it fall back to two short lines under the number.
        val times = work?.takeIf { it.start != null }?.let { w ->
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.primary.copy(alpha = fade), fontWeight = FontWeight.SemiBold)) { append(w.start.orEmpty()) }
                withStyle(SpanStyle(color = colors.onSurfaceVariant.copy(alpha = fade))) { append("–" + w.end.orEmpty()) }
            }
        }
        val room = maxWidth - numberSize - gap - 2.dp
        val oneLineSize = times?.let { text ->
            listOf(12.sp, 11.sp, 10.sp, 9.sp).firstOrNull { size ->
                with(density) { measurer.measure(text, baseStyle.copy(fontSize = size), softWrap = false, maxLines = 1).size.width.toDp() } <= room
            }
        }
        val offBeside = work?.off == true && with(density) {
            measurer.measure("OFF", baseStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1).size.width.toDp()
        } <= room
        Row(modifier = Modifier.align(Alignment.TopStart), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(numberSize).background(if (isToday) colors.primary else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    date.dayOfMonth.toString(),
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (isToday) colors.onPrimary else colors.onSurface.copy(alpha = fade),
                )
            }
            if (times != null && oneLineSize != null) {
                Spacer(Modifier.width(gap))
                Text(times, fontSize = oneLineSize, lineHeight = oneLineSize, maxLines = 1, softWrap = false)
            } else if (offBeside) {
                Spacer(Modifier.width(gap))
                Text("OFF", color = colors.onSurfaceVariant.copy(alpha = fade * 0.8f), fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        // Too narrow for one line beside the number: the old stacked layout under it.
        if (work?.start != null && oneLineSize == null) {
            Column(modifier = Modifier.align(Alignment.TopStart).padding(top = numberSize + 3.dp)) {
                Text(work.start, color = colors.primary.copy(alpha = fade), fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(work.end.orEmpty(), color = colors.onSurfaceVariant.copy(alpha = fade), fontSize = 11.sp, lineHeight = 13.sp)
            }
        } else if (work?.off == true && !offBeside) {
            Text(
                "OFF", color = colors.onSurfaceVariant.copy(alpha = fade * 0.8f), fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.TopStart).padding(top = numberSize + 3.dp),
            )
        }
        // Nothing in a cell may lie on anything else (2026-12-13: the fish of a "Water change" sat on the finish time, and the 👾 on the emoji): the number and the times take the top, the marks and the 👾 the bottom, and
        // the day's emoji get the band between them, at whatever size fits it.
        val twoLineTimes = work?.start != null && oneLineSize == null
        val topUsed = when {
            twoLineTimes -> numberSize + 3.dp + with(density) { 13.sp.toDp() * 2 }
            work?.off == true && !offBeside -> numberSize + 3.dp + with(density) { 12.sp.toDp() }
            else -> numberSize
        }
        // With the times stacked on two lines (a narrow cell, as the month grid is now the middle of three columns) there is room for the supplement marks only when
        // the cell is tall enough, and not when the cell also has emoji: the marks then give way, as they always did.
        val showVitamins = vitaminMarks.isNotEmpty() && maxHeight >= (if (twoLineTimes) 84.dp else 58.dp) && !(twoLineTimes && emojis.isNotEmpty())
        // A very low cell (a small window): the emoji need the bottom line too, so the marks on it step aside on a day that has any.
        val tight = emojis.isNotEmpty() && maxHeight - topUsed - CELL_MARKS_HEIGHT < CELL_EMOJI_MIN
        // On the countdown's day in a narrow cell there is no room for the supplement marks, the 👾 and the skin-care letter side by side: the marks step aside.
        val crowded = dayOffMarker && maxWidth < CELL_MARK_WIDTH * (vitaminMarks.size + 1) + CELL_ALIEN_WIDTH
        // The bottom line: the supplement marks at the left ("Zn" on a zinc day, "AA" on a training day — outlined, unlike the skin-care letters; only when the cell has the room), tonight's skin-care product (a small coloured
        // letter) and the event marker at the right, and on the countdown's day the 👾 in the space left between them, a little into the cell's padding (2026-12-13: "bring the purple alien down slightly"), smaller in a
        // narrow cell. Where the emoji have to share this line the marks step aside and the 👾 sits at its right end.
        if (!tight || dayOffMarker) {
            Row(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                if (showVitamins && !tight && !crowded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        vitaminMarks.forEach { VitaminChip(it.mark, strength = fade * it.state.markStrength()) }
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = if (tight) Alignment.BottomEnd else Alignment.BottomCenter) {
                    if (dayOffMarker) DayOffMarker(Modifier.wrapContentWidth(unbounded = true).offset(y = 5.dp), size = if (this@BoxWithConstraints.maxWidth < 72.dp) 16.sp else if (this@BoxWithConstraints.maxWidth < 96.dp) 19.sp else 22.sp)
                }
                if (!tight) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        // The smaller letter in a day's box, so "NC" stays clear of the 👾 in the narrowest window.
                        if (evening != null) EveningChip(evening.kind, strength = (if (evening.done) 1f else if (evening.assumed) 0.8f else 0.55f) * fade, small = true)
                        if (hasEvent) {
                            Box(Modifier.size(7.dp).background(colors.tertiary.copy(alpha = fade), RoundedCornerShape(2.dp)))
                        }
                    }
                }
            }
        }
        // The day's points, at the right in the middle of the cell (the top has the times, the bottom the skin-care letter and the supplement marks): only where the cell is tall enough to have room. In a cell too
        // narrow to hold them beside stacked times, the bare number goes to the top right corner instead.
        val pointsShown = points != null && maxHeight >= 58.dp
        val pointsBeside = pointsShown && !(twoLineTimes && maxWidth < CELL_POINTS_BESIDE_TIMES)
        if (points != null && pointsShown) CellPointsLabel(points, fade, Modifier.align(if (pointsBeside) Alignment.CenterEnd else Alignment.TopEnd), unit = pointsBeside)
        // In the band between them: the day's events and tasks as emoji — shaded while still to do, full colour once done. It never reaches the times above or the marks below.
        if (emojis.isNotEmpty()) {
            val marksBelow = !tight && (evening != null || hasEvent || showVitamins || dayOffMarker)
            val bandHeight = maxHeight - topUsed - (if (marksBelow) CELL_MARKS_HEIGHT else 0.dp)
            val sharing = tight && dayOffMarker
            val bandWidth = maxWidth - (if (pointsBeside) CELL_POINTS_WIDTH else 0.dp) - (if (sharing) CELL_ALIEN_WIDTH else 0.dp)
            // An emoji is about 1.4 times as wide, and 1.15 times as high, as its size in sp. As many are shown (three at the most) as fit at no less than 9 sp; "+n" says there are more, where there is room to say it.
            val shown = emojis.take((bandWidth / (9.dp * 1.4f)).toInt().coerceIn(1, 3))
            val more = if (sharing) 0 else emojis.size - shown.size
            val size = with(density) { minOf(18.sp.toDp(), bandHeight / 1.15f, bandWidth / (1.4f * shown.size + (if (more > 0) 1f else 0f))).coerceAtLeast(7.dp).toSp() }
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(top = topUsed).height(bandHeight.coerceAtLeast(0.dp)),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                shown.forEach { Text(it.emoji, fontSize = size, lineHeight = size * 1.12f, maxLines = 1, softWrap = false, modifier = Modifier.alpha(fade * if (it.done) 1f else SHADED_EMOJI)) }
                if (more > 0) Text("+$more", fontSize = 10.sp, color = colors.onSurfaceVariant.copy(alpha = fade), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** The room the bottom line of a day's cell takes (the skin-care letter, the supplement marks, the 👾), the least the emoji band may be, and the widths of the points and of the small 👾, all for [DayCell]. */
private val CELL_MARKS_HEIGHT = 15.dp
private val CELL_EMOJI_MIN = 12.dp
private val CELL_POINTS_WIDTH = 22.dp
private val CELL_ALIEN_WIDTH = 24.dp
private val CELL_MARK_WIDTH = 16.dp

/** A cell narrower than this inside its padding has no room for the points beside work times stacked on two lines. */
private val CELL_POINTS_BESIDE_TIMES = 52.dp

/**
 * The day's total in its cell (2026-12-07, "a grand total point of the day" — it was "+18" and "−82" since 11-30): what the day banked, out of 100, with a small "pts" so it is not read as a date; green from 70, amber from
 * 40, red below. Today's is what has been banked so far.
 */
@Composable
internal fun CellPointsLabel(points: CellPoints, fade: Float, modifier: Modifier = Modifier, unit: Boolean = true) {
    Row(modifier = modifier.devRef("1.2.4", "The day's total"), verticalAlignment = Alignment.Bottom) {
        val colour = dayTotalColour(points.plus).copy(alpha = 0.95f * fade)
        Text("${points.plus}", color = colour, fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        if (unit) Text("pts", color = colour.copy(alpha = 0.7f * fade), fontSize = 8.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
    }
}

/** How strongly a row in the To do list's "Later" part is drawn (the things that are resting until their day is near). */
private const val LATER_ROW_STRENGTH = 0.5f

/** How faint an emoji is drawn while what it stands for is not done yet (it was 0.32; raised 5%, 0.32 x 1.05, so they show ever so slightly more). */
internal const val SHADED_EMOJI = 0.75f // 2026-12-22: "from 100, we'll do it to 75%" (it was 0.336)
/**
 * The Record card (PC1.4; the "Journal" until 2026-12-13), at the bottom of the left column: the day picked's habits, each as just its emoji — press one to record it on that day, again to clear it. Under each is
 * what it is worth: a green "+10" for a good one, a red "−15" for a bad one; a recorded one has a neon outline in its own colour. Its title opens and closes it. (The date is the header above the column.)
 */
@Composable
private fun RecordCard(store: DesktopStore, date: LocalDate, link: LinkController?, vitality: VitalityStore) {
    var open by remember { mutableStateOf(true) }
    OpenSection(modifier = Modifier.fillMaxWidth().devRef("1.4", "Record card"), sidePadding = 0.dp, verticalPadding = LEFT_CARD_PADDING_DP.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle("Record")
            Spacer(Modifier.weight(1f))
            Text(if (open) "▾" else "▸", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) RecordButtons(store, date, link, vitality)
    }
    // A break chosen on this PC before the phone could keep breaks is handed to it once it can.
    LaunchedEffect(link, store.phoneKeepsHabitBreaks) {
        if (link == null || !store.readOnly || !store.phoneKeepsHabitBreaks) return@LaunchedEffect
        val missing = vitality.breaks.filterKeys { it !in store.habitBreaks }
        if (missing.isNotEmpty()) link.sendCare(missing.map { (id, days) -> breakCommand(id, days) })
    }
}

/** The request that gives the phone a habit's break. */
private fun breakCommand(habitId: Long, days: Int) = LinkCareCommand(op = LINK_OP_HABIT_BREAK, name = habitId.toString(), count = days)

/** The mark under a minus habit's button (2026-12-25): press it to say how long to wait before the next time. It shows the days still to go, or ✓ once the wait is over. */
@Composable
private fun BreakMark(breakDays: Int, left: Int, onChoose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = Modifier.width(EMOJI_BUTTON_DP.dp).devRef("1.4.21", "Break mark"), contentAlignment = Alignment.Center) {
        Text(
            breakTag(breakDays, left), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false,
            modifier = Modifier.wrapContentWidth(unbounded = true).clip(RoundedCornerShape(6.dp)).clickable { open = true }.padding(horizontal = 2.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Break before the next time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            BREAK_CHOICES.forEachIndexed { index, (days, words) ->
                DropdownMenuItem(text = { Text(words) }, trailingIcon = { if (days == breakDays) Text("✓") }, onClick = { open = false; onChoose(days) }, modifier = Modifier.devRef("1.4.21.${index + 1}", words))
            }
        }
    }
}

/**
 * The To do card (PC1.16; the Upcoming list, above the Record since 2026-12-13): what is due, to tick off. The ⏳ window that sets how many days ahead each recurring thing shows up is in its ✎＋ menu.
 */
@Composable
private fun TodoCard(store: DesktopStore, date: LocalDate, link: LinkController?, emojis: CalendarEmojiStore, frequent: List<String>) {
    var choosingLead by remember { mutableStateOf(false) }
    OpenSection(modifier = Modifier.fillMaxWidth().devRef("1.16", "To do card"), sidePadding = 0.dp, verticalPadding = LEFT_CARD_PADDING_DP.dp) {
        UpcomingPart(store, link, emojis, date, frequent, onChooseLead = { choosingLead = true })
    }
    if (choosingLead) JournalLeadDialog(store, emojis, onClose = { choosingLead = false })
}

/**
 * The day picked's habit buttons, in the habits' order. The streak habit is worked out, never recorded, so it has no press: it is lit (blue for ☁️) when the day counts, as on the phone (2026-12-25). Under a minus habit
 * that isn't alcohol is its break.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordButtons(store: DesktopStore, date: LocalDate, link: LinkController?, vitality: VitalityStore) {
    // With the phone's data a tap is sent to the phone (it applies its own rules and answers with what it now holds); this says what went wrong if it couldn't.
    var problem by remember(date) { mutableStateOf<String?>(null) }
    val phoneData = store.readOnly && link != null
    val done by remember(store) { derivedStateOf { store.recordedDatesPerHabit() } }
    Column(modifier = Modifier.fillMaxWidth()) {
        val recorded = store.logs[date] ?: emptySet()
        val breaks = vitality.breaksWith(store.habitBreaks)
        fun chooseBreak(habitId: Long, days: Int) {
            vitality.setBreak(habitId, days)
            if (phoneData && store.phoneKeepsHabitBreaks) {
                problem = null
                link!!.sendCare(listOf(breakCommand(habitId, days))) { result -> if (result is EditResult.Failed) problem = result.message }
            }
        }
        if (store.habits.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.devRef("1.4.3", "Habit buttons"),
            ) {
                store.habits.forEach { habit ->
                    if (habit.isStreak) {
                        EmojiButton(habit = habit, on = habit.id in store.habitsOn(date), enabled = false, onClick = {})
                        return@forEach
                    }
                    val usual = vitality.habitPoints(habit, store.habits)
                    val dates = done[habit.id].orEmpty()
                    val breakable = canBreak(habit.name, usual)
                    val pause = if (breakable) breakDaysOf(habit.id, habit.name, breaks) else 0
                    EmojiButton(
                        habit = habit,
                        on = habit.id in recorded,
                        // What it is worth on this day: more the more often in the week before, 0 when its break was kept (the ⚙ on the Vitality card sets the usual figure).
                        points = habitPointsOn(ScoredHabit(habit.id, habit.name, usual, pause), date, dates),
                        footer = { if (breakable) BreakMark(pause, breakLeft(store.today, dates, pause)) { days -> chooseBreak(habit.id, days) } },
                        enabled = if (phoneData) !link!!.editing else !store.readOnly,
                        onClick = {
                            if (phoneData) {
                                problem = null
                                link!!.setHabit(date, habit.id, logged = habit.id !in recorded) { result ->
                                    if (result is EditResult.Failed) problem = result.message
                                }
                            } else {
                                store.toggleHabit(date, habit.id)
                            }
                        },
                    )
                }
            }
        }
        problem?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** A task not done on a day that has already passed. */
internal fun DayItem.isOverdue(date: LocalDate, today: LocalDate): Boolean = !done && kind == UpcomingKind.TASK && date.isBefore(today)

/** What a row of the table says on its right: Done; an event's time, or "All day"; Overdue for a task whose day has passed; otherwise Due. */
internal fun DayItem.whenLabel(date: LocalDate, today: LocalDate): String = when {
    done -> "Done"
    kind == UpcomingKind.EVENT -> time ?: "All day"
    isOverdue(date, today) -> "Overdue"
    else -> "Due"
}

/** Whether a row gets the small repeat symbol: it comes round again (the phone's label says how, e.g. "Every week"; the symbol's tip shows it). */
internal fun DayItem.repeats(): Boolean = labelRepeats(repeat)

/** The small pen at the right of a row: opens the window to change or delete that task (or event), give it an emoji, or mark it done on a day. */
@Composable
private fun RowPen(onClick: () -> Unit, modifier: Modifier = Modifier) {
    EditButton("Edit", modifier.padding(start = 8.dp), onClick)
}

/** The day a tick on the Upcoming list records: the day selected on the Calendar, or today when that day is still to come. */
internal fun completionDay(selected: LocalDate, today: LocalDate): LocalDate = if (selected.isAfter(today)) today else selected

/** One thing on the phone's Upcoming list worked out for the day looked at: where the phone has it, whether it was ticked off here, and how the row is shown (null: not listed today). */
private data class UpcomingEntry(val item: UpcomingItem, val shown: SmartDate, val doneOn: LocalDate?, val show: UpcomingShow?)

/**
 * The To do list (PC1.4.7), as of the day selected on the Calendar. **Something that doesn't recur is always listed, at full strength.** **Something that recurs stays out of
 * the list until it is a few days from being due** (its lead — 2 days for the bed sheets, 3 for the water change, 4 for the haircut, 3 for anything else; the ⏳ window changes them), then
 * appears dimly and **gets brighter every day until the day it is due**; after that it is at full strength and says **how many days overdue** it is, in red beside its title ("7 days"). The tick is the app's neon ✓
 * near the right end of the row: pressing it marks the thing done on the day selected (today if that is still to come) and **sends a recurring thing on to its next date** (counted from the day it was done), so
 * it leaves the list until that gets close; a one-off simply leaves. A line at the top says what was just ticked, with Undo. Tap the emoji to choose or change it. The one button at the top right (2026-12-13)
 * adds a task or event, turns the rows' edit pens on, and opens the ⏳ window. Done and emoji are kept on this PC only (see [CalendarEmojiStore]); the phone isn't told.
 */
@Composable
private fun UpcomingPart(store: DesktopStore, link: LinkController?, emojis: CalendarEmojiStore, selected: LocalDate, frequent: List<String>, onChooseLead: () -> Unit) {
    var choosing by remember { mutableStateOf<UpcomingItem?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    // The drop-down at the top right: the whole list, with what is resting until its day gets near (2026-12-01).
    var showAll by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // While on, every row has its edit pen (and the choice of day for what repeats).
    var editRows by remember { mutableStateOf(false) }
    var choosingAdd by remember { mutableStateOf(false) }
    var addingEvent by remember { mutableStateOf(false) }
    var addingTask by remember { mutableStateOf(false) }
    // The last thing ticked off (it has left the list), so a slip of the mouse can be undone.
    var ticked by remember(selected) { mutableStateOf<UpcomingItem?>(null) }
    val phoneData = store.readOnly && link != null
    val doneDay = completionDay(selected, store.today)
    val entries = store.upcoming.map { item ->
        val shown = emojis.shownDue(item, store.today, store.workSchedule)
        val doneOn = emojis.doneOn(item.title, item.due)
        UpcomingEntry(item, shown, doneOn, upcomingShow(item, doneOn, shown.date, selected, emojis.leadFor(item.title)))
    }
    val listed = entries.filter { it.show != null }.sortedBy { it.show!!.due }
    // Everything not in the list yet (a recurring thing resting until its day is near, an event further off than two and a half weeks), shown dimly under the list when the drop-down is open.
    val later = entries.filter { e -> e.show == null && !(e.doneOn != null && (!e.item.recurs() || !canCountNext(e.item))) }.map { e ->
        val due = if (e.item.recurs()) nextDueDate(e.item, e.doneOn, e.shown.date) else e.shown.date
        e.copy(show = UpcomingShow(due, LATER_ROW_STRENGTH, dueLabel(due, selected), due.isBefore(selected)))
    }.sortedBy { it.show!!.due }
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().devRef("1.4.7", "To do list")) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("To do")
            Spacer(Modifier.weight(1f))
            // The drop-down arrow: the whole list, resting things and far-off events included.
            ExpandToggle(showAll, if (showAll) "Show only what is due soon" else "Show everything, including what is resting", Modifier.devRef("1.4.16", "Show everything button"), onClick = { showAll = !showAll })
            Spacer(Modifier.width(8.dp))
            Box {
                CardButton("✎＋", "Add, edit, or choose when recurring things show up", Modifier.devRef("1.4.17", "Add and edit button"), fontSize = 10.sp, onClick = { menu = true })
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (phoneData) {
                        DropdownMenuItem(text = { Text("＋  Add a task or an event") }, onClick = { menu = false; choosingAdd = true }, modifier = Modifier.devRef("1.4.19", "Add a task or an event"))
                        DropdownMenuItem(text = { Text(if (editRows) "✓  Finish editing" else "✎  Edit items") }, onClick = { menu = false; editRows = !editRows }, modifier = Modifier.devRef("1.4.20", "Edit items"))
                    }
                    DropdownMenuItem(text = { Text("⏳  When recurring things show up") }, onClick = { menu = false; onChooseLead() }, modifier = Modifier.devRef("1.4.13", "When recurring things show up"))
                }
            }
        }
        if (listed.isEmpty()) Text("Nothing coming up.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        ticked?.let { item ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("✓ ${item.title} done", style = MaterialTheme.typography.labelMedium, color = NeonGreen, modifier = Modifier.weight(1f, fill = false))
                TextButton(onClick = { emojis.undo(item.title, item.due); ticked = null }, modifier = Modifier.devRef("1.4.15", "Undo button")) { Text("Undo") }
            }
        }
        val rows = listed + if (showAll) later else emptyList()
        rows.forEachIndexed { index, entry ->
            val item = entry.item
            val show = entry.show!!
            val number = index + 1
            if (index == listed.size) Text("Later", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            UpcomingRow(
                item,
                emoji = emojis.displayFor(item.title),
                show = show,
                lastDone = emojis.lastDone(item.title)?.let { doneAgo(it, store.today) },
                repeatMark = if (editRows && labelRepeats(item.repeat)) {
                    { markModifier -> TaskRepeatMark(item.title, item.repeat, true, item.due, entry.shown, emojis, "1.4.7.$number.1", markModifier) }
                } else {
                    null
                },
                tickTip = "Done " + if (doneDay == store.today) "today" else "on ${doneDay.format(shortDateFmt)}",
                onTick = {
                    emojis.complete(item.title, item.due, doneDay, judgedDue = show.due)
                    ticked = item
                },
                onEmoji = { choosing = item },
                onEdit = if (phoneData && editRows) ({ editing = item.id }) else null,
                refBase = "1.4.7.$number",
                modifier = Modifier.devRef("1.4.7.$number", if (index < listed.size) "To do item $number" else "To do item $number (later)"),
            )
        }
    }
    if (choosingAdd) AddChooserDialog(onEvent = { choosingAdd = false; addingEvent = true }, onTask = { choosingAdd = false; addingTask = true }, onClose = { choosingAdd = false })
    if (addingEvent && link != null) AddEventDialog(selected, store.today, link, emojis, frequent) { addingEvent = false }
    if (addingTask && link != null) AddTaskDialog(selected, store.today, link, emojis, frequent, store.upcoming, store.workSchedule) { addingTask = false }
    choosing?.let { item ->
        EmojiPickerDialog(item.title, emojis.emojiFor(item.title), frequent, onChoose = { emojis.setEmoji(item.title, it) }, onClose = { choosing = null })
    }
    editing?.let { ref -> if (link != null) EditItemDialog(ref, store, link, emojis, frequent) { editing = null } }
}

/**
 * One row of the To do list, one line (2026-12-14: "I want each one to be on each row"): its emoji in full colour against the edge (tap to choose one); its title, cut with "…" rather than wrapped, with beside it
 * how far off it is — "Today", "in 3 days", or how late in red at 69 % ("7 days"); then the neon ✓, a little in from the right edge. When it was last done shows when the pointer rests on the title (it was a
 * second line). While the list is being edited it also has its choice of day (what repeats) and its pen. The whole row is drawn at [UpcomingShow.strength]: dim when a recurring thing has just come into view,
 * brighter each day, full on the day it is due.
 */
@Composable
private fun UpcomingRow(
    item: UpcomingItem,
    emoji: List<String>,
    show: UpcomingShow,
    lastDone: String?,
    repeatMark: (@Composable (Modifier) -> Unit)?,
    tickTip: String,
    onTick: () -> Unit,
    onEmoji: () -> Unit,
    onEdit: (() -> Unit)?,
    refBase: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = modifier.fillMaxWidth().alpha(show.strength).padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        // Its emoji; tap to choose or change it ("＋" when it has none).
        Box(
            modifier = Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onEmoji),
            contentAlignment = Alignment.Center,
        ) {
            if (emoji.isEmpty()) {
                Text("＋", fontSize = 13.sp, color = colors.onSurfaceVariant.copy(alpha = 0.45f))
            } else {
                Text(emoji.take(2).joinToString(""), fontSize = 16.sp, lineHeight = 19.sp, maxLines = 1, softWrap = false)
            }
        }
        Row(modifier = Modifier.weight(1f).padding(start = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            val title: @Composable () -> Unit = { Text(item.title, fontSize = 14.sp, lineHeight = 18.sp, color = colors.onSurface, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
            Box(Modifier.weight(1f, fill = false)) { if (lastDone != null) Tip("Last done $lastDone") { title() } else title() }
            Text(
                if (show.overdue) show.label.removeSuffix(" overdue") else show.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (show.overdue) FontWeight.SemiBold else FontWeight.Normal,
                color = if (show.overdue) colors.error.copy(alpha = OVERDUE_ALPHA) else if (show.label == "Today") colors.tertiary else colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        repeatMark?.invoke(Modifier.padding(start = 6.dp))
        if (onEdit != null) RowPen(onEdit, Modifier.devRef("$refBase.2", "Edit (to do item)"))
        NeonTick(done = false, presumed = false, tip = tickTip, modifier = Modifier.padding(start = 4.dp).devRef("$refBase.3", "To do tick"), onClick = onTick)
        Spacer(Modifier.width(TICK_INSET_DP.dp))
    }
}

/** How strongly the red of how late something is, is drawn (2026-12-13: 69 %). */
private const val OVERDUE_ALPHA = 0.69f

/** How far in from the right edge the To do list's ticks sit, in dp. */
private const val TICK_INSET_DP = 8
