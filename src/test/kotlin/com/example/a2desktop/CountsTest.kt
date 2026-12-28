package com.example.a2desktop

import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.logic.CountAgain
import com.example.a2desktop.logic.CountHabit
import com.example.a2desktop.logic.RotationKind
import com.example.a2desktop.logic.countAgain
import com.example.a2desktop.logic.countRows
import com.example.a2desktop.logic.leftText
import com.example.a2desktop.logic.nextNote
import com.example.a2desktop.logic.nextText
import com.example.a2desktop.logic.sinceNote
import com.example.a2desktop.logic.sinceText
import com.example.a2desktop.logic.totalText
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The counts box at the top of the Vitality card: how long since each habit, and when a habit of the month rotation may next be done. Made-up kinds (tea in one month, cake in the next, then a month off). */
class CountsTest {
    private val tea = RotationKind("tea", "tea", "🍵", 0, 4, habitWords = listOf("tea"))
    private val cake = RotationKind("cake", "cake", "🍰", 0, 1, habitNames = listOf("cake"))
    private val off = RotationKind("off", "quiet", "🌿", 0, 0)
    private val cycle = listOf(tea, cake, off)

    /** November 2026 is a tea month, so December is cake's, January is off and February is tea again. */
    private val anchor = YearMonth.of(2026, 11)
    private val today = LocalDate.of(2026, 12, 22)

