package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.core.DaySummary
import com.breakingbadhabits.core.Redemption

/**
 * What is unusual about how the selected day is judged, shown above the quest list: it is
 * paused, a shield took its misses, or heat is high enough that it offers a redemption quest.
 * A normal day shows nothing.
 */
@Composable
fun DayStatusCards(day: DaySummary, isToday: Boolean, onResume: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (day.paused) {
            SystemPanel(Modifier.fillMaxWidth(), title = "PAUSED", accent = Bbh.Hazmat) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LabelWithInfo(
                        if (isToday) "Nothing is judged today" else "This day was paused",
                        if (isToday) "No heat, no XP lost, no broken streaks. Quests still pay XP."
                        else "Nothing in it was judged.",
                        Modifier.weight(1f), style = BbhType.BodySmall, infoTitle = "Paused",
                    )
                    if (isToday) OutlinedButton(onClick = onResume) { Text("Resume") }
                }
            }
        }
        if (day.shieldUsed) {
            SystemPanel(Modifier.fillMaxWidth(), title = "SHIELD USED", accent = Bbh.Crystal) {
                LabelWithInfo("🛡 A shield took this day", "No XP lost, no heat for the misses, streaks kept.",
                    style = BbhType.BodySmall, infoTitle = "Shield")
            }
        }
        day.redemption?.let { RedemptionCard(it, isToday) }
    }
}

@Composable
private fun RedemptionCard(quest: Redemption, isToday: Boolean) {
    val accent = if (quest.met) Bbh.Cash else Bbh.Heat
    SystemPanel(Modifier.fillMaxWidth(), title = "REDEMPTION QUEST", accent = accent) {
        val shown = quest.done.coerceAtMost(quest.needed)
        Text(
            when {
                quest.met && isToday -> "✓ Done. ${quest.coolsBy} extra heat burns off tonight."
                quest.met -> "✓ Met. It burned off ${quest.coolsBy} extra heat."
                isToday -> "You are running hot. Finish ${quest.needed} quests today to burn off ${quest.coolsBy} extra heat."
                else -> "Not met: $shown of ${quest.needed} quests finished."
            },
            fontWeight = if (isToday && !quest.met) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp,
        )
        MeterBar(shown.toFloat() / quest.needed, color = accent)
        Text("$shown / ${quest.needed} quests", color = Bbh.TextDim, fontSize = 12.sp)
    }
}
