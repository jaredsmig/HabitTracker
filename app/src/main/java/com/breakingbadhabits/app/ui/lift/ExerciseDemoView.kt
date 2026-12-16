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

/** The drawings are line art on a light card, whatever the app theme (like Darebee's). */
private val Paper = Color(0xFFF4F3EF)
private val Ink = Color(0xFF1C1C1E)
private val Skin = Color(0xFFFFFFFF)
private val FarSkin = Color(0xFFE2E2E2)
private val Cloth = Color(0xFF9A9AA6)
private val FarCloth = Color(0xFFB8B8C2)
private val Shoe = Color(0xFF2E2E33)
private val Hair = Color(0xFF3A3A40)
private val Kit = Color(0xFF55555E)
private val Furniture = Color(0xFFB9B6AE)

/**
 * Exercise pictures in a line-art style: an outlined figure with some body to it (chest, shorts,
 * shoes, hair), drawn by the app from the poses in core [ExerciseDemos]. Each body part is a
 * rounded stroke; a figure is drawn outline first, then fill, so its joints blend into one shape.
 */
@Composable
fun DemoFigure(demo: Demo, pose: Pose, equipment: Equipment?, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = minOf(size.width / 100f, size.height / (100f - ExerciseDemos.TOP))
        val ox = (size.width - 100f * s) / 2f
        val oy = (size.height - (100f - ExerciseDemos.TOP) * s) / 2f
        fun at(p: Pt) = Offset(ox + p.x * s, oy + (p.y - ExerciseDemos.TOP) * s)
        fun cap(a: Pt, b: Pt, w: Float, color: Color) =
            drawLine(color, at(a), at(b), strokeWidth = w * s, cap = StrokeCap.Round)

        // Floor and furniture.
        cap(Pt(0f, ExerciseDemos.FLOOR + 1f), Pt(100f, ExerciseDemos.FLOOR + 1f), Furniture, 1.2f)
        demo.props.forEach { p -> p.parts.forEach { b -> cap(Pt(b.x0, b.y0), Pt(b.x1, b.y1), b.width, Furniture) } }

        val j = ExerciseDemos.joints(pose)
        demo.props.mapNotNull { it.anchor }.forEach { a ->
            cap(a, j.hand, 0.7f, Kit)
            drawCircle(Furniture, radius = 2.6f * s, center = at(a))
        }

        fun mix(a: Pt, b: Pt, t: Float) = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        fun toe(knee: Pt, foot: Pt): Pt {
            val dx = foot.x - knee.x
            val dy = foot.y - knee.y
            val len = kotlin.math.hypot(dx, dy).coerceAtLeast(0.01f)
            // The foot points forward from the ankle: the shin turned a quarter turn.
            return Pt(foot.x + dy / len * 5.5f, foot.y - dx / len * 5.5f)
        }
        val outline = 1.4f

        class Part(val a: Pt, val b: Pt, val w: Float, val color: Color)
        fun group(parts: List<Part>) {
            parts.forEach { cap(it.a, it.b, it.w + 2 * outline, Ink) }
            parts.forEach { cap(it.a, it.b, it.w, it.color) }
        }
        fun legs(knee: Pt, foot: Pt, skin: Color, cloth: Color) = listOf(
            Part(j.hip, knee, 8f, skin), Part(knee, foot, 6f, skin),
            Part(j.hip, mix(j.hip, knee, 0.55f), 9f, cloth), Part(foot, toe(knee, foot), 3.8f, Shoe),
        )
        fun arms(elbow: Pt, hand: Pt, skin: Color) = listOf(
            Part(j.shoulder, elbow, 5.6f, skin), Part(elbow, hand, 4.6f, skin), Part(hand, hand, 5.2f, skin),
        )

        // Far side first, greyed, then the body, then the near arm over it.
        group(legs(j.knee2, j.foot2, FarSkin, FarCloth) + arms(j.elbow2, j.hand2, FarSkin))
        group(
            legs(j.knee, j.foot, Skin, Cloth) + listOf(
                Part(j.hip, mix(j.hip, j.shoulder, 0.7f), 11.5f, Skin),
                Part(mix(j.hip, j.shoulder, 0.55f), j.shoulder, 13f, Skin),
                Part(j.hip, mix(j.hip, j.shoulder, 0.2f), 12f, Cloth),
                Part(j.shoulder, j.head, 4.4f, Skin),
                Part(j.head, j.head, 11.2f, Skin),
            )
        )
        // Hair on the back of the head: "up" for the head is along the torso.
        val up = Math.toDegrees(kotlin.math.atan2((j.head.y - j.shoulder.y).toDouble(), (j.head.x - j.shoulder.x).toDouble())).toFloat()
        val r = 5.6f * s
        drawArc(
            Hair, startAngle = up - 45f - 80f, sweepAngle = 160f, useCenter = true,
            topLeft = at(j.head) - Offset(r, r), size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
        )
        drawCircle(Ink, radius = r + 0.2f * s, center = at(j.head), style = Stroke(width = outline * s))
        group(arms(j.elbow, j.hand, Skin))
        drawWeight(equipment, at(j.hand), s)
    }
}

private fun DrawScope.drawWeight(equipment: Equipment?, hand: Offset, s: Float) {
    val o = Stroke(width = 1.3f * s)
    when (equipment) {
        Equipment.BARBELL, Equipment.EZ_BAR, Equipment.SMITH -> {
            drawCircle(Kit, radius = 7f * s, center = hand)
            drawCircle(Ink, radius = 7f * s, center = hand, style = o)
            drawCircle(Paper, radius = 1.6f * s, center = hand)
        }
        Equipment.DUMBBELL -> {
            drawLine(Ink, hand + Offset(-4.5f * s, 0f), hand + Offset(4.5f * s, 0f), strokeWidth = 1.8f * s)
            listOf(-4.5f, 4.5f).forEach { x ->
                drawRoundRect(Kit, topLeft = hand + Offset((x - 1.8f) * s, -3.4f * s),
                    size = androidx.compose.ui.geometry.Size(3.6f * s, 6.8f * s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s))
                drawRoundRect(Ink, topLeft = hand + Offset((x - 1.8f) * s, -3.4f * s),
                    size = androidx.compose.ui.geometry.Size(3.6f * s, 6.8f * s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s), style = o)
            }
        }
        Equipment.KETTLEBELL -> {
            drawCircle(Kit, radius = 4.5f * s, center = hand + Offset(0f, 5f * s))
            drawCircle(Ink, radius = 4.5f * s, center = hand + Offset(0f, 5f * s), style = o)
        }
        Equipment.CABLE, Equipment.MACHINE, Equipment.BAND -> {
            drawCircle(Kit, radius = 2f * s, center = hand)
            drawCircle(Ink, radius = 2f * s, center = hand, style = o)
        }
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
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.md)).background(Paper).padding(Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DemoFigure(demo, pose, equipment, Modifier.fillMaxWidth().height(height))
                Text(label, style = BbhType.Caption, color = Ink)
            }
        }
    }
}

/** A small round picture (the finish position) for lists, like Liftoff's. */
@Composable
fun DemoThumb(exerciseId: Long, equipment: Equipment?, size: Dp = 44.dp, onClick: (() -> Unit)? = null) {
    val demo = ExerciseDemos.demoFor(exerciseId)
    Box(
        Modifier.size(size).clip(CircleShape).background(Paper)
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
