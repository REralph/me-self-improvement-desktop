package com.example.a2desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.CalendarEmojiStore
import com.example.a2desktop.data.DayOffTimerStore
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkSnapshot
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.LinkUpcoming
import com.example.a2desktop.link.LinkWorkShift
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.Page
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertNotNull
import kotlin.test.assertEquals
import com.example.a2desktop.ui.DevMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Nothing in a day's box may lie on anything else (2026-12-13: the fish of a "Water change" sat on the finish time, and the 👾 on the emoji). The month is drawn with everything in a box at once — the shift's times,
 * to-dos with emoji, the supplement and skin-care marks and the countdown's 👾 — at the smallest window, the opening one and a big one, and no two pieces of writing in the grid may overlap.
 */
class DayCellRoomUiTest {
    private class NoPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("no phone in tests")
    }

    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    @Test fun nothingInADaysBoxLiesOnAnythingElse() {
        for ((w, h) in listOf(1060 to 700, 1360 to 860, 1920 to 1040)) {
            val store = DesktopStore(nov(11))
            store.applySnapshot(
                LinkSnapshot(
                    generatedAtMillis = 1, todayEpochDay = nov(11).toEpochDay(), deviceName = "Phone",
                    workShifts = listOf(9, 10, 11, 12, 16, 17, 18, 19, 22, 23, 24).map { LinkWorkShift(nov(it).toEpochDay(), 8 * 60, 16 * 60 + 30) },
                    workCoveredDays = (1..30).map { nov(it).toEpochDay() },
                    upcoming = listOf(
                        LinkUpcoming("a", "Water change", nov(22).toEpochDay(), "TASK"),
                        LinkUpcoming("b", "Water plants", nov(23).toEpochDay(), "TASK"),
                        LinkUpcoming("c", "Water change", nov(23).toEpochDay(), "TASK"),
                        LinkUpcoming("d", "Dentist", nov(23).toEpochDay(), "EVENT"),
                        LinkUpcoming("e", "Water change", nov(27).toEpochDay(), "TASK"),
                    ),
                ),
            )
            val emojis = CalendarEmojiStore(null).also {
                it.setEmoji("Water change", "🐟")
                it.setEmoji("Water plants", "💧")
                it.setEmoji("Dentist", "🦷")
            }
            val dir = Files.createTempDirectory("a2-cell-room").toFile()
            val link = LinkController(store, LinkStorage(dir), NoPhone(), CoroutineScope(Job()), Dispatchers.Unconfined)
            // The 👾 on a working day with an emoji (the 22nd), and on a day off with one (the 27th).
            for (target in listOf(nov(22), nov(27))) {
                val timer = DayOffTimerStore(null).also { it.pick(target, LocalTime.of(8, 0)) }
                val clock = ZonedDateTime.of(2026, 11, 11, 14, 0, 0, 0, ZoneId.of("Europe/London"))
                val dev = DevMode()
                val scene = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                    A2Theme { A2App(store, link, Page.CALENDAR, dev = dev, emojis = emojis, dayOff = timer, dayOffClock = { clock }, initialDayOffOpen = true) }
                }
                try {
                    var time = 0L
                    fun settle(frames: Int): Image {
                        var image: Image? = null
                        repeat(frames) {
                            time += 50_000_000
                            image?.close()
                            image = scene.render(time)
                        }
                        return image!!
                    }
                    settle(40)
                    dev.enabled = true
                    settle(3)
                    val month = assertNotNull(dev.groups["1.2"]?.bounds, "the month grid")
                    dev.toggle()
                    val picture = settle(3)
                    File("build/test-shots").also { it.mkdirs() }.resolve("day_cells_${w}x${h}_${target.dayOfMonth}.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                    val inGrid = scene.textBoxes().filter { (_, box) -> box.width > 0f && box.height > 0f && box.center.x in month.left..month.right && box.center.y in month.top..month.bottom }
                    assertTrue(inGrid.any { it.first == "👾" }, "the 👾 is on its day")
                    assertTrue(inGrid.count { it.first == "🐟" } >= 3, "the fish are on their days: ${inGrid.count { it.first == "🐟" }}")
                    val clashes = mutableListOf<String>()
                    for (i in inGrid.indices) for (j in i + 1 until inGrid.size) {
                        val (a, one) = inGrid[i]
                        val (b, two) = inGrid[j]
                        // (The boxes of letters carry a little air of their own: more than a dp and a half both ways is writing on writing.)
                        val across = minOf(one.right, two.right) - maxOf(one.left, two.left)
                        val down = minOf(one.bottom, two.bottom) - maxOf(one.top, two.top)
                        if (across > 1.5f && down > 1.5f) clashes += "\"$a\" $one on \"$b\" $two"
                    }
                    assertEquals(emptyList(), clashes, "at ${w}x$h with the 👾 on the ${target.dayOfMonth}th")
                } finally {
                    scene.close()
                }
            }
        }
    }
}
