package com.example.a2desktop

import com.example.a2desktop.ui.calendarTitle
import com.example.a2desktop.ui.headerTitle
import com.example.a2desktop.ui.ordinal
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Calendar's heading (2026-12-14; the day in full from 2026-12-21): today's day and its date, then the month in view with its number in brackets, two spaces and its year — "Monday 14th December(12)  2026". */
class CalendarTitleTest {
    @Test fun theDayIsInFullTheNumberSitsAgainstTheMonthAndTwoSpacesComeBeforeTheYear() {
        assertEquals("Sunday 29th November(11)  2026", calendarTitle(YearMonth.of(2026, 11), LocalDate.of(2026, 11, 29)))
        assertEquals("Monday 14th December(12)  2026", calendarTitle(YearMonth.of(2026, 12), LocalDate.of(2026, 12, 14)))
        assertEquals("Thursday 1st January(1)  2026", calendarTitle(YearMonth.of(2026, 1), LocalDate.of(2026, 1, 1)))
    }

    @Test fun everyDayOfTheWeekIsItsFullNameWithOnlyTheFirstLetterInCapitals() {
        // Monday 2 November 2026 to Sunday 8 November.
        val names = (2..8).map { calendarTitle(YearMonth.of(2026, 11), LocalDate.of(2026, 11, it)).substringBefore(' ') }
        assertEquals(listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"), names)
        assertTrue(names.all { it.first().isUpperCase() && it.drop(1).all(Char::isLowerCase) }, "no all-capital words: $names")
    }

    @Test fun theEndingsAreRight() {
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "31st"), listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 31).map { ordinal(it) })
    }

    @Test fun anotherMonthInViewChangesOnlyTheMonthItsNumberAndTheYearTheDayAndDateStay() {
        val today = LocalDate.of(2026, 11, 29)
        assertEquals("Sunday 29th December(12)  2026", calendarTitle(YearMonth.of(2026, 12), today))
        assertEquals("Sunday 29th October(10)  2026", calendarTitle(YearMonth.of(2026, 10), today))
        assertEquals("Sunday 29th November(11)  2027", calendarTitle(YearMonth.of(2027, 11), today))
        assertEquals("Sunday 29th September(9)  2025", calendarTitle(YearMonth.of(2025, 9), today))
    }

    @Test fun anotherDayPickedIsNamedInFullAndTodayPickedIsAsBefore() {
        // 2026-12-16: "when I select a different date, that box should change the date".
        val today = LocalDate.of(2026, 12, 16)
        assertEquals("Wednesday 16th December(12)  2026", headerTitle(YearMonth.of(2026, 12), today, today))
        assertEquals("Wednesday 16th November(11)  2026", headerTitle(YearMonth.of(2026, 11), today, today), "today picked: the month follows the grid, as before")
        assertEquals("Friday 18th December(12)  2026", headerTitle(YearMonth.of(2026, 12), today, LocalDate.of(2026, 12, 18)))
        assertEquals("Friday 1st January(1)  2027", headerTitle(YearMonth.of(2026, 12), today, LocalDate.of(2027, 1, 1)), "its own month and year, whatever the grid is on")
    }
}
