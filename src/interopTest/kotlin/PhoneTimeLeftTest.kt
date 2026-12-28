package com.example.a2desktop

import com.example.a2.data.timeLeftChip as phoneChip
import com.example.a2.data.timeLeftTo as phoneTimeLeftTo
import com.example.a2.data.timeLeftWords as phoneWords
import com.example.a2desktop.logic.timeLeftChip
import com.example.a2desktop.logic.timeLeftTo
import com.example.a2desktop.logic.timeLeftWords
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The way the 👾 countdown says the time left (months, then days, hours, minutes; 2026-12-06) is ONE file on both apps, TimeLeft.kt. This fails if the phone's copy and the desktop's ever differ in anything but the package line,
 * and runs both copies side by side over three years of moments (across the clock changes too) to see they give the same numbers, the same words and the same chip.
 */
class PhoneTimeLeftTest {
    private fun code(path: String) = File(path).readLines().filter { it.isNotBlank() && !it.trimStart().startsWith("//") && !it.startsWith("package ") }

    @Test fun thePhoneAndTheDesktopCarryTheSameWordingFile() {
        assertEquals(
            code("build/phone-link/com/example/a2/data/TimeLeft.kt"),
            code("src/main/kotlin/com/example/a2desktop/logic/TimeLeft.kt"),
            "TimeLeft.kt has drifted between the phone and desktop projects",
        )
    }

    @Test fun bothCopiesSaySameThingForEveryMomentAcrossThreeYears() {
        val london = ZoneId.of("Europe/London")
        val from = ZonedDateTime.of(2026, 12, 6, 0, 11, 0, 0, london)
        var months = 0L
        for (k in 0..3_700) {
            val minutes = 433L * k - 30 // includes 0 and a few negatives at the start: nothing left
            val moment = from.plusMinutes(minutes.coerceAtLeast(0))
            val pc = timeLeftTo(moment, minutes)
            val phone = phoneTimeLeftTo(moment, minutes)
            assertEquals(listOf(pc.months, pc.days, pc.hours, pc.minutes), listOf(phone.months, phone.days, phone.hours, phone.minutes), "the split at +$minutes minutes")
            assertEquals(timeLeftWords(pc), phoneWords(phone), "the words at +$minutes minutes")
            assertEquals(timeLeftChip(pc), phoneChip(phone), "the chip at +$minutes minutes")
            months = maxOf(months, pc.months)
        }
        assertTrue(months >= 35, "the sweep reached three years ahead ($months months)")
    }
}
