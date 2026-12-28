package com.example.a2desktop

import com.example.a2desktop.logic.isWholeClock
import com.example.a2desktop.logic.parseClock
import com.example.a2desktop.logic.typedClock
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Typing a time of day in the 👾 card's time box, from the keyboard or the number pad: the rules, as plain text in and plain text out. */
class ClockEntryTest {
    @Test fun theColonGoesInByItselfAsTheDigitsCome() {
        assertEquals("", typedClock(""))
        assertEquals("8", typedClock("8"))
        assertEquals("17", typedClock("17"))
        assertEquals("8:30", typedClock("830"))
        assertEquals("08:30", typedClock("0830"))
        assertEquals("17:30", typedClock("1730"))
        assertEquals("9:45", typedClock("945"), "three digits whose first two can't be an hour: 9:45")
        assertEquals("2:45", typedClock("245"), "24 is not an hour either")
        assertEquals("17:3", typedClock("173"), "three digits that could be an hour wait for the fourth")
    }

    @Test fun onlyDigitsAreKeptAndOnlyFour() {
        assertEquals("17", typedClock("a1b7"))
        assertEquals("08:30", typedClock("08:30"), "an already laid-out time stays")
        assertEquals("12:34", typedClock("12345"), "a fifth digit is dropped")
        assertEquals("", typedClock(":"))
        assertEquals("25:99", typedClock("2599"), "it lays out what it is given; whether it is a time is another question")
    }

    @Test fun aWholeTimeIsOneOrTwoHourDigitsAColonAndTwoMinuteDigits() {
        assertTrue(isWholeClock("8:30"))
        assertTrue(isWholeClock("08:30"))
        assertTrue(isWholeClock("25:99"), "whole in shape, even if it is no time of day")
        assertFalse(isWholeClock("17"))
        assertFalse(isWholeClock("17:3"))
        assertFalse(isWholeClock(""))
        assertFalse(isWholeClock("8:3a"))
    }

    @Test fun parsingAcceptsTheWaysAPersonWritesATime() {
        assertEquals(LocalTime.of(8, 30), parseClock("8:30"))
        assertEquals(LocalTime.of(8, 30), parseClock("08:30"))
        assertEquals(LocalTime.of(8, 30), parseClock("830"))
        assertEquals(LocalTime.of(8, 30), parseClock("0830"))
        assertEquals(LocalTime.of(8, 30), parseClock("8.30"))
        assertEquals(LocalTime.of(8, 30), parseClock("8 30"))
        assertEquals(LocalTime.of(17, 0), parseClock("17"), "an hour alone is on the hour")
        assertEquals(LocalTime.of(8, 5), parseClock("8:5"))
        assertEquals(LocalTime.of(0, 0), parseClock("0:00"))
        assertEquals(LocalTime.of(23, 59), parseClock("23:59"))
    }

    @Test fun parsingRefusesWhatIsNoTimeOfDay() {
        assertNull(parseClock(""))
        assertNull(parseClock("abc"))
        assertNull(parseClock("24:00"))
        assertNull(parseClock("12:60"))
        assertNull(parseClock("25:99"))
        assertNull(parseClock("12345"))
        assertNull(parseClock("1:2:3"))
    }
}
