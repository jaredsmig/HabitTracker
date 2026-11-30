package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont

/** A "system window": dark panel, thin crystal-blue frame, optional [SYSTEM] header. */
@Composable
fun SystemPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    accent: Color = Bbh.Crystal,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(Bbh.Surface)
            .border(1.dp, accent.copy(alpha = 0.55f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null) {
            Text(
                "[ $title ]",
                color = accent,
                fontFamily = SystemFont,
                fontSize = 12.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        content()
    }
}

/** A periodic-table tile: number top-left, big symbol, label underneath. */
@Composable
fun ElementTile(
    symbol: String,
    number: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    value: String? = null,
) {
    Box(
        modifier
            .size(size)
            .background(Brush.verticalGradient(listOf(Bbh.ElementGreen, Bbh.ElementGreenDark)), RoundedCornerShape(4.dp))
            .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(4.dp)
    ) {
        Text("$number", color = Color.White, fontSize = (size.value / 7).sp, modifier = Modifier.align(Alignment.TopStart))
        if (value != null) {
            Text(value, color = Color.White, fontSize = (size.value / 7).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd))
        }
        Text(symbol, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value / 2.6).sp,
            modifier = Modifier.align(Alignment.Center))
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = (size.value / 8).sp,
            modifier = Modifier.align(Alignment.BottomCenter), maxLines = 1)
    }
}

/** Thin progress bar in crystal blue. */
@Composable
fun MeterBar(fraction: Float, modifier: Modifier = Modifier, color: Color = Bbh.Crystal, height: Dp = 8.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(Bbh.SurfaceHigh)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.6f), color)))
        )
    }
}

/** A small rounded label, e.g. a heat level or "⚡ auto". */
@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontFamily = SystemFont,
        modifier = modifier
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** "Br" "Ba" styled title: Breaking Bad Habits with two element tiles. */
@Composable
fun Logo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ElementTile("Br", 35, "", size = 34.dp)
        Text("eaking ", color = Bbh.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        ElementTile("Ba", 56, "", size = 34.dp)
        Text("d Habits", color = Bbh.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
