package com.example.a2desktop.logic

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// The countdown to the user's next days off (👾). Which days are off comes from the work times the phone shares (see [WorkSchedule]) — a day the
// phone's rota read hasn't covered is neither work nor a day off. When the rota gives no day off to count to, it counts to Sunday instead, and says
// so. A date and time picked by hand beats both. Plain functions of plain values, unit-tested.

/** The time of day the countdown aims at on the first day off, until the user changes it. */
val DEFAULT_DAY_OFF_TIME: LocalTime = LocalTime.of(8, 30)

/** What the countdown is counting to. */
enum class CountdownKind {
    /** The first day of the next run of days off, from the phone's work times. */
    NEXT_DAYS_OFF,

    /** Sunday — used when the work times give no day off to count to (none shared yet, or none ahead in the days they cover). */
    UNTIL_SUNDAY,

    /** A date and time the user picked by hand. */
    PICKED_DATE,
}

/**
 * The day the Calendar marks for the 👾 countdown (the 👾 in it and its purple light): [target] unless that day has already gone (2026-12-01: the ring of that time stayed round the 30th long after the day it counted to) — then
 * nothing is marked and the calendar is plain again. Today still counts.
 */
fun liveDayOffTarget(target: LocalDate?, today: LocalDate): LocalDate? = target?.takeUnless { it.isBefore(today) }

/** What the day-off card has to say. */
sealed interface DayOffCountdown {
    /**
     * Counting down to [target]. [minutesLeft] is rounded UP to whole minutes (4 h 19 min 58 s is "4 hours 20 minutes"), so it only reaches 0 when the
     * moment itself arrives. [todayIsOff] is true when today is a day off but not the day being counted to — you are already off, and this is the
     * next time off after it (only for [CountdownKind.NEXT_DAYS_OFF]).
     */
    data class Counting(
        val target: ZonedDateTime,
        val minutesLeft: Long,
        val todayIsOff: Boolean,
        val kind: CountdownKind = CountdownKind.NEXT_DAYS_OFF,
    ) : DayOffCountdown

    /** The date and time the user picked has gone by ([target]); nothing is counted until they pick another or go back to automatic. */
    data class PickedPassed(val target: ZonedDateTime) : DayOffCountdown
}

private fun minutesUntil(now: ZonedDateTime, target: ZonedDateTime): Long = (Duration.between(now, target).toMillis() + 59_999L) / 60_000L

/**
 * What to count to: the date and time [picked] (at [at]) if one is picked; otherwise [at] on the first day of the next run of days off (the first
 * day off after a day's work — [DayPick.FIRST_DAY_OFF]) that is still ahead of [now]; otherwise [at] on the next Sunday. Today counts while [at]
 * hasn't passed yet. Only days the rota read covers are looked at for a day off, so a rota that stops short falls back to Sunday (labelled as such)
 * rather than a made-up day off.
 */
fun dayOffCountdown(schedule: WorkSchedule, now: ZonedDateTime, at: LocalTime, picked: LocalDate? = null): DayOffCountdown {
    if (picked != null) {
        val target = picked.atTime(at).atZone(now.zone)
        return if (target.isAfter(now)) {
            DayOffCountdown.Counting(target, minutesUntil(now, target), todayIsOff = false, kind = CountdownKind.PICKED_DATE)
        } else {
            DayOffCountdown.PickedPassed(target)
        }
    }
    val today = now.toLocalDate()
    val lastRead = if (schedule.received) schedule.coveredDays.maxOrNull() else null
    var day = today
    while (lastRead != null && !day.isAfter(lastRead)) {
        if (DayPick.FIRST_DAY_OFF.matches(day, schedule)) {
            val target = day.atTime(at).atZone(now.zone)
            if (target.isAfter(now)) {
                return DayOffCountdown.Counting(target, minutesUntil(now, target), todayIsOff = day != today && schedule.isOff(today))
            }
        }
        day = day.plusDays(1)
    }
    // Nothing to count to in the rota: the next Sunday at [at] (today, if it is Sunday and [at] is still ahead).
    var sunday = today
    while (sunday.dayOfWeek != DayOfWeek.SUNDAY || !sunday.atTime(at).atZone(now.zone).isAfter(now)) sunday = sunday.plusDays(1)
    val target = sunday.atTime(at).atZone(now.zone)
    return DayOffCountdown.Counting(target, minutesUntil(now, target), todayIsOff = false, kind = CountdownKind.UNTIL_SUNDAY)
}

