package com.example.a2desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.a2desktop.data.VitalityLevel
import com.example.a2desktop.logic.DoseOutcome
import com.example.a2desktop.logic.DoseState
import com.example.a2desktop.logic.FeelingWord
import com.example.a2desktop.logic.dayVitality
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.LocalPoseLibrary
import com.example.a2desktop.ui.PoseLibrary
import com.example.a2desktop.ui.ResourcePoseSource
import com.example.a2desktop.ui.VitalityView
import com.example.a2desktop.ui.WORD_STAGE_DP
import com.example.a2desktop.ui.WordsAround
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** The words for how he feels popping up round him (2026-12-08): beside him on both sides, the next while the last is still going, each fading where it is. The pictures are in build/test-shots. */
@OptIn(ExperimentalComposeUiApi::class)
class WordsAroundUiTest {
    private val width = 370
    private val figureLeft = (width - 128) / 2
    private val figureRight = figureLeft + 128

    private class Film(val scene: ImageComposeScene) {
        private var ms = 0L
        /** The picture [target] milliseconds in, having drawn the frames up to it. */
        fun at(target: Long, name: String? = null): Bitmap {
            while (ms + 50 < target) {
                ms += 50
                scene.render(ms * 1_000_000).close()
            }
            ms = target
            val image = scene.render(ms * 1_000_000)
            if (name != null) File("build/test-shots").also { it.mkdirs() }.resolve("$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return Bitmap.makeFromImage(image).also { image.close() }
        }
    }

    private data class Ink(val left: Int, val top: Int, val right: Int, val bottom: Int, val brightest: Int)

    /** The letters of pure red words in an area: where they are (the pixels at more than half of the brightest there) and how bright. Null when there are none to speak of. */
    private fun Bitmap.ink(xs: IntRange, ys: IntRange): Ink? {
        fun red(x: Int, y: Int): Int = getColor(x, y).let { c -> if (((c shr 8) and 0xFF) < 40 && (c and 0xFF) < 140) (c shr 16) and 0xFF else 0 }
        var brightest = 0
        for (x in xs) for (y in ys) brightest = maxOf(brightest, red(x, y))
        if (brightest < 30) return null
        val on = xs.flatMap { x -> ys.filter { y -> red(x, y) > brightest * 0.6f }.map { x to it } }
        return Ink(on.minOf { it.first }, on.minOf { it.second }, on.maxOf { it.first }, on.maxOf { it.second }, brightest)
    }

    @Test fun aWordPopsUpBesideHimAndFadesThereWhileTheNextComesUpOnHisOtherSide() {
        val words = listOf("dreamy", "calm", "open", "grounded", "tender", "quiet").map { FeelingWord(it, 0xFFFF0000.toInt()) }
        val scene = ImageComposeScene(width = width, height = WORD_STAGE_DP, density = Density(1f)) {
            A2Theme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    WordsAround(words, animate = true, Modifier.fillMaxWidth()) { Box(Modifier.size(128.dp).background(Color(0xFF000060))) }
                }
            }
        }
        try {
            val film = Film(scene)
            val upperRight = (figureRight until width) to (0 until WORD_STAGE_DP / 2)
            val leftSide = (0 until figureLeft) to (0 until WORD_STAGE_DP)
            val first = film.at(650, "words_round_him_0")
            assertEquals(0xFF000060.toInt(), first.getColor(width / 2, WORD_STAGE_DP / 2), "he is in the middle")
            assertTrue(first.getColor(figureLeft - 4, 4) != 0xFF000060.toInt(), "and no wider than he is")
            val word = first.ink(upperRight.first, upperRight.second)!!
            assertTrue(word.brightest > 220, "the first word is up in full beside him: ${word.brightest}")
            assertTrue(first.ink(leftSide.first, leftSide.second) == null, "nothing on his left yet")

            val later = film.at(3000, "words_round_him_1")
            val same = later.ink(upperRight.first, upperRight.second)!!
            assertTrue(later.ink(leftSide.first, leftSide.second) != null, "the next has popped up on his left")
            assertTrue(same.brightest < word.brightest - 40, "while the first fades: ${word.brightest} then ${same.brightest}")
            assertTrue(abs(same.left - word.left) <= 2 && abs(same.right - word.right) <= 2 && abs(same.top - word.top) <= 2 && abs(same.bottom - word.bottom) <= 2, "where it was and the size it was, not going back: $word then $same")

            val last = film.at(3500, "words_round_him_2").ink(upperRight.first, upperRight.second)
            assertTrue(last == null || last.brightest < word.brightest * 0.4f, "and it has nearly gone: $last")
        } finally {
            scene.close()
        }
    }

    @Test fun heIsToldWhichWordIsBeingSaidSoThatHeCanActIt() {
        val words = listOf("dreamy" to "chill", "calm" to "calm", "open" to "wave").map { (word, look) -> FeelingWord(word, 0xFFFF0000.toInt(), look) }
        fun told(animate: Boolean, at: List<Long>): List<String?> {
            var saying: String? = null
            val scene = ImageComposeScene(width = width, height = WORD_STAGE_DP, density = Density(1f)) {
                A2Theme { WordsAround(words, animate, Modifier.fillMaxWidth()) { now -> saying = now?.look } }
            }
            try {
                val film = Film(scene)
                return at.map { film.at(it); saying }
            } finally {
                scene.close()
            }
        }
        // a new word every 2.4 seconds, and round again after the last
        assertEquals(listOf("chill", "chill", "calm", "wave", "chill"), told(animate = true, listOf(200, 2200, 2700, 5100, 7500)))
        assertEquals(listOf("chill", "chill"), told(animate = false, listOf(200, 5000)), "standing still it is the first word")
    }

    @Test fun theCardHasHimInTheMiddleWithTheWordsRoundHim() {
        val today = LocalDate.of(2026, 12, 8)
        val doses = List(8) { DoseOutcome("T$it", DoseState.TAKEN) }
        val record = (20 downTo 0).map { back ->
            dayVitality(today.minusDays(back.toLong()), today, doses, emptyList(), back == 0, goodHabits = if (back == 0) listOf("🧘 Meditating") else emptyList())
        }
        val poses = PoseLibrary.load(ResourcePoseSource)
        val scene = ImageComposeScene(width = 450, height = 640, density = Density(1f)) {
            A2Theme {
                CompositionLocalProvider(LocalPoseLibrary provides poses) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF0B0C10))) {
                        Box(Modifier.padding(20.dp).width(410.dp)) {
                            VitalityView(record, today, today, onPick = {}, onSettings = {}, animate = true, level = VitalityLevel.SUMMARY, record = record)
                        }
                    }
                }
            }
        }
        try {
            Film(scene).at(3000, "vitality_words_round_him")
        } finally {
            scene.close()
        }
    }
}
