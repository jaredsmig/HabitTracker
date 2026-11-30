package com.breakingbadhabits.app.ui.components

import androidx.compose.animation.AnimatedVisibility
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
    Column(modifier.fillMaxWidth().background(Bbh.Hazmat).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.height(36.dp),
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
                TextButton(onClick = onSwitchBuild, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Text("↑ Update", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, "Details",
                tint = Color.Black, modifier = Modifier.padding(end = 6.dp))
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(featureName, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    when (seed) {
                        LabSeed.REAL_PROGRESS -> "Testing environment. Started from a copy of your real progress; nothing here is saved."
                        else -> "Testing environment with sample data. Nothing here is saved."
                    },
                    color = Color.Black.copy(alpha = .8f), fontSize = 12.sp, lineHeight = 15.sp,
                )
                // Leaving the Lab lives here, behind a tap on the stripe, so it can't be hit by
                // accident while reaching for the top of the screen.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onBackToMain,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Bbh.Hazmat),
                    ) { Text("← Back to main") }
                    OutlinedButton(
                        onClick = onSwitchBuild,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black),
                    ) { Text("Switch build") }
                }
                val maxNotes = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
                Column(
                    Modifier.fillMaxWidth().heightIn(max = maxNotes).verticalScroll(rememberScrollState())
                        .padding(top = 6.dp),
                ) {
                    if (pr == null) {
                        Text("A local test build has no PR, so there are no notes.",
                            color = Color.Black.copy(alpha = .8f), fontSize = 12.sp)
                    } else {
                        BuildNotesView(
                            state = allNotes[pr],
                            color = Color.Black,
                            codeBackground = Color.Black.copy(alpha = .12f),
                            onRetry = { notesVm.load(pr, branch) },
                        )
                    }
                }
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
