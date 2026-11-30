package com.breakingbadhabits.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont

/**
 * One thing to announce. [id] makes back-to-back identical ones still re-trigger.
 *
 * @param header the small caps line ("QUEST CLEARED", "SKIPPED")
 * @param amount the big figure on the right ("+25 XP"), or null
 * @param undoable whether to offer Undo for the action that caused it
 * @param detail where it came from, in small print ("+20 XP · quest done · −15% heat tax"), or null
 */
data class Reward(
    val id: Long,
    val header: String,
    val name: String,
    val emoji: String,
    val amount: String?,
    val positive: Boolean,
    val undoable: Boolean,
    val detail: String? = null,
)

/**
 * Quest-progress rewards, in whichever style Settings picked. Drawn over the screen inside a Box;
 * the caller clears [reward] after a moment.
 */
@Composable
fun BoxScope.RewardPopup(reward: Reward?, style: PopupStyle, onUndo: () -> Unit) {
    // Keep the last reward around so the exit animation has something to show.
    var last by remember { mutableStateOf<Reward?>(null) }
    if (reward != null) last = reward
    val shown = last ?: return

    when (style) {
        PopupStyle.OFF -> Unit
        PopupStyle.SYSTEM_CARD -> AnimatedVisibility(
            visible = reward != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 8.dp),
        ) { SystemCard(shown, onUndo) }
        PopupStyle.MINIMAL -> AnimatedVisibility(
            visible = reward != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        ) { MinimalPill(shown, onUndo) }
    }
}

@Composable
private fun SystemCard(r: Reward, onUndo: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val accent = if (r.positive) Bbh.Crystal else Bbh.TextDim
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(12.dp, shape)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Bbh.SurfaceHigh, Bbh.Surface)))
            .border(1.dp, accent.copy(alpha = .7f), shape)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Bbh.Background)
                .border(1.dp, accent.copy(alpha = .5f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(r.emoji, fontSize = 20.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.header, color = accent, fontFamily = SystemFont, fontSize = 11.sp, letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold)
            Text(r.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            r.detail?.let {
                Text(it, color = Bbh.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        r.amount?.let {
            Text(it, color = accent, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = SystemFont)
        }
        if (r.undoable) {
            TextButton(onClick = onUndo) { Text("Undo", color = Bbh.Hazmat, fontWeight = FontWeight.Bold) }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun MinimalPill(r: Reward, onUndo: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Bbh.SurfaceHigh)
            .border(1.dp, Bbh.Outline, RoundedCornerShape(50))
            .padding(start = 14.dp, end = if (r.undoable) 2.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            listOfNotNull(r.amount ?: r.header.lowercase(), r.name, r.detail?.substringAfter(" · ")).joinToString(" · "),
            color = if (r.positive) Bbh.Crystal else Bbh.TextDim, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 6.dp).weight(1f, fill = false),
        )
        if (r.undoable) TextButton(onClick = onUndo) { Text("Undo", color = Bbh.Hazmat, fontSize = 13.sp) }
    }
}
