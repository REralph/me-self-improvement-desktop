package com.example.a2desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2desktop.logic.UvBasis
import com.example.a2desktop.logic.UvLookup
import com.example.a2desktop.logic.UvReading
import com.example.a2desktop.logic.UvTier
import java.time.LocalDate
import kotlin.math.roundToInt

/** How many coming evenings the Skin care card's list has with its title pressed. */
internal const val SKIN_AHEAD_ROWS = 7

/** The colour of a UV figure: the WHO bands (low below 3, moderate 3-5, high 6 and over). */
internal fun uvColor(tier: UvTier): Color = when (tier) {
    UvTier.LOW -> Color(0xFF9FD6A8)
    UvTier.MODERATE -> Color(0xFFF2C14E)
    UvTier.HIGH -> Color(0xFFFF7A6B)
}

/** The UV figure of a forecast day, or null when there is only the seasonal guess. */
internal fun uvFigure(reading: UvReading): Int? = reading.index?.takeIf { reading.basis == UvBasis.FORECAST }?.roundToInt()

/** The room a UV figure has after a row's date ("UV7"), the same on every row so the names line up. */
internal const val SKIN_UV_SLOT_DP = 28

/** Whether there is a forecast to show: the rows keep room for the figure only then (a town is chosen on the Skin care page, or the Kindle page's is used). */
internal fun uvKnown(uv: UvLookup, today: LocalDate): Boolean = (0L..2L).any { uvFigure(uv.on(today.plusDays(it))) != null }

/** A day's UV straight after its date on the Skin care rows, in its band's colour (2026-12-21: "I want it on after the date"). Blank for a day with no forecast. */
@Composable
internal fun UvSlot(reading: UvReading, modifier: Modifier = Modifier) {
    Box(modifier = modifier.width(SKIN_UV_SLOT_DP.dp), contentAlignment = Alignment.CenterStart) {
        uvFigure(reading)?.let { Text("UV$it", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = uvColor(reading.tier), maxLines = 1, softWrap = false) }
    }
}

