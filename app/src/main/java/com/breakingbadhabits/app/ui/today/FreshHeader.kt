@file:OptIn(ExperimentalFoundationApi::class)

package com.breakingbadhabits.app.ui.today

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.ui.components.Avatar
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.syncAgo
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space

/**
 * The top of Today under the Fresh design: one block instead of the player card, the sync line
 * and the day header. The day's name with level, rank, progress and XP on one line under it;
 * sync, all quests and hide-done as icons; one bar for the day; and only the chips that say
 * something about tonight. Tap the sync icon to sync, press and hold it for the sync details.
 */
@Composable
internal fun FreshHeader(
    title: String,
    game: GameState,
    done: Int,
    due: Int,
    xp: Long,
    share: Double?,
    lost: Long,
    sync: SyncStatus?,
    onSync: () -> Unit,
    onSyncDetails: () -> Unit,
    hideCompleted: Boolean,
    onToggleHide: () -> Unit,
    onAllQuests: (() -> Unit)?,
    onWhy: () -> Unit,
) {
    val ledger = game.ledger
    Column(Modifier.padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Bbh.Surface2), contentAlignment = Alignment.Center) {
                Avatar(ledger.rank, size = 40.dp)
            }
            Spacer(Modifier.width(Space.md))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.sm))
                    .clickable(onClickLabel = "How today scores", onClick = onWhy),
            ) {
                Text(title, style = BbhType.ScreenTitle, fontSize = 26.sp, lineHeight = 30.sp, color = Bbh.Text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "LV ${ledger.level.level} ${ledger.rank.title} · $done of $due · $xp XP ⓘ",
                    style = BbhType.Caption, color = Bbh.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (sync != null) SyncIcon(sync, onSync, onSyncDetails)
            if (onAllQuests != null) {
                IconButton(onClick = onAllQuests) {
                    Icon(Icons.AutoMirrored.Filled.List, "All quests", tint = Bbh.Muted)
                }
            }
            IconButton(onClick = onToggleHide) {
                Icon(
                    if (hideCompleted) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    if (hideCompleted) "Show done quests" else "Hide done quests",
                    tint = if (hideCompleted) Bbh.Hazmat else Bbh.Muted,
                )
            }
        }
        // The bar is the share the XP comes from, so it and the XP always agree.
        if (due > 0) MeterBar((share ?: (done.toDouble() / due)).toFloat(), color = Bbh.Success, height = 6.dp)

        // Only what matters tonight, on one line that scrolls sideways if it must.
        val heat = ledger.heatLevel
        val chips = buildList<Pair<String, androidx.compose.ui.graphics.Color>> {
            if (ledger.heat > 0) add("Heat ${ledger.heat}" to heatColor(heat))
            if (ledger.pendingHeat > 0) add("+${ledger.pendingHeat} heat tonight" to Bbh.Hazmat)
            if (ledger.tonightLoss > 0) add("−${ledger.tonightLoss} XP tonight" to Bbh.Danger)
            if (lost > 0) add("−$lost XP lost" to Bbh.Danger)
            if (ledger.cleanStreak > 0) add("🔥 ${ledger.cleanStreak} clean" to Bbh.Rust)
            ledger.rules.shieldChip(ledger.shields, ledger.shieldProgress)?.let { add(it to Bbh.Crystal) }
        }
        if (chips.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs)) {
                chips.forEach { (text, color) -> Chip(text, color) }
            }
        }
        sync?.error?.let {
            Text(it, color = Bbh.Hazmat, style = BbhType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onSyncDetails))
        }
    }
}

/** Sync as an icon with how long ago underneath. Tap: sync now. Press and hold: sync details. */
@Composable
private fun SyncIcon(sync: SyncStatus, onSync: () -> Unit, onDetails: () -> Unit) {
    Column(
        Modifier.size(width = 48.dp, height = 48.dp).clip(CircleShape)
            .combinedClickable(
                onClickLabel = "Sync now", onClick = { if (!sync.busy) onSync() },
                onLongClickLabel = "Sync details", onLongClick = onDetails,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Refresh, contentDescription = null,
            tint = if (sync.busy) Bbh.Primary else Bbh.Muted, modifier = Modifier.size(20.dp))
        Text(
            when {
                sync.busy -> "…"
                else -> sync.oldestAt?.let { syncAgo(it).removeSuffix(" ago") } ?: "never"
            },
            fontSize = 9.sp, lineHeight = 10.sp, color = Bbh.Muted, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}
