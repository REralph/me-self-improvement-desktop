package com.example.a2desktop

import com.example.a2desktop.data.CustomSupplementStore
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.Place
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.data.VitaminStore
import com.example.a2desktop.data.WeatherStore
import com.example.a2desktop.kindle.KindleServer
import com.example.a2desktop.kindle.KindleSettings
import com.example.a2desktop.kindle.RainForecastSource
import com.example.a2desktop.logic.CARE_DAY_STARTS_AT_HOUR
import com.example.a2desktop.logic.Supplement
import com.example.a2desktop.logic.careDayOf
import com.example.a2desktop.logic.followCareDay
import java.net.HttpURLConnection
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The day the Supplements and the Skin care call "today" on the desktop (it begins at midnight since 2026-12-21; from 2026-11-28 it was 03:00, so a late night was still the evening before): the rule itself, how the store
 * keeps it beside the calendar's today and what the Kindle page ticks on. Saturday 28 November 2026 is the day in these tests.
 */
class CareDayTest {
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 11, day, hour, minute)
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    // ---- the care day ----

    @Test fun theCareDayBeginsAtMidnightSoItIsTheCalendarDay() {
        assertEquals(0, CARE_DAY_STARTS_AT_HOUR)
        assertEquals(nov(28), careDayOf(at(28, 0, 0)), "midnight is the new day")
        assertEquals(nov(27), careDayOf(at(27, 23, 59)), "a minute before is still the day before")
        assertEquals(nov(28), careDayOf(at(28, 0, 30)))
        assertEquals(nov(28), careDayOf(at(28, 2, 59)), "it no longer waits until 03:00 (the rule from 2026-11-28 to 2026-12-21)")
        assertEquals(nov(28), careDayOf(at(28, 3, 0)))
        assertEquals(nov(28), careDayOf(at(28, 23, 59)))
    }

    @Test fun theNewDayIsFoundAcrossAMonthAndAYear() {
        assertEquals(LocalDate.of(2026, 11, 1), careDayOf(LocalDateTime.of(2026, 11, 1, 1, 0)))
        assertEquals(LocalDate.of(2027, 1, 1), careDayOf(LocalDateTime.of(2027, 1, 1, 0, 30)))
        assertEquals(LocalDate.of(2026, 10, 31), careDayOf(LocalDateTime.of(2026, 10, 31, 23, 59)))
    }

    @Test fun theSelectedDayFollowsTheCareDayOnlyIfItWasTheOneSelected() {
        assertEquals(nov(28), followCareDay(selected = nov(27), was = nov(27), now = nov(28)))
        assertEquals(nov(20), followCareDay(selected = nov(20), was = nov(27), now = nov(28)), "a day picked by hand stays")
    }

    // ---- the store ----

    @Test fun aStoreMadeWithJustADateKeepsTheCareDayTheSameAsIt() {
        val store = DesktopStore(nov(28))
        assertEquals(nov(28), store.today)
        assertEquals(nov(28), store.careToday)
    }

    @Test fun theStoreMovesBothDaysFromTheClockTogetherAtMidnight() {
        val store = DesktopStore(nov(27))
        store.refreshToday(at(27, 22, 0))
        assertEquals(nov(27), store.today); assertEquals(nov(27), store.careToday)
        store.refreshToday(at(27, 23, 59))
        assertEquals(nov(27), store.careToday)
        store.refreshToday(at(28, 0, 0))
        assertEquals(nov(28), store.today, "the calendar has gone on to the 28th")
        assertEquals(nov(28), store.careToday, "and so have the supplements and the skin care: everything goes on at midnight")
        store.refreshToday(at(28, 0, 30))
        assertEquals(nov(28), store.careToday)
        assertEquals(nov(27), store.lastNight, "the day just left is still remembered, for its trailing light")
    }

    // ---- the Kindle page ----

    private val place = Place("Testville", 1.0, 2.0)

    private fun request(port: Int, path: String, post: String): Int {
        val c = URI("http://127.0.0.1:$port$path").toURL().openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(post.toByteArray()) }
        return c.responseCode
    }

    @Test fun halfPastMidnightTheKindlePageTicksTheNewDayLikeEverythingElse() {
        val calendarDay = nov(19)
        val vitamins = VitaminStore()
        val store = DesktopStore(calendarDay).apply { loadSampleData() }
        val server = KindleServer(
            KindleSettings(key = "testkey9", place = place), store, null, SkinCareStore(), vitamins, CustomSupplementStore(), WeatherStore(),
            RainForecastSource({ place }, fetch = { error("no network in tests") }),
            clock = { calendarDay to LocalTime.of(0, 30) },
        ).start(bindPort = 0)
        try {
            val habit = store.habits.first { !it.isStreak }
            assertEquals(303, request(server.port, "/k/testkey9/do", "a=supp&id=b:CREATINE&at=supp"))
            assertEquals(true, vitamins.marksOn(calendarDay)[Supplement.CREATINE], "the supplement went to the new day, from midnight")
            assertNull(vitamins.marksOn(nov(18))[Supplement.CREATINE], "and not to the evening before (the rule until 2026-12-21)")
            assertEquals(303, request(server.port, "/k/testkey9/do", "a=habit&id=${habit.id}&at=habits"))
            assertTrue(habit.id in store.logs[calendarDay].orEmpty(), "a habit goes by the calendar day, as before")
            assertTrue(habit.id !in store.logs[nov(18)].orEmpty())
        } finally {
            server.stop()
        }
    }

    @Test fun fromThreeInTheMorningTheKindlePageTicksTheNewDay() {
        val calendarDay = nov(19)
        val vitamins = VitaminStore()
        val store = DesktopStore(calendarDay).apply { loadSampleData() }
        val server = KindleServer(
            KindleSettings(key = "testkey9", place = place), store, null, SkinCareStore(), vitamins, CustomSupplementStore(), WeatherStore(),
            RainForecastSource({ place }, fetch = { error("no network in tests") }),
            clock = { calendarDay to LocalTime.of(3, 0) },
        ).start(bindPort = 0)
        try {
            assertEquals(303, request(server.port, "/k/testkey9/do", "a=supp&id=b:CREATINE&at=supp"))
            assertEquals(true, vitamins.marksOn(calendarDay)[Supplement.CREATINE])
            assertNull(vitamins.marksOn(nov(18))[Supplement.CREATINE])
        } finally {
            server.stop()
        }
    }
}
