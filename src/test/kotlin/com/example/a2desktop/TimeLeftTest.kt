package com.example.a2desktop

import com.example.a2desktop.logic.TimeLeft
import com.example.a2desktop.logic.timeLeftChip
import com.example.a2desktop.logic.timeLeftTo
import com.example.a2desktop.logic.timeLeftWords
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * How the 👾 countdown says the time left (TimeLeft.kt, the file the phone carries too; 2026-12-06): whole calendar months, then days, hours and minutes, in words on the card and in three small places on the chip.
 * The user's limits — days up to three digits, months up to two, minutes two — hold for anything the pickers can reach, and the checks below run all the way across three years.
 */
class TimeLeftTest {
    private val london = ZoneId.of("Europe/London")
    private fun at(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0) = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, london)

    /** What is left from [from] to [moment], the way the countdowns count it (whole minutes of real time). */
    private fun left(from: ZonedDateTime, moment: ZonedDateTime) = timeLeftTo(moment, ChronoUnit.MINUTES.between(from, moment))

    @Test fun nothingLeftIsNowOnTheCardAndNowOnTheChip() {
        assertEquals(TimeLeft(0, 0, 0, 0), timeLeftTo(at(2026, 12, 6, 7), 0))
        assertEquals(TimeLeft(0, 0, 0, 0), timeLeftTo(at(2026, 12, 6, 7), -9), "a moment that has gone by is nothing, not a negative")
        assertTrue(timeLeftTo(at(2026, 12, 6, 7), 0).none)
        assertEquals("Now", timeLeftWords(TimeLeft(0, 0, 0, 0)))
        assertEquals("now", timeLeftChip(TimeLeft(0, 0, 0, 0)))
    }

    @Test fun theUsersExampleIsOneMonthTwentySixDaysSixHoursFortyNineMinutes() {
        // Sun 6 Dec 2026 00:11 to Mon 1 Feb 2027 07:00 was "1374 hours 49 minutes": the month ends on 6 January at 00:11.
        val t = left(at(2026, 12, 6, 0, 11), at(2027, 2, 1, 7))
        assertEquals(TimeLeft(1, 26, 6, 49), t)
        assertEquals("1 month 26 days 6 hours 49 minutes", timeLeftWords(t))
        assertEquals("1mo 26d 6h", timeLeftChip(t), "the chip gives the three biggest places and leaves the minutes off")
    }

    @Test fun underAMonthItIsDaysHoursAndMinutes() {
        val t = left(at(2026, 12, 6, 0, 11), at(2026, 12, 28, 7))
        assertEquals(TimeLeft(0, 22, 6, 49), t)
        assertEquals("22 days 6 hours 49 minutes", timeLeftWords(t))
        assertEquals("22d 6h 49m", timeLeftChip(t))
    }

    @Test fun underADayItIsHoursAndMinutesAsItWas() {
        val t = left(at(2026, 12, 6, 0, 11), at(2026, 12, 6, 17, 16))
        assertEquals(TimeLeft(0, 0, 17, 5), t)
        assertEquals("17 hours 5 minutes", timeLeftWords(t))
        assertEquals("17h 05m", timeLeftChip(t), "the minutes keep their two digits")
        assertEquals("1h 00m", timeLeftChip(TimeLeft(0, 0, 1, 0)))
    }

    @Test fun underAnHourItIsJustMinutes() {
        assertEquals("42 minutes", timeLeftWords(TimeLeft(0, 0, 0, 42)))
        assertEquals("42m", timeLeftChip(TimeLeft(0, 0, 0, 42)))
        assertEquals("1 minute", timeLeftWords(TimeLeft(0, 0, 0, 1)))
        assertEquals("1m", timeLeftChip(TimeLeft(0, 0, 0, 1)))
    }

    @Test fun aUnitThatIsZeroIsLeftOutOfTheWordsAndKeptOnTheChip() {
        assertEquals("1 month 6 hours", timeLeftWords(TimeLeft(1, 0, 6, 0)))
        assertEquals("1mo 0d 6h", timeLeftChip(TimeLeft(1, 0, 6, 0)), "the chip keeps its shape")
        assertEquals("2 days", timeLeftWords(TimeLeft(0, 2, 0, 0)))
        assertEquals("2d 0h 00m", timeLeftChip(TimeLeft(0, 2, 0, 0)))
        assertEquals("3 months 1 day 1 hour 1 minute", timeLeftWords(TimeLeft(3, 1, 1, 1)), "one of a thing is singular")
    }

    @Test fun aMonthIsACalendarMonthNotThirtyDays() {
        assertEquals(TimeLeft(1, 0, 0, 0), left(at(2026, 12, 6, 12), at(2027, 1, 6, 12)), "6 Dec to 6 Jan, 31 days")
        assertEquals(TimeLeft(1, 0, 0, 0), left(at(2027, 2, 6, 12), at(2027, 3, 6, 12)), "6 Feb to 6 Mar, 28 days")
        assertEquals(TimeLeft(0, 30, 23, 59), left(at(2026, 12, 6, 12), at(2027, 1, 6, 11, 59)), "a minute short of the month")
        assertEquals(TimeLeft(0, 28, 0, 0), left(at(2027, 1, 31, 10), at(2027, 2, 28, 10)), "31 Jan to 28 Feb is not yet a month")
        assertEquals(TimeLeft(1, 1, 0, 0), left(at(2027, 1, 31, 10), at(2027, 3, 1, 10)), "31 Jan to 1 Mar: a month (to 28 Feb) and a day")
        assertEquals(TimeLeft(12, 0, 0, 0), left(at(2026, 12, 6, 12), at(2027, 12, 6, 12)))
        assertEquals(TimeLeft(36, 0, 0, 0), left(at(2026, 12, 6, 12), at(2029, 12, 6, 12)), "three years is 36 months: two digits to spare")
    }

    @Test fun theMinutesAreRoundedUpSoItOnlyReachesNothingWhenTheMomentComes() {
        val moment = at(2026, 12, 6, 17, 16)
        assertEquals(TimeLeft(0, 0, 0, 1), timeLeftTo(moment, 1), "a second left is a whole minute")
        assertEquals(TimeLeft(0, 0, 17, 5), timeLeftTo(moment, 17 * 60 + 5))
    }

    @Test fun theClockChangeShowsInTheRealTimeLeftAfterTheWholeMonths() {
        // Clocks go forward on Sunday 28 March 2027 (01:00 -> 02:00): Sat noon to Mon noon is 47 real hours, as the old hours-only count said (the phone's own test of it expects the same).
        assertEquals(TimeLeft(0, 1, 23, 0), left(at(2027, 3, 27, 12), at(2027, 3, 29, 12)))
        // A date after it: the whole months go by the calendar (6 Dec to 6 Mar), the rest is real time, so the hour the clock lost is lost there: 26 days 5 hours (6 Mar 00:11 to 1 Apr 07:00 is 26 d 6 h 49 min on the wall).
        assertEquals(TimeLeft(3, 26, 5, 49), left(at(2026, 12, 6, 0, 11), at(2027, 4, 1, 7)))
    }

    @Test fun theNumbersAlwaysFitTheRoomTheUserGaveThemAcrossThreeYears() {
        val from = at(2026, 12, 6, 0, 11)
        var longest = 0
        for (k in 1..3_700) { // every 7 hours 13 minutes for three years: across two summer-time changes each way
            val minutes = 433L * k
            val moment = from.plusMinutes(minutes)
            val t = timeLeftTo(moment, minutes)
            assertTrue(t.months in 0..99, "months at most two digits: $t")
            assertTrue(t.days in 0..999, "days at most three digits: $t")
            assertTrue(t.days <= 31, "once the months are counted the days stay under a month: $t")
            assertTrue(t.hours in 0..24 && t.minutes in 0..59, "hours and minutes: $t")
            assertEquals(moment, from.plusMonths(t.months).plusMinutes(t.days * 1440 + t.hours * 60 + t.minutes), "the words add up to the moment: $t")
            assertTrue(timeLeftWords(t).isNotBlank())
            longest = maxOf(longest, timeLeftChip(t).length)
        }
        assertTrue(longest <= 12, "the longest chip is $longest characters: three places of at most two digits and their letters (36mo 30d 23h)")
    }
}
