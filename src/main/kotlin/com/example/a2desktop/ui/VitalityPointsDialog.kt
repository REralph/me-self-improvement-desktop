package com.example.a2desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.a2desktop.logic.BAD_HABIT_DAMAGE
import com.example.a2desktop.logic.BONUS_POINTS
import com.example.a2desktop.logic.CHORE_WEIGHT
import com.example.a2desktop.logic.FREE_MISSES
import com.example.a2desktop.logic.FREE_MISS_DAYS
import com.example.a2desktop.logic.GOOD_HABIT_POINTS
import com.example.a2desktop.logic.GYM_POWER_UP
import com.example.a2desktop.logic.SKIN_WEIGHT
import com.example.a2desktop.logic.STREAK_CAP_DAYS
import com.example.a2desktop.logic.STREAK_STEP_POINTS
import com.example.a2desktop.logic.consistencyCap
import com.example.a2desktop.logic.escalated
import com.example.a2desktop.logic.VITALITY_DAYS
import com.example.a2desktop.logic.VITALITY_RECENT_DAYS
import com.example.a2desktop.logic.VitalityBand
import com.example.a2desktop.logic.VITAMIN_WEIGHT

/**
 * The "How points work" window of the Vitality card (the ? button): what a day is worth and how it is shared out, what takes points off and what puts them back, the allowance
 * for the odd miss, what each colour of square is worth and how the rank follows. Every number in it is read from the same constants the card scores with, so the window cannot
 * say one thing while the card does another. (Window PC1.15.9, Close PC1.15.9.100.)
 */
@Composable
internal fun VitalityPointsDialog(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("💙 How points work") },
        text = {
            Column(modifier = Modifier.devRef("1.15.9", "Points window", window = true).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading("The score")
                Text(
                    "Under the picture are the points as lines, out of what each stretch of days could have given: a full day is 100 (🏋️ 🧘 🤸 go on top of it), so Today is out of 100, 3 days out of 300 and 7 days out of 700. Green is what you earned, red goes back by what bad habits took off, and the total is at the right. The fourth line goes through a Month (out of 3,000), 3 months (out of 9,000) and All — every day since the record began, so it keeps climbing — each time you press it (kept for next time).",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Today counts only what you have really done so far: a vitamin still to take, or tonight's skin care, earns nothing until you tick it (the card says how many points are still to earn).",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    "A day with no record (before you began ticking) isn't counted against you: it adds nothing to the number or to what it is out of.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                Heading("On the Calendar")
                Text(
                    "Every day shows its total: the points it banked — 100 is a full day, and 🏋️ 🧘 🤸 can take it over (today: so far). Press a day and the Vitality card shows its total at the top, what earned points (green) and what lost them (red), and the score added up to that day.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Heading("Where the points go")
                Text(
                    "Under the score the card lists, for the last $VITALITY_RECENT_DAYS days, what earned points (▲ gaining) and what lost them (▼ losing: what was missed, and what the bad habits cost), biggest first, with how many days each happened on.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Heading("His moods")
                Text(
                    "His mood follows the average points a day over the last $VITALITY_RECENT_DAYS days: " + VitalityBand.entries.reversed().joinToString("  ") { "${it.emoji} ${it.min}+" } + ". He stays in one pose and goes greyer when it is low. What was recorded on the selected day shows around him, and a few words say how that feels.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Heading("Every day is worth 100 points")
                Text("The 100 is shared out between what was on that day:", style = MaterialTheme.typography.bodySmall)
                PartRow("💊", "Vitamins & supplements", "$VITAMIN_WEIGHT", "the share of the day's doses you took")
                PartRow("🧴", "Skin care", "$SKIN_WEIGHT", "evenings with products on only; done when you tick it")
                PartRow("🔁", "Recurring things", "$CHORE_WEIGHT", "bed sheets, water change, haircut…: on time = all, late = half, not done = none")
                Text(
                    "What wasn't on a day gives its share to the rest: a day of only vitamins is still worth 100.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )

                Heading("Then")
                Text("On top of the 100, as not every day has them: ⚡ a gym day +$GYM_POWER_UP, 🧘 🤸 +$GOOD_HABIT_POINTS each.", style = MaterialTheme.typography.bodySmall)
                Text("💥 A bad habit costs its points (−$BAD_HABIT_DAMAGE usually)    🌟 Any other good habit earns its points within the 100 — the ⚙ gives each habit its own", style = MaterialTheme.typography.bodySmall)
                Text("⏳ Under a minus one on the Record you can set a break: do it before the break is over and it costs its points; wait it out and it costs 0. 🍷 always costs.", style = MaterialTheme.typography.bodySmall)
                Text("⭐ Each bonus thing you do (massage, sauna…): +$BONUS_POINTS — never required, never missed (the ✎ changes them)", style = MaterialTheme.typography.bodySmall)

                Heading("Repeat it and it grows")
                Text("Do the same thing again within a week and it counts for more: the first time ×1, the second ×2, the third ×3. Small things stop at ×3; things worth 12 points or more climb to ×4, and 20 or more to ×5.", style = MaterialTheme.typography.bodySmall)
                GrowRow("🏋️", "Gym day", steps(GYM_POWER_UP))
                GrowRow("🛑", "A bad habit", steps(-BAD_HABIT_DAMAGE))
                GrowRow("☁️", "Each day in a row", (1..STREAK_CAP_DAYS).joinToString(" → ") { "+${it * STREAK_STEP_POINTS}" } + " …")

                Heading("The allowance")
                Text(
                    "Each thing (each vitamin, the skin care, each recurring thing) can be missed $FREE_MISSES times in any $FREE_MISS_DAYS days (two months) for free — shown as “Excused”.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Heading("The small portraits")
                Text(
                    "Beside him are two small portraits: at the top left how he was a week ago, at the bottom right how he COULD be if the biggest things the week lost were put right — the card lists them under “What to change”, with the points a week each would give back.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.devRef("1.15.9.100", "Close button")) { Text("Close") } },
    )
}

/** The figures for each time up to the ceiling, as the card works them out: +10 → +20 → +30. */
internal fun steps(usual: Int): String = (0 until consistencyCap(usual)).joinToString(" → ") { i -> escalated(usual, i).let { if (it < 0) "−${-it}" else "+$it" } }

/** One thing that grows with repeats: its emoji and name, and the figures for each time. */
@Composable
private fun GrowRow(emoji: String, name: String, figures: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(emoji, style = MaterialTheme.typography.bodyMedium)
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(figures, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = VitalityBlue, modifier = Modifier.padding(top = 6.dp))
}

/** One part of the day: its emoji, name and points, and a line saying how it is earned. */
@Composable
private fun PartRow(emoji: String, name: String, points: String, how: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(emoji, style = MaterialTheme.typography.bodyMedium)
        Column(modifier = Modifier.weight(1f)) {
            Text("$name — $points", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(how, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
