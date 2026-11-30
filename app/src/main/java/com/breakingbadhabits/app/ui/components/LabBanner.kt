package com.breakingbadhabits.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.snapshot.LabSeed
import com.breakingbadhabits.app.ui.lab.BuildNotesViewModel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont

/**
 * BBH Lab's banner: one thin hazard stripe that's always there (a test build must never pass for
 * the real app). Tap it to expand the details and the Back to main / Switch build buttons, with
 * the build's notes beneath them: read from its PR when first expanded, then kept for the session.
 * The notes scroll inside a capped height, so the banner never covers the whole screen.
 * Never dismissable.
 */
@Composable
fun LabBanner(
    featureName: String,
    pr: Int?,
    seed: LabSeed,
    onBackToMain: () -> Unit,
    onSwitchBuild: () -> Unit,
    modifier: Modifier = Modifier,
    updateAvailable: Boolean = false,
    branch: String = "",
    notesVm: BuildNotesViewModel = hiltViewModel(),
) {
    var expanded by remember { mutableStateOf(false) }
    val allNotes by notesVm.notes.collectAsStateWithLifecycle()
    // Only on expanding, never per recomposition; the repository skips anything already loaded.
    LaunchedEffect(expanded, pr) {
        if (expanded && pr != null) notesVm.load(pr, branch)
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(Bbh.Hazmat).statusBarsPadding()
                .clickable { expanded = !expanded }.height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HazardBlock()
            Spacer(Modifier.width(8.dp))
            Text(
                "TEST" + (pr?.let { " #$it" } ?: "") + " · " + featureName,
                color = Color.Black, fontFamily = SystemFont, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (updateAvailable) {
                TextButton(onClick = onSwitchBuild, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("↑ Update", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, "Details",
                tint = Color.Black, modifier = Modifier.padding(end = 6.dp))
        }
        // The details open as a dark system panel under the stripe, labelled in hazard yellow so
        // it still reads as the test build's, and closed off by a full-width hazard stripe.
        AnimatedVisibility(expanded) {
            Column(Modifier.fillMaxWidth().background(Bbh.Surface1)) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.md),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Text("[ TEST BUILD ]", style = BbhType.Label, color = Bbh.Hazmat)
                    Text(featureName, style = BbhType.Title, color = Bbh.Text)
                    Text(
                        when (seed) {
                            LabSeed.REAL_PROGRESS -> "Testing environment. Started from a copy of your real progress; nothing here is saved."
                            else -> "Testing environment with sample data. Nothing here is saved."
                        },
                        style = BbhType.BodySmall, color = Bbh.Muted,
                    )
                    // Leaving the Lab lives here, behind a tap on the stripe, so it can't be hit by
                    // accident while reaching for the top of the screen.
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onBackToMain,
                            colors = ButtonDefaults.buttonColors(containerColor = Bbh.Hazmat, contentColor = Color.Black),
                        ) { Text("← Back to main") }
                        OutlinedButton(
                            onClick = onSwitchBuild,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Bbh.Hazmat),
                            border = BorderStroke(1.dp, Bbh.Hazmat.copy(alpha = .7f)),
                        ) { Text("Switch build") }
                    }
                    val maxNotes = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = maxNotes)
                            .clip(RoundedCornerShape(Radius.md)).background(Bbh.Surface2)
                            .verticalScroll(rememberScrollState()).padding(Space.md),
                    ) {
                        if (pr == null) {
                            Text("A local test build has no PR, so there are no notes.",
                                style = BbhType.Caption, color = Bbh.Muted)
                        } else {
                            BuildNotesView(
                                state = allNotes[pr],
                                color = Bbh.Text,
                                codeBackground = Bbh.Surface3,
                                onRetry = { notesVm.load(pr, branch) },
                            )
                        }
                    }
                }
                HazardStripe(Modifier.fillMaxWidth().height(6.dp))
            }
        }
    }
}

/** A short block of black-and-yellow stripes at the start of the bar. */
@Composable
private fun HazardBlock() {
    Canvas(Modifier.width(28.dp).height(36.dp).clipToBounds()) {
        val w = 7f * density
        var x = -size.height
        while (x < size.width) {
            drawPath(Path().apply {
                moveTo(x, size.height); lineTo(x + w, size.height)
                lineTo(x + w + size.height, 0f); lineTo(x + size.height, 0f); close()
            }, Color.Black)
            x += w * 2
        }
    }
}

/** Black-and-yellow stripes across the full width: the bottom edge of the open banner. */
@Composable
private fun HazardStripe(modifier: Modifier) {
    Canvas(modifier.background(Bbh.Hazmat).clipToBounds()) {
        val w = 7f * density
        var x = -size.height
        while (x < size.width) {
            drawPath(Path().apply {
                moveTo(x, size.height); lineTo(x + w, size.height)
                lineTo(x + w + size.height, 0f); lineTo(x + size.height, 0f); close()
            }, Color.Black)
            x += w * 2
        }
    }
}
