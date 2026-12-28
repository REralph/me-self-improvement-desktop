package com.example.a2desktop

import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.SkinCareLog
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.logic.planRoutine
import com.example.a2desktop.ui.restDates
import com.example.a2desktop.ui.skinWheel
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The dates of the rest nights on the Skin care wheel (2026-12-14, "show the date of the rest day as well … in a faded way"). */
class SkinRestDatesTest {
    private val friday = LocalDate.of(2026, 12, 11)

    @Test fun theWheelKnowsWhichEveningsBetweenWereRestNights() {
        val one = planRoutine(friday, friday, 0, SkinCareLog(), WorkSchedule.EMPTY).first()
        val active = EveningKind.entries.first { it != EveningKind.REST }
        // Used on Friday, rest on Saturday and Sunday, Monday picked, rest on Tuesday, used on Wednesday.
        val routine = (0L..5L).map { i -> one.copy(date = friday.plusDays(i), eveningKind = if (i == 1L || i == 2L || i == 4L) EveningKind.REST else active) }
        val wheel = skinWheel(routine, friday.plusDays(3)) { it.eveningKind != EveningKind.REST }
        assertEquals(listOf(friday.plusDays(1), friday.plusDays(2)), wheel.restBefore)
        assertEquals(listOf(friday.plusDays(4)), wheel.restAfter)
        assertEquals("Sat 12, Sun 13", restDates(wheel.restBefore))
        assertEquals("Tue 15", restDates(wheel.restAfter))
        assertEquals("Sat 12 – Mon 14", restDates(listOf(1L, 2L, 3L).map(friday::plusDays)), "more than two: the first to the last")
    }
}
