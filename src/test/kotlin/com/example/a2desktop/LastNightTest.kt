package com.example.a2desktop

import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.logic.LAST_NIGHT_STRENGTH
import com.example.a2desktop.ui.TODAY_LIGHT
import com.example.a2desktop.logic.lastNightOf
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The day just left keeps a fainter white light after midnight (2026-12-07): until 6 a.m., or until the PC is turned off. */
class LastNightTest {
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)

    @Test fun fromMidnightToSixItIsTheDayBefore() {
        assertEquals(LocalDate.of(2026, 12, 7), lastNightOf(at(8, 0, 0)))
        assertEquals(LocalDate.of(2026, 12, 7), lastNightOf(at(8, 5, 59)))
        assertNull(lastNightOf(at(8, 6, 0)), "6 a.m.: that night is over")
        assertNull(lastNightOf(at(7, 23, 59)), "before midnight there is no night to carry over")
    }

    @Test fun aPcTurnedOffAndOnAgainHasEndedTheNight() {
        assertNull(lastNightOf(at(8, 2), runningSince = at(8, 1)), "started after midnight")
        assertEquals(LocalDate.of(2026, 12, 7), lastNightOf(at(8, 2), runningSince = at(7, 22)), "running since the evening")
    }

    @Test fun theStoreCarriesItWithTheClockAndItIsFainterThanTodaysLight() {
        val store = DesktopStore(LocalDate.of(2026, 12, 7))
        store.refreshToday(at(7, 22))
        assertNull(store.lastNight)
        store.refreshToday(at(8, 0, 1))
        assertEquals(LocalDate.of(2026, 12, 8), store.today)
        assertEquals(LocalDate.of(2026, 12, 7), store.lastNight)
        store.refreshToday(at(8, 6, 0))
        assertNull(store.lastNight)
        assertTrue(LAST_NIGHT_STRENGTH < TODAY_LIGHT, "slightly faded: even where it is strongest (the right-hand edge of its box) it is fainter than today's light")
    }
}
