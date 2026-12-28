package com.example.a2desktop.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.example.a2desktop.link.CrashLog
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The widths the Calendar's side columns start with, and how far the handles on the lines can take them, in dp. */
const val DEFAULT_LEFT_COLUMN_DP = 300
const val DEFAULT_RIGHT_COLUMN_DP = 410
const val LEFT_COLUMN_MIN_DP = 260
const val LEFT_COLUMN_MAX_DP = 480
const val RIGHT_COLUMN_MIN_DP = 320
const val RIGHT_COLUMN_MAX_DP = 560

@Serializable
internal data class ColumnWidthFile(val left: Float = DEFAULT_LEFT_COLUMN_DP.toFloat(), val right: Float = DEFAULT_RIGHT_COLUMN_DP.toFloat())

/**
 * How wide the Calendar's two side columns are (2026-12-13: dragged by the handle at the top of the line on each side of the month grid, and kept). In `column-widths.json` in `%APPDATA%\a2-desktop`; [file] null keeps
 * it in memory (previews, tests).
 */
class ColumnWidthStore(private val file: File? = null) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val loaded = file?.let { f -> runCatching { json.decodeFromString<ColumnWidthFile>(f.readText()) }.getOrNull() } ?: ColumnWidthFile()

    var left by mutableFloatStateOf(loaded.left.coerceIn(LEFT_COLUMN_MIN_DP.toFloat(), LEFT_COLUMN_MAX_DP.toFloat()))
        private set
    var right by mutableFloatStateOf(loaded.right.coerceIn(RIGHT_COLUMN_MIN_DP.toFloat(), RIGHT_COLUMN_MAX_DP.toFloat()))
        private set

    /** Sets the widths while a handle is dragged (kept by [save] when it is let go). */
    fun resize(leftDp: Float = left, rightDp: Float = right) {
        left = leftDp.coerceIn(LEFT_COLUMN_MIN_DP.toFloat(), LEFT_COLUMN_MAX_DP.toFloat())
        right = rightDp.coerceIn(RIGHT_COLUMN_MIN_DP.toFloat(), RIGHT_COLUMN_MAX_DP.toFloat())
    }

    @Synchronized
    fun save() {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val temp = File(f.parentFile, f.name + ".tmp")
            temp.writeText(json.encodeToString(ColumnWidthFile(left, right)))
            Files.move(temp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { CrashLog.record("Couldn't save the column widths (column-widths.json)", it) }
    }

    companion object {
        /** The real file, next to the pairing in `%APPDATA%\a2-desktop`. */
        fun default(): ColumnWidthStore = ColumnWidthStore(File(File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "a2-desktop"), "column-widths.json"))
    }
}