/**
 * The time left a countdown says (2026-12-06; it was whole hours and minutes, "1374 hours 49 minutes"): months, days, hours and minutes, the same words as the phone's — see TimeLeft.kt, the file both apps share.
 * (The minutes are the countdown's own, rounded up, so the words reach nothing only when the moment itself arrives.)
 */
private fun DayOffCountdown.Counting.timeLeft(): TimeLeft = timeLeftTo(target, minutesLeft)

/**
 * The countdown as the small 👾 chip on the Habits card says it: "1mo 26d 6h" a month or more away, "26d 6h 49m" a day or more, "17h 05m", "42m", "now" (2026-11-29 it was only hours and minutes, 2026-12-06 it
 * gained days and months) — or "passed" for a picked moment that has gone by.
 */
fun dayOffChipText(state: DayOffCountdown): String = when (state) {
    is DayOffCountdown.Counting -> timeLeftChip(state.timeLeft())
    is DayOffCountdown.PickedPassed -> "passed"
}

/**
 * The day the countdown goes to by itself — the first day of the next days off from the work times (else Sunday), at [at] — whatever date is picked.
 * The 👾 card's calendar puts the 👾 on it, so it stays visible while another day is picked.
 */
fun automaticDayOff(schedule: WorkSchedule, now: ZonedDateTime, at: LocalTime): LocalDate =
    (dayOffCountdown(schedule, now, at, picked = null) as DayOffCountdown.Counting).target.toLocalDate()

private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** The big line of the panel: the time left ("1 month 26 days 6 hours 49 minutes"), or (for a picked moment that has gone by) a short word on that. */
fun dayOffHeadline(state: DayOffCountdown): String = when (state) {
    is DayOffCountdown.Counting -> timeLeftWords(state.timeLeft())
    is DayOffCountdown.PickedPassed -> "That time has passed"
}

/** The line under the big one: what it counts to. */
fun dayOffDetail(state: DayOffCountdown): String = when (state) {
    is DayOffCountdown.Counting -> "until ${state.target.format(longDay)} at ${clockTimeText(state.target.toLocalTime())}"
    is DayOffCountdown.PickedPassed -> "The date and time you picked (${state.target.format(shortDay)} at ${clockTimeText(state.target.toLocalTime())}) has gone by."
}

/** Said under the countdown when today is already a day off: this is the next time off after it. */
const val TODAY_IS_OFF_NOTE = "Today is a day off too — this counts to your next days off."

/** The small note under the countdown, if there is one for it. (That there was no day off to count to is said by [dayOffSource] now, in the phone's own words.) */
fun dayOffNote(state: DayOffCountdown): String? = when {
    state is DayOffCountdown.Counting && state.todayIsOff -> TODAY_IS_OFF_NOTE
    else -> null
}

/** What the countdown is counting to, when the work times give no day off to count to. */
const val UNTIL_SUNDAY_SOURCE = "No days off found in your work times, so counting to Sunday"

/** What the countdown counts to when nothing is picked and the work times give a day off. */
const val NEXT_DAYS_OFF_SOURCE = "Your next days off, from your work times"

/** What the countdown counts to when a date was picked by hand. */
const val PICKED_DATE_SOURCE = "The date you picked"

/**
 * Where the date being counted to came from, in the words of the phone's card (2026-12-01: "the emoji on the phone is there but it's not on the PC" — the phone's card opens with a line that starts with the 👾 and
 * says this; the card here shows it the same way). The phone keeps the same three sentences in its own `dayOffCountdownUi`; a moment picked by hand that has gone by is still "the date you picked".
 */
fun dayOffSource(state: DayOffCountdown): String = when (state) {
    is DayOffCountdown.Counting -> when (state.kind) {
        CountdownKind.NEXT_DAYS_OFF -> NEXT_DAYS_OFF_SOURCE
        CountdownKind.UNTIL_SUNDAY -> UNTIL_SUNDAY_SOURCE
        CountdownKind.PICKED_DATE -> PICKED_DATE_SOURCE
    }
    is DayOffCountdown.PickedPassed -> PICKED_DATE_SOURCE
}

/** "08:30" — how a time is shown and kept in its file. */
fun clockTimeText(time: LocalTime): String = "%02d:%02d".format(time.hour, time.minute)
