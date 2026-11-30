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
import kotlin.math.abs

/** One reward to show. [id] makes back-to-back identical rewards still re-trigger. */
data class Reward(val id: Long, val name: String, val emoji: String, val xp: Long, val done: Boolean)

/**
 * Quest-progress rewards, in whichever style Settings picked. Drawn over the screen inside a Box;
 * the caller clears [reward] after a moment.
 */
@Composable
fun BoxScope.RewardPopup(reward: Reward?, style: PopupStyle) {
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
        ) { SystemCard(shown) }
        PopupStyle.MINIMAL -> AnimatedVisibility(
            visible = reward != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        ) { MinimalPill(shown) }
    }
}

private fun xpText(xp: Long) = (if (xp >= 0) "+" else "−") + abs(xp) + " XP"

@Composable
private fun SystemCard(r: Reward) {
    val shape = RoundedCornerShape(12.dp)
    val accent = if (r.xp >= 0) Bbh.Crystal else Bbh.TextDim
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(12.dp, shape)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Bbh.SurfaceHigh, Bbh.Surface)))
            .border(1.dp, accent.copy(alpha = .7f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Bbh.Background)
                .border(1.dp, accent.copy(alpha = .5f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(r.emoji, fontSize = 20.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                when {
                    r.xp < 0 -> "UNDONE"
                    r.done -> "QUEST CLEARED"
                    else -> "PROGRESS"
                },
                color = accent, fontFamily = SystemFont, fontSize = 11.sp, letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(r.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(xpText(r.xp), color = accent, fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFamily = SystemFont)
    }
}

@Composable
private fun MinimalPill(r: Reward) {
    Text(
        "${xpText(r.xp)} · ${r.name}",
        color = if (r.xp >= 0) Bbh.Crystal else Bbh.TextDim,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Bbh.SurfaceHigh)
            .border(1.dp, Bbh.Outline, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
