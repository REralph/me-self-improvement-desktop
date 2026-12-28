package com.example.a2desktop

import com.example.a2desktop.logic.BREAK_CHOICES
import com.example.a2desktop.logic.DoseOutcome
import com.example.a2desktop.logic.DoseState
import com.example.a2desktop.logic.ScoredHabit
import com.example.a2desktop.logic.bankedPoints
import com.example.a2desktop.logic.breakDaysOf
import com.example.a2desktop.logic.breakKept
import com.example.a2desktop.logic.breakLeft
import com.example.a2desktop.logic.breakTag
import com.example.a2desktop.logic.canBreak
import com.example.a2desktop.logic.cellPoints
import com.example.a2desktop.logic.damage
import com.example.a2desktop.logic.dayVitality
import com.example.a2desktop.logic.defaultBadHabitIds
import com.example.a2desktop.logic.habitPointsByDay
import com.example.a2desktop.logic.habitPointsOn
import com.example.a2desktop.logic.habitsOnDate
import com.example.a2desktop.logic.pointMoves
import com.example.a2desktop.logic.scoreLine
import com.example.a2desktop.logic.streakConflictingIds
import com.example.a2desktop.model.Habit
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The scoring of 2026-12-25: a full day is 100 and the gym, meditating and stretching go on top of it; a minus habit can have a break, after which doing it costs nothing (alcohol never); and only a minus or a 0 record
 * takes a day out of the streak. (The break a habit starts with is a personal rule, tested with the others in RotationTest.)
 */
class ScoringRulesTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 25)

    /** A day with every one of ten doses taken (100 points), and what else is given. */
    private fun fullDay(
        gym: Boolean = false, good: List<String> = emptyList(), bad: List<String> = emptyList(), bonus: List<String> = emptyList(), points: Map<String, Int> = emptyMap(), taken: Int = 10,
    ) = dayVitality(
        today, today, (0 until 10).map { DoseOutcome("D$it", if (it < taken) DoseState.TAKEN else DoseState.NOT_TAKEN) }, bad, gym,
        bonus = bonus, goodHabits = good, habitPoints = points,
    )

    private val habitPoints = mapOf("🧘 Meditating" to 10, "🤸 Morning stretches" to 10, "🏋️ Gym" to 10, "📖 Reading" to 10, "🍕 Takeaway" to -15)

    @Test fun theGymMeditatingAndStretchingGoAboveAHundred() {
        val day = fullDay(gym = true, good = listOf("🧘 Meditating", "🤸 Morning stretches"), points = habitPoints)
        assertEquals(130, day.bankedPoints(), "100, the workout's 10 and 10 each for the two on top")
        assertEquals(130, day.score)
        assertEquals(30, day.onTop)
        val line = day.scoreLine()!!
        assertEquals(130, line.total)
        assertEquals(130, line.earned, "the green line carries what went on top")
        assertEquals(130, day.cellPoints()!!.plus)
        assertEquals(0, day.cellPoints()!!.minus, "a day over 100 is short of nothing")
    }

    @Test fun anotherGoodThingStaysWithinTheHundred() {
        assertEquals(100, fullDay(good = listOf("📖 Reading"), points = habitPoints).bankedPoints(), "already full")
        assertEquals(100, fullDay(bonus = listOf("🧖 Sauna"), points = habitPoints).bankedPoints())
        assertEquals(90, fullDay(taken = 8, good = listOf("📖 Reading"), points = habitPoints).bankedPoints(), "it fills a gap")
    }

    @Test fun aBadHabitComesOffBeforeWhatGoesOnTop() {
        val day = fullDay(gym = true, bad = listOf("🍕 Takeaway"), points = habitPoints)
        assertEquals(95, day.bankedPoints(), "100 less 15, then the workout's 10 on top")
        val moves = day.pointMoves()
        assertEquals(95, moves.gained.sumOf { it.points } - moves.lost.sumOf { it.points }, "what was gained less the costs is the day's figure")
    }

    @Test fun aWorkoutAndTheGymHabitAreOneGymDay() {
        assertEquals(110, fullDay(gym = true, good = listOf("🏋️ Gym"), points = habitPoints).bankedPoints())
        assertEquals(110, fullDay(gym = false, good = listOf("🏋️ Gym"), points = habitPoints).bankedPoints())
    }

    @Test fun aBreakKeptCostsNothingAndOneBrokenCosts() {
        val done = listOf(today.minusDays(110), today.minusDays(10))
        assertTrue(breakKept(today.minusDays(110), done, 90), "nothing before it")
        assertTrue(breakKept(today.minusDays(10), done, 90), "100 days after the one before")
        assertFalse(breakKept(today, done, 90), "10 days after the last")
        assertFalse(breakKept(today, done, 0), "no break set: never kept")
        val habit = ScoredHabit(1, "🍕 Takeaway", -15, breakDays = 90)
        assertEquals(0, habitPointsOn(habit, today.minusDays(10), done))
        assertEquals(-15, habitPointsOn(habit, today, done))
        assertEquals(0, habitPointsOn(habit, today.plusDays(100), done))
        assertEquals(-15, habitPointsOn(habit.copy(breakDays = 0), today.minusDays(10), done), "without a break it costs as before")
        val byDay = habitPointsByDay(listOf(habit), mapOf(1L to done), today, windowDays = 120)
        assertEquals(0, byDay.getValue(today.minusDays(10)).getValue("🍕 Takeaway"))
        assertEquals(0, damage(listOf(fullDay(bad = listOf("🍕 Takeaway"), points = mapOf("🍕 Takeaway" to 0)))), "a use that cost nothing is no damage")
    }

    @Test fun theDaysLeftOfABreak() {
        assertEquals(84, breakLeft(today, listOf(today.minusDays(6)), 90))
        assertEquals(0, breakLeft(today, listOf(today.minusDays(90)), 90))
        assertEquals(0, breakLeft(today, emptyList(), 90))
        assertEquals("⏳", breakTag(0, 0))
        assertEquals("⏳ 84d", breakTag(90, 84))
        assertEquals("⏳ ✓", breakTag(90, 0))
        assertTrue(BREAK_CHOICES.first().first == 0 && BREAK_CHOICES.any { it.first == 90 })
    }

    @Test fun alcoholCanNeverHaveABreak() {
        assertFalse(canBreak("Drink", -15))
        assertFalse(canBreak("Alcohol", -15))
        assertEquals(0, breakDaysOf(7L, "Drink", mapOf(7L to 90)), "even one chosen by mistake is not used")
        assertTrue(canBreak("Takeaway", -15))
        assertFalse(canBreak("Reading", 10), "only a minus habit")
        assertEquals(30, breakDaysOf(3L, "Takeaway", mapOf(3L to 30)))
    }

    @Test fun onlyAMinusOrZeroRecordTakesADayOutOfTheStreak() {
        val habits = listOf(
            Habit(1, "🔥", "Daily streak", 0, isStreak = true), Habit(2, "🏋️", "Gym", 0), Habit(3, "🧘", "Meditation", 0), Habit(4, "🤸", "Morning stretches", 0),
            Habit(5, "🍕", "Takeaway", 0), Habit(6, "📖", "Reading", 0), Habit(7, "🌙", "Late night", 0), Habit(8, "🍷", "Drink", 0),
        )
        assertEquals(setOf(5L, 7L, 8L), habits.streakConflictingIds(1L))
        assertEquals(setOf(5L, 8L), defaultBadHabitIds(habits))
        val start = today.minusDays(10)
        assertTrue(1L in habitsOnDate(today, setOf(2L, 3L, 4L, 6L), habits, start, today), "the gym, meditating, stretching and reading keep the cloud on")
        assertFalse(1L in habitsOnDate(today, setOf(2L, 5L), habits, start, today))
        assertFalse(1L in habitsOnDate(today, setOf(7L), habits, start, today), "a record with no points puts it out too")
        assertTrue(1L in habitsOnDate(today, emptySet(), habits, start, today), "a new day starts with it on")
    }
}