    private fun d(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    private fun again(kind: RotationKind, done: List<LocalDate> = emptyList(), limits: Map<String, Int> = emptyMap(), on: LocalDate = today) = countAgain(kind, on, done, limits, cycle, anchor)

    @Test fun inItsMonthItIsAllowedUntilTheLimitIsUsedUp() {
        assertEquals(CountAgain(0, 1), again(cake))
        // Days of other months, and days still to come, do not count against the limit.
        assertEquals(CountAgain(0, 1), again(cake, listOf(d(10, 2), d(12, 30))))
        // Used up: the next cake month is March, 69 days away.
        assertEquals(CountAgain(69), again(cake, listOf(d(12, 19))))
        // The same day written down twice is one day, and a chosen limit replaces the usual one.
        assertEquals(CountAgain(0, 1), again(cake, listOf(d(12, 19), d(12, 19)), mapOf("cake" to 2)))
    }

    @Test fun outsideItsMonthItWaitsForTheFirstDayOfTheNextOne() {
        assertEquals(CountAgain(41), again(tea, listOf(d(12, 19))))
        assertEquals(CountAgain(1), again(tea, on = d(1, 31, 2027)))
        assertEquals(CountAgain(0, 4), again(tea, on = d(2, 1, 2027)))
    }

    private val habits = listOf(
        CountHabit(1, "Clear", "☁️", isStreak = true),
        CountHabit(2, "Tea", "🍵"),
        CountHabit(3, "Cake", "🍰"),
        CountHabit(4, "Gym", "🏋️"),
        CountHabit(5, "Reading", "📚"),
        CountHabit(6, "Hidden", "🙈", shown = false),
    )

    @Test fun aLineSaysHowLongSinceAndWhenTheRotationAllowsItAgain() {
        val rows = countRows(
            today, habits,
            recorded = mapOf(2L to listOf(d(12, 1), d(12, 19)), 3L to listOf(d(10, 2), d(12, 25)), 4L to listOf(d(7, 9)), 6L to listOf(d(12, 1))),
            streakDays = 3, workouts = listOf(d(7, 24), d(12, 28)), cycle = cycle, anchor = anchor,
        )
        // In the habits' order; a habit never done is left out (unless the rotation has it), and so is one hidden from Information. A day still to come is no record of anything.
        assertEquals(listOf("Clear", "Tea", "Cake", "Gym"), rows.map { it.name })
        assertEquals(listOf("3 days", "3 days", "81 days", "151 days"), rows.map { it.sinceText() })
        assertEquals(listOf("in a row", "19 Dec", "2 Oct", "24 Jul"), rows.map { it.sinceNote() })
        // Days left and the next day only for the rotation's habits.
        assertEquals(listOf("", "41", "0", ""), rows.map { it.leftText() })
        assertEquals(listOf("", "1 Feb", "Now", ""), rows.map { it.nextText() })
        assertEquals(listOf("", "Monday", "1 of 1 left", ""), rows.map { it.nextNote() })
        assertEquals(listOf("", "", "", ""), rows.map { it.totalText() })
    }

    @Test fun aHabitSetToShowATotalSaysHowManyDaysInItsPeriod() {
        val set = listOf(CountHabit(5, "Reading", "📚", showTotal = true, totalMonths = 3), CountHabit(7, "Walking", "🚶", showTotal = true))
        val days = listOf(d(3, 1), d(10, 4), d(12, 20), d(12, 30))
        val rows = countRows(today, set, mapOf(5L to days, 7L to days), streakDays = 0, cycle = cycle, anchor = anchor)
        assertEquals(listOf("2 in the last 91 days", "3 in all"), rows.map { it.totalText() })
        // Long ago, the date is written with its year.
        val old = countRows(today, set.drop(1), mapOf(7L to listOf(d(2, 1, 2025))), streakDays = 0, cycle = cycle, anchor = anchor)
        assertEquals("1 Feb 2025", old.single().sinceNote())
    }

    @Test fun theWordsForTodayYesterdayOneDayAndNever() {
        val rows = countRows(today, habits.take(4), mapOf(2L to listOf(today), 4L to listOf(d(12, 21))), streakDays = 1, cycle = cycle, anchor = anchor)
        assertEquals(listOf("1 day", "today", "never", "yesterday"), rows.map { it.sinceText() })
        // Never done: nothing under it, and it may be done now.
        assertEquals(listOf("", "0", "Now", "1 of 1 left"), listOf(rows[2].sinceNote(), rows[2].leftText(), rows[2].nextText(), rows[2].nextNote()))
        val teaNever = countRows(today, habits.take(2), emptyMap(), streakDays = 0, cycle = cycle, anchor = anchor)
        assertEquals("0 days", teaNever[0].sinceText())
        assertEquals(listOf("never", "41", "1 Feb"), listOf(teaNever[1].sinceText(), teaNever[1].leftText(), teaNever[1].nextText()))
        val lastDay = countRows(d(1, 31, 2027), habits.take(2), mapOf(2L to listOf(d(12, 19))), streakDays = 0, cycle = cycle, anchor = anchor)
        assertEquals("1" to "1 Feb", lastDay[1].leftText() to lastDay[1].nextText())
    }

    @Test fun workoutsWithNoGymHabitStillGetALine() {
        val rows = countRows(today, habits.take(3), emptyMap(), streakDays = 0, workouts = listOf(d(12, 20)), cycle = cycle, anchor = anchor)
        assertEquals("Gym" to "2 days", rows.last().name to rows.last().sinceText())
        // A gym habit hidden from Information stays hidden: the workouts do not bring it back as a second line.
        val hidden = countRows(today, listOf(CountHabit(4, "Gym", "🏋️", shown = false)), emptyMap(), streakDays = 0, workouts = listOf(d(12, 20)), cycle = cycle, anchor = anchor)
        assertTrue(hidden.isEmpty(), hidden.toString())
    }

    @Test fun theStoreFillsTheBoxFromItsOwnHabitsAndWorkouts() {
        val store = DesktopStore(today).also { it.loadSampleData() }
        val gym = store.habits.first { it.name == "Gym" }
        val workout = today.minusDays(1)
        val rows = store.vitalityCounts(setOf(workout))
        val streak = assertNotNull(rows.firstOrNull { it.name == store.streakHabit!!.name })
        assertNotNull(streak.streakDays)
        // The streak's figure is the same one the habit's own information line gives.
        assertTrue(store.infoLines().first().text.contains("Streak: ${streak.streakDays}"), store.infoLines().first().text + " / " + streak)
        val gymRow = assertNotNull(rows.firstOrNull { it.name == gym.name })
        val lastLogged = store.logs.filterValues { gym.id in it }.keys.filter { !it.isAfter(today) }.maxOrNull()
        val last = listOfNotNull(lastLogged, workout).max()
        assertEquals((today.toEpochDay() - last.toEpochDay()).toInt(), gymRow.daysSince)
    }
}
