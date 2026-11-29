package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.core.Rank

/**
 * The player, drawn rather than pictured: an original cartoon chemistry teacher whose look
 * changes with rank — hair goes, the goatee comes in, the hat goes on, the lenses go dark.
 */
@Composable
fun Avatar(rank: Rank, modifier: Modifier = Modifier, size: Dp = 160.dp) {
    Canvas(modifier.size(size)) { drawAvatar(rank) }
}

private val Skin = Color(0xFFE9C4A0)
private val SkinShade = Color(0xFFD4A982)
private val HairColor = Color(0xFF6B5B4B)
private val Beard = Color(0xFF5A4A3C)
private val HatBlack = Color(0xFF15171A)

private fun DrawScope.drawAvatar(rank: Rank) {
    val s = size.minDimension
    fun x(f: Float) = f * s
    val r = rank.ordinal

    // Backdrop: desert → lab yellow → crystal night.
    val bg = when {
        rank == Rank.SUPERLAB -> listOf(Color(0xFF6E5A0A), Color(0xFF1A1505))
        r >= Rank.EMPIRE.ordinal -> listOf(Color(0xFF1B4A63), Color(0xFF05121A))
        r >= Rank.RISING.ordinal -> listOf(Color(0xFF7A4A2A), Color(0xFF1A0F08))
        else -> listOf(Color(0xFFB98B55), Color(0xFF3A2A18))
    }
    drawCircle(Brush.radialGradient(bg, center = Offset(x(.5f), x(.42f)), radius = x(.6f)), radius = x(.5f))

    if (rank == Rank.SAY_MY_NAME || rank == Rank.THE_ONE_WHO_KNOCKS) {
        drawCircle(Color(0xFF5CC8F5).copy(alpha = .25f), radius = x(.48f), style = Stroke(x(.02f)))
    }

    // Body
    val bodyColor = when (rank) {
        Rank.MR_WHITE -> Color(0xFFCDB98E)
        Rank.DESERT_COOK -> Color(0xFF5E7B3B)
        Rank.RISING -> Color(0xFF4A4F55)
        Rank.HEISENBERG -> Color(0xFF2B2E31)
        Rank.SUPERLAB -> Color(0xFFF2C200)
        Rank.EMPIRE -> Color(0xFF1C1F24)
        else -> Color(0xFF141618)
    }
    val body = Path().apply {
        moveTo(x(.12f), x(1f))
        cubicTo(x(.14f), x(.80f), x(.30f), x(.74f), x(.5f), x(.74f))
        cubicTo(x(.70f), x(.74f), x(.86f), x(.80f), x(.88f), x(1f))
        close()
    }
    drawPath(body, bodyColor)
    // Neck + collar
    drawRect(SkinShade, Offset(x(.44f), x(.62f)), Size(x(.12f), x(.14f)))
    val collar = Path().apply {
        moveTo(x(.40f), x(.75f)); lineTo(x(.5f), x(.86f)); lineTo(x(.60f), x(.75f))
        lineTo(x(.56f), x(.74f)); lineTo(x(.5f), x(.80f)); lineTo(x(.44f), x(.74f)); close()
    }
    drawPath(collar, if (rank == Rank.MR_WHITE) Color(0xFFF4F1E8) else Color(0xFF3A3D40))
    if (rank == Rank.EMPIRE) {
        drawPath(Path().apply {
            moveTo(x(.48f), x(.80f)); lineTo(x(.52f), x(.80f)); lineTo(x(.54f), x(.97f)); lineTo(x(.46f), x(.97f)); close()
        }, Color(0xFF6E1F2A))
    }

    // Ears + head
    drawOval(Skin, Offset(x(.29f), x(.40f)), Size(x(.06f), x(.10f)))
    drawOval(Skin, Offset(x(.65f), x(.40f)), Size(x(.06f), x(.10f)))
    drawOval(Skin, Offset(x(.32f), x(.22f)), Size(x(.36f), x(.44f)))

    // Hair: a teacher's thinning crop until the head gets shaved.
    if (r < Rank.RISING.ordinal) {
        val hair = Path().apply {
            moveTo(x(.32f), x(.42f))
            cubicTo(x(.30f), x(.24f), x(.42f), x(.19f), x(.5f), x(.20f))
            cubicTo(x(.60f), x(.19f), x(.70f), x(.24f), x(.68f), x(.42f))
            lineTo(x(.66f), x(.42f))
            cubicTo(x(.66f), x(.30f), x(.58f), x(.25f), x(.5f), x(.255f))
            cubicTo(x(.42f), x(.25f), x(.34f), x(.30f), x(.34f), x(.42f))
            close()
        }
        drawPath(hair, HairColor)
    } else {
        // Stubble shadow at the temples.
        drawOval(SkinShade.copy(alpha = .6f), Offset(x(.325f), x(.33f)), Size(x(.04f), x(.10f)))
        drawOval(SkinShade.copy(alpha = .6f), Offset(x(.635f), x(.33f)), Size(x(.04f), x(.10f)))
    }

    // Eyes + glasses
    val dark = r >= Rank.THE_ONE_WHO_KNOCKS.ordinal
    val lensY = x(.405f)
    listOf(x(.355f), x(.53f)).forEach { lx ->
        if (!dark) drawCircle(Color(0xFF2A2420), radius = x(.014f), center = Offset(lx + x(.058f), lensY + x(.035f)))
        drawRoundRect(
            if (dark) Color(0xFF0B0C0E) else Color.White.copy(alpha = .18f),
            Offset(lx, lensY), Size(x(.115f), x(.07f)), CornerRadius(x(.015f)),
        )
        drawRoundRect(Color(0xFF1E1E1E), Offset(lx, lensY), Size(x(.115f), x(.07f)), CornerRadius(x(.015f)),
            style = Stroke(x(.012f)))
    }
    drawLine(Color(0xFF1E1E1E), Offset(x(.47f), lensY + x(.025f)), Offset(x(.53f), lensY + x(.025f)), x(.012f))

    // Nose shadow
    drawLine(SkinShade, Offset(x(.5f), x(.48f)), Offset(x(.49f), x(.535f)), x(.012f))

    // Mustache always; goatee once Heisenberg starts showing.
    val mustache = Path().apply {
        moveTo(x(.42f), x(.575f))
        cubicTo(x(.45f), x(.55f), x(.55f), x(.55f), x(.58f), x(.575f))
        lineTo(x(.56f), x(.585f))
        cubicTo(x(.53f), x(.57f), x(.47f), x(.57f), x(.44f), x(.585f))
        close()
    }
    drawPath(mustache, Beard)
    if (r >= Rank.RISING.ordinal) {
        val goatee = Path().apply {
            moveTo(x(.43f), x(.58f))
            lineTo(x(.44f), x(.64f))
            cubicTo(x(.46f), x(.67f), x(.54f), x(.67f), x(.56f), x(.64f))
            lineTo(x(.57f), x(.58f))
            lineTo(x(.55f), x(.6f))
            cubicTo(x(.53f), x(.62f), x(.47f), x(.62f), x(.45f), x(.6f))
            close()
        }
        drawPath(goatee, Beard)
    }
    drawLine(Color(0xFF8A5A4A), Offset(x(.465f), x(.6f)), Offset(x(.535f), x(.6f)), x(.01f))

    // The hat.
    val hat = rank == Rank.HEISENBERG || r >= Rank.EMPIRE.ordinal
    if (hat) {
        val crown = Path().apply {
            moveTo(x(.34f), x(.27f)); lineTo(x(.37f), x(.11f))
            cubicTo(x(.45f), x(.085f), x(.55f), x(.085f), x(.63f), x(.11f))
            lineTo(x(.66f), x(.27f)); close()
        }
        drawPath(crown, HatBlack)
        drawRect(Color(0xFF2E3136), Offset(x(.345f), x(.225f)), Size(x(.31f), x(.03f)))
        drawOval(HatBlack, Offset(x(.20f), x(.245f)), Size(x(.60f), x(.065f)))
    }

    if (rank == Rank.SAY_MY_NAME) {
        listOf(Offset(x(.16f), x(.22f)), Offset(x(.84f), x(.30f)), Offset(x(.12f), x(.62f)), Offset(x(.86f), x(.66f)))
            .forEach { c ->
                val d = x(.035f)
                drawPath(Path().apply {
                    moveTo(c.x, c.y - d); lineTo(c.x + d * .6f, c.y); lineTo(c.x, c.y + d); lineTo(c.x - d * .6f, c.y); close()
                }, Color(0xFF5CC8F5))
            }
    }
}
