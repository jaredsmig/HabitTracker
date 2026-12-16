package com.breakingbadhabits.app.ui.lift

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Demo
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.ExerciseDemos
import com.breakingbadhabits.core.Pose
import com.breakingbadhabits.core.Pt

/**
 * Darebee-style exercise pictures: a simple figure drawn by the app (the poses live in core
 * [ExerciseDemos]), shown as two pictures, start and finish.
 */
@Composable
fun DemoFigure(demo: Demo, pose: Pose, equipment: Equipment?, modifier: Modifier = Modifier) {
    val ink = Bbh.Text
    val faint = Bbh.Muted
    val prop = Bbh.Surface3
    val weight = Bbh.Primary
    Canvas(modifier) {
        val s = minOf(size.width / 100f, size.height / (100f - ExerciseDemos.TOP))
        val ox = (size.width - 100f * s) / 2f
        val oy = (size.height - (100f - ExerciseDemos.TOP) * s) / 2f
        fun at(p: Pt) = Offset(ox + p.x * s, oy + (p.y - ExerciseDemos.TOP) * s)
        fun line(a: Pt, b: Pt, color: Color, w: Float) =
            drawLine(color, at(a), at(b), strokeWidth = w * s, cap = StrokeCap.Round)

        // Floor and furniture.
        line(Pt(0f, ExerciseDemos.FLOOR + 1f), Pt(100f, ExerciseDemos.FLOOR + 1f), prop, 1.5f)
        demo.props.forEach { p -> p.parts.forEach { b -> line(Pt(b.x0, b.y0), Pt(b.x1, b.y1), prop, b.width) } }

        val j = ExerciseDemos.joints(pose)
        demo.props.mapNotNull { it.anchor }.forEach { a ->
            line(a, j.hand, faint, 0.8f)
            drawCircle(prop, radius = 2.5f * s, center = at(a))
        }
        // Far limbs first, fainter.
        line(j.hip, j.knee2, faint, 3.5f); line(j.knee2, j.foot2, faint, 3.5f)
        line(j.shoulder, j.elbow2, faint, 3f); line(j.elbow2, j.hand2, faint, 3f)
        // Body.
        line(j.hip, j.shoulder, ink, 4.5f)
        line(j.hip, j.knee, ink, 4f); line(j.knee, j.foot, ink, 4f)
        line(j.shoulder, j.elbow, ink, 3.5f); line(j.elbow, j.hand, ink, 3.5f)
        drawCircle(ink, radius = 5.5f * s, center = at(j.head))
        drawWeight(equipment, at(j.hand), s, weight)
    }
}

private fun DrawScope.drawWeight(equipment: Equipment?, hand: Offset, s: Float, color: Color) {
    when (equipment) {
        Equipment.BARBELL, Equipment.EZ_BAR, Equipment.SMITH ->
            drawCircle(color, radius = 6f * s, center = hand, style = Stroke(width = 2.5f * s))
        Equipment.DUMBBELL -> {
            drawLine(color, hand + Offset(-4f * s, 0f), hand + Offset(4f * s, 0f), strokeWidth = 2f * s)
            drawCircle(color, radius = 2.6f * s, center = hand + Offset(-4f * s, 0f))
            drawCircle(color, radius = 2.6f * s, center = hand + Offset(4f * s, 0f))
        }
        Equipment.KETTLEBELL -> drawCircle(color, radius = 4f * s, center = hand + Offset(0f, 4f * s))
        Equipment.CABLE, Equipment.MACHINE, Equipment.BAND ->
            drawCircle(color, radius = 2f * s, center = hand)
        else -> Unit
    }
}

/** Start and finish side by side. Nothing when the exercise has no pictures. */
@Composable
fun DemoPair(exerciseId: Long, equipment: Equipment?, height: Dp, modifier: Modifier = Modifier) {
    val demo = ExerciseDemos.demoFor(exerciseId) ?: return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf("Start" to demo.start, "Finish" to demo.end).forEach { (label, pose) ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.md)).background(Bbh.Surface2).padding(Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DemoFigure(demo, pose, equipment, Modifier.fillMaxWidth().height(height))
                Text(label, style = BbhType.Caption, color = Bbh.Muted)
            }
        }
    }
}

/** A small round picture (the finish position) for lists, like Liftoff's. */
@Composable
fun DemoThumb(exerciseId: Long, equipment: Equipment?, size: Dp = 44.dp, onClick: (() -> Unit)? = null) {
    val demo = ExerciseDemos.demoFor(exerciseId)
    Box(
        Modifier.size(size).clip(CircleShape).background(Bbh.Surface2)
            .let { if (onClick != null) it.clickable(onClickLabel = "How to do it", onClick = onClick) else it },
        contentAlignment = Alignment.Center,
    ) {
        if (demo != null) DemoFigure(demo, demo.end, equipment, Modifier.size(size - 6.dp))
        else Text("🏋️", style = BbhType.Body)
    }
}

/** The pictures, the steps and a link to form videos. Used in the how-to sheet and on the exercise page. */
@Composable
fun HowToContent(exerciseId: Long, name: String, equipment: Equipment?) {
    val context = LocalContext.current
    val steps = ExerciseDemos.steps(exerciseId)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        DemoPair(exerciseId, equipment, height = 150.dp)
        steps.forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("${i + 1}", Modifier.width(18.dp), style = BbhType.Body, color = Bbh.Primary, fontWeight = FontWeight.Bold)
                Text(step, style = BbhType.BodySmall, color = Bbh.Text)
            }
        }
        OutlinedButton(
            onClick = {
                val q = Uri.encode("$name proper form")
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q")))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("▶ Watch form videos") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HowToSheet(exerciseId: Long, name: String, equipment: Equipment?, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Bbh.Surface1) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(name, style = BbhType.Title, color = Bbh.Text)
            HowToContent(exerciseId, name, equipment)
        }
    }
}
