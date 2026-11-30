package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space

/**
 * One line about syncing: "⚡ Synced 3m ago", a Sync button, and the error if there is one. The
 * details (what each source sent) live in Settings → Sync & connections; tapping the line goes
 * there.
 */
@Composable
fun QuickSyncLine(sync: SyncStatus, onSync: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Radius.md)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Bbh.Surface1).border(1.dp, Bbh.Outline, shape)
            .clickable(onClickLabel = "Sync details", onClick = onOpen)
            .padding(start = Space.md, end = Space.xs, top = Space.xxs, bottom = Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val phase = sync.phase
            if (phase != null) {
                Text("⟳ $phase", color = Bbh.Primary, style = BbhType.Caption, fontWeight = FontWeight.Bold, maxLines = 1)
            } else {
                Text("⚡ " + (sync.oldestAt?.let { "Synced " + syncAgo(it) } ?: "Not synced yet"),
                    color = Bbh.Muted, style = BbhType.Caption, maxLines = 1)
            }
            sync.error?.let {
                Text(it, color = Bbh.Hazmat, style = BbhType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        TextButton(onClick = onSync, enabled = !sync.busy) {
            Icon(Icons.Filled.Refresh, null, tint = if (sync.busy) Bbh.Muted else Bbh.Primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.xs))
            Text(if (sync.busy) "Syncing" else "Sync", color = if (sync.busy) Bbh.Muted else Bbh.Primary)
        }
    }
}

/** "just now", "3m ago", "2h ago", "4d ago". */
fun syncAgo(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}
