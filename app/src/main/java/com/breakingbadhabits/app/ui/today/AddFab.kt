@file:OptIn(ExperimentalFoundationApi::class)

package com.breakingbadhabits.app.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space

/**
 * Watches a list's scrolling and says whether the add button should show: it ducks out of the
 * way while scrolling down the list and comes back on any scroll up. Attach with
 * `Modifier.nestedScroll(watcher)` on the list's parent.
 */
class FabScrollWatcher : NestedScrollConnection {
    var visible by mutableStateOf(true)
        private set

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Negative y: the content moved up, so the finger is going down the list.
        when {
            consumed.y < -SLOP -> visible = false
            consumed.y > SLOP -> visible = true
            // At the top or bottom nothing more scrolls: pulling down at the top brings it back.
            available.y > SLOP -> visible = true
        }
        return Offset.Zero
    }

    private companion object {
        const val SLOP = 4f
    }
}

/**
 * The one way to add something on Today: a round + in the bottom right. Tap it for the two
 * choices (Quick task, New quest); press and hold it to jump straight to a quick task. Hides
 * while scrolling down so it never sits on a quest for long.
 */
@Composable
fun BoxScope.AddFab(
    visible: Boolean,
    onQuickTask: () -> Unit,
    onNewQuest: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    // Scrolled away while open: fold it up, so it doesn't come back already open.
    LaunchedEffect(visible) { if (!visible) open = false }
    val haptics = LocalHapticFeedback.current

    // A light scrim while the choices are out: a tap anywhere else closes them.
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = false },
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it * 2 } + fadeIn(),
        exit = slideOutVertically { it * 2 } + fadeOut(),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = Space.screen, bottom = Space.lg),
    ) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.md)) {
            AnimatedVisibility(
                open,
                enter = fadeIn() + scaleIn(initialScale = .8f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)),
                exit = fadeOut() + scaleOut(targetScale = .8f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)),
            ) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FabChoice("Quick task", "A one-off, with a due date or none", Icons.Filled.AddTask) {
                        open = false; onQuickTask()
                    }
                    FabChoice("New quest", "A habit that repeats", Icons.Filled.Add) {
                        open = false; onNewQuest()
                    }
                }
            }
            val turn by animateFloatAsState(if (open) 45f else 0f, label = "fab-turn")
            Box(
                Modifier.size(56.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Bbh.Primary)
                    .semantics {
                        contentDescription = if (open) "Close" else "Add"
                        onLongClick("Quick task") { onQuickTask(); true }
                    }
                    .combinedClickable(
                        onClick = { open = !open },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            open = false
                            onQuickTask()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, null, tint = Color(0xFF00222F), modifier = Modifier.size(28.dp).rotate(turn))
            }
        }
    }
}

/** One choice above the open + : a pill with a name, a short line under it, and an icon. */
@Composable
private fun FabChoice(label: String, hint: String, icon: ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.shadow(4.dp, shape).clip(shape).background(Bbh.Surface2).border(1.dp, Bbh.Outline, shape)
            .clickable(onClick = onClick)
            .padding(start = Space.lg, end = Space.md, top = Space.sm, bottom = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.End) {
            Text(label, style = BbhType.Body, fontWeight = FontWeight.SemiBold, color = Bbh.Text)
            Text(hint, style = BbhType.Caption, color = Bbh.Muted)
        }
        Spacer(Modifier.width(Space.md))
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Bbh.Primary.copy(alpha = .18f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Bbh.Primary, modifier = Modifier.size(22.dp)) }
    }
}
