package com.example.a2desktop

import com.example.a2.ui.theme.LIGHT_SPLIT as PHONE_LIGHT_SPLIT
import com.example.a2.ui.theme.TODAY_LIGHT as PHONE_TODAY_LIGHT
import com.example.a2.ui.theme.lightDayOf as phoneLightDayOf
import com.example.a2.ui.theme.dayLightOn as phoneDayLightOn
import com.example.a2.ui.theme.dayNeonOn as phoneDayNeonOn
import com.example.a2.ui.calendar.topRowToReveal as phoneTopRowToReveal
import com.example.a2desktop.ui.LIGHT_SPLIT
import com.example.a2desktop.ui.TODAY_LIGHT
import com.example.a2desktop.ui.lightDayOf
import com.example.a2desktop.ui.dayLightOn
import com.example.a2desktop.ui.dayNeonOn
import com.example.a2desktop.ui.topRowToReveal
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The one white light of the month grid (2026-12-09) is one file carried by both apps. This fails if the phone's copy and the desktop's ever differ in anything but the package line, and checks that the two share the
 * light out the same way and bring a week into view the same way.
 */
class DayLightParityTest {
    private fun code(path: String) = File(path).readLines().filter { it.isNotBlank() && !it.trimStart().startsWith("//") && !it.startsWith("package ") }

    @Test fun thePhoneAndTheDesktopCarryTheSameFile() {
        assertEquals(
            code("build/phone-link/com/example/a2/ui/theme/DayLight.kt"),
            code("src/main/kotlin/com/example/a2desktop/ui/DayLight.kt"),
            "DayLight.kt has drifted between the phone and desktop projects",
        )
    }

    @Test fun theTwoShareTheLightOutAndRevealAWeekTheSameWay() {
        assertEquals(LIGHT_SPLIT, PHONE_LIGHT_SPLIT)
        assertEquals(TODAY_LIGHT, PHONE_TODAY_LIGHT)
        val today = LocalDate.of(2026, 12, 9)
        val days = (-40L..40L).map { today.plusDays(it) }
        listOf(today, today.plusDays(3), today.minusDays(9)).forEach { picked ->
            days.forEach { day -> assertEquals(dayLightOn(day, today, picked), phoneDayLightOn(day, today, picked), "$day with $picked picked") }
            days.forEach { day -> assertEquals(dayNeonOn(day, today, picked), phoneDayNeonOn(day, today, picked), "the neon glow on $day with $picked picked") }
        }
        // The day the light counts as picked (2026-12-21): the same on both.
        for (selected in days) for (care in listOf(today, today.minusDays(1))) for (was in listOf(care, today.minusDays(1))) {
            assertEquals(lightDayOf(selected, today, care, was), phoneLightDayOf(selected, today, care, was), "$selected with the care day $care (was $was)")
        }
        (0..30).forEach { row -> (0..20).forEach { first -> assertEquals(topRowToReveal(row, first), phoneTopRowToReveal(row, first), "row $row with $first on top") } }
    }
}
