package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.snapshot.LabSeed
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont

/**
 * The big hazard banner across the top of every BBH Lab screen. It can't be dismissed: the one
 * thing a test build must never be is mistaken for the real app.
 */
@Composable
fun LabBanner(
    featureName: String,
    pr: Int?,
    seed: LabSeed,
    onBackToMain: () -> Unit,
    onSwitchBuild: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(Bbh.Hazmat).statusBarsPadding()) {
        HazardStripes()
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "⚠ TEST LAB" + (pr?.let { " · PR #$it" } ?: ""),
                color = Color.Black, fontFamily = SystemFont, fontWeight = FontWeight.Bold,
                fontSize = 13.sp, letterSpacing = 2.sp,
            )
            Text(featureName, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                when (seed) {
                    LabSeed.REAL_PROGRESS -> "This is a testing environment. It started from a copy of your real progress — nothing you do here is saved."
                    else -> "This is a testing environment with sample data. Nothing you do here is saved."
                },
                color = Color.Black.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 15.sp,
            )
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
        }
        HazardStripes()
    }
}

@Composable
private fun HazardStripes() {
    Box(Modifier.fillMaxWidth().height(8.dp).background(Bbh.Hazmat)) {
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val w = 16f
            var x = -size.height
            while (x < size.width) {
                val p = Path().apply {
                    moveTo(x, size.height); lineTo(x + w, size.height)
                    lineTo(x + w + size.height, 0f); lineTo(x + size.height, 0f); close()
                }
                drawPath(p, Color.Black)
                x += w * 2
            }
            drawLine(Color.Black, Offset(0f, 0f), Offset(size.width, 0f), 1f)
        }
    }
}
