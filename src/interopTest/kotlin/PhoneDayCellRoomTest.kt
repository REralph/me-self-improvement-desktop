package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2.ui.calendar.CellWork
import com.example.a2.ui.calendar.DayCellBody
import com.example.a2.ui.calendar.DayEmoji
import com.example.a2.vitality.CellPoints
import com.example.a2desktop.theme.A2Theme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Nothing in a day's box on the PHONE may lie on anything else either (2026-12-13; the PC's: DayCellRoomUiTest). The phone's own DayCellBody is drawn at the size of a cell on a 360 dp phone (46 dp square) with the
 * shift's times, emoji, the day's points and the countdown's 👾 together, and no two pieces of writing may overlap.
 */
class PhoneDayCellRoomTest {
    private val shift = CellWork(start = "08:00", end = "16:30")
    private val fish = listOf(DayEmoji("🐟", false))
    private val three = listOf(DayEmoji("🐟", false), DayEmoji("💧", true), DayEmoji("✂️", false))

    private fun boxes(name: String, width: Int, height: Int, content: @androidx.compose.runtime.Composable () -> Unit): List<Pair<String, Rect>> {
        val scale = 4f
        val scene = ImageComposeScene(width = ((width + 10) * scale).toInt(), height = ((height + 10) * scale).toInt(), density = Density(scale)) {
            A2Theme {
                CompositionLocalProvider(LocalContentColor provides Color(0xFFF2F2F4)) {
                    Box(Modifier.fillMaxSize().background(Color.Black).padding(5.dp)) {
                        Box(Modifier.size(width.dp, height.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF14151A))) { content() }
                    }
                }
            }
        }
        try {
            var time = 0L
            repeat(20) {
                time += 50_000_000
                scene.render(time).close()
            }
            val image = scene.render(time + 50_000_000)
            File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
            return scene.textBoxes().filter { it.second.width > 0f && it.second.height > 0f }
        } finally {
            scene.close()
        }
    }

    private fun clashes(boxes: List<Pair<String, Rect>>): List<String> {
        val found = mutableListOf<String>()
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            val (a, one) = boxes[i]
            val (b, two) = boxes[j]
            val across = minOf(one.right, two.right) - maxOf(one.left, two.left)
            val down = minOf(one.bottom, two.bottom) - maxOf(one.top, two.top)
            // More than a dp both ways (scale 4) is writing on writing.
            if (across > 4f && down > 4f) found += "\"$a\" $one on \"$b\" $two"
        }
        return found
    }

    @Test fun nothingInAPhoneDaysBoxLiesOnAnythingElse() {
        val days = listOf(
            "work_fish" to @androidx.compose.runtime.Composable { DayCellBody(day = 22, isToday = false, work = shift, emojis = fish) },
            "work_fish_points" to @androidx.compose.runtime.Composable { DayCellBody(day = 22, isToday = false, work = shift, emojis = fish, points = CellPoints(85, 15)) },
            "work_three_alien" to @androidx.compose.runtime.Composable { DayCellBody(day = 22, isToday = false, work = shift, emojis = three, dayOffMarker = true) },
            "off_three_alien" to @androidx.compose.runtime.Composable { DayCellBody(day = 27, isToday = false, work = CellWork(off = true), emojis = three, dayOffMarker = true) },
            "today_work_fish_points_alien" to @androidx.compose.runtime.Composable { DayCellBody(day = 28, isToday = true, work = shift, emojis = three, points = CellPoints(100, 0), dayOffMarker = true) },
        )
        days.forEach { (name, day) ->
            val found = boxes("phone_room_$name", 46, 46, day)
            assertTrue(found.isNotEmpty(), "$name is drawn")
            assertEquals(emptyList(), clashes(found), name)
        }
        // The month made small (2026-12-14: a week row of 44 dp, so a box of 41) still shows all of it, with nothing on anything else.
        val twoEmoji: @androidx.compose.runtime.Composable () -> Unit = { DayCellBody(day = 28, isToday = false, work = shift, emojis = three, points = CellPoints(85, 15)) }
        (days + ("work_two_points" to twoEmoji)).forEach { (name, day) ->
            val found = boxes("phone_room_small_$name", 46, 41, day)
            assertTrue(found.isNotEmpty(), "$name is drawn in a small month")
            assertEquals(emptyList(), clashes(found), "$name in a small month")
        }
        // A squished month: the number, the points and the 👾 in a box 25 dp high.
        val low = boxes("phone_room_squished", 46, 25) { DayCellBody(day = 28, isToday = false, work = shift, emojis = fish, points = CellPoints(85, 15), compact = true, dayOffMarker = true) }
        assertTrue(low.any { it.first == "👾" }, "the 👾 is in the low box")
        assertEquals(emptyList(), clashes(low), "squished")
    }
}
