package com.example.a2desktop

import com.example.a2desktop.logic.EveningKind
import com.example.a2desktop.logic.Product
import com.example.a2desktop.logic.SeasonalUv
import com.example.a2desktop.logic.SkinCareLog
import com.example.a2desktop.logic.SkinCareRules
import com.example.a2desktop.logic.SkinState
import com.example.a2desktop.logic.WorkSchedule
import com.example.a2desktop.logic.eveningProducts
import com.example.a2desktop.logic.planRoutine
import com.example.a2desktop.logic.withoutProducts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Alpha Arbutin 2% + HA in the evening plan (2026-12-21), and the evenings that led to it: a rest night that had nothing to tick. */
class SkinArbutinTest {
    private val order = listOf(EveningKind.CALM, EveningKind.ARBUTIN, EveningKind.BRIGHTEN, EveningKind.BOTH)

    private fun serumsAhead(today: LocalDate) =
        planRoutine(today, today, 40, SkinCareLog(), WorkSchedule.EMPTY, SeasonalUv, confirmFrom = today).filter { !it.date.isBefore(today) }.map { it.eveningKind }.filter { it.serum }

    @Test fun itIsASerumNightWithTheMoisturiserAndTakesItsTurnAfterTheNiacinamide() {
        assertEquals(listOf(Product.ARBUTIN, Product.MOISTURISER), eveningProducts(EveningKind.ARBUTIN))
        assertTrue(EveningKind.ARBUTIN.serum && !EveningKind.ARBUTIN.exfoliation)
        val serums = serumsAhead(LocalDate.of(2027, 1, 4))
        assertTrue(serums.size >= 8 && order.all { it in serums }, "all four serum nights come round: $serums")
        serums.zipWithNext().forEach { (was, next) -> assertEquals(order[(order.indexOf(was) + 1) % order.size], next, "$serums") }
    }

    @Test fun theEveningsBeforeItWasAddedKeepTheTurnsTheyHad() {
        val serums = serumsAhead(SkinCareRules.ARBUTIN_FROM.minusDays(60)).take(5)
        assertEquals(setOf(EveningKind.CALM, EveningKind.BRIGHTEN, EveningKind.BOTH), serums.toSet(), "no alpha arbutin before the day it was added")
    }

    @Test fun aTonerRecordedLateForSundayMovesItOffMondayAndTheArbutinComesNext() {
        // The record as it was on Monday 21 December 2026: toner last on Wednesday 16th, niacinamide on Friday and Saturday, nothing for Sunday.
        val monday = LocalDate.of(2026, 12, 21)
        val sunday = monday.minusDays(1)
        val start = LocalDate.of(2026, 12, 10)
        var skin = SkinState(startedOn = start, confirmFrom = start)
            .setUsed(LocalDate.of(2026, 12, 16), EveningKind.TONER).setUsed(LocalDate.of(2026, 12, 18), EveningKind.CALM).setUsed(LocalDate.of(2026, 12, 19), EveningKind.CALM)
        fun plan() = planRoutine(monday, skin.startedOn, 8, skin.log, WorkSchedule.EMPTY, SeasonalUv, skin.confirmFrom).withoutProducts(setOf(Product.GLYCOLIC))
        fun on(date: LocalDate) = plan().first { it.date == date }.eveningKind
        assertEquals(EveningKind.TONER, on(sunday), "Sunday's evening was the toner")
        assertTrue(plan().first { it.date == sunday }.missed, "and it was never ticked")
        assertEquals(EveningKind.TONER, on(monday), "so the toner comes up again on Monday")

        skin = skin.setUsed(sunday, EveningKind.TONER)
        assertEquals(EveningKind.REST, on(monday), "once Sunday's toner is recorded, Monday is a rest night")
        assertEquals(EveningKind.ARBUTIN, plan().first { it.date.isAfter(monday) && it.eveningKind.serum }.eveningKind, "and the next serum night is the alpha arbutin's")
    }
}
