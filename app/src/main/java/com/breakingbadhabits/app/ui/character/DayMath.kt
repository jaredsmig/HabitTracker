package com.breakingbadhabits.app.ui.character

import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.core.DayEnd
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.DayAudit
import com.breakingbadhabits.core.DayWorth
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Leveling
import java.text.NumberFormat

internal fun auditWhole(n: Long): String = NumberFormat.getIntegerInstance().format(n)

/** "+12", "−8", "0". */
internal fun auditSigned(n: Long): String = when {
    n > 0 -> "+" + auditWhole(n)
    n < 0 -> "−" + auditWhole(-n)
    else -> "0"
}

private fun percent(share: Double): String = "${Math.round(share * 100)}%"

/**
 * One day's full math: quests, share done, XP, heat and shields, from its [DayAudit]. The score
 * audit shows it under an expanded day; the Day summary shows it for the day picked on the
 * Stats calendar. One composable, so the two can't drift apart.
 */
@Composable
internal fun DayAuditMath(day: DayAudit) {
    Spacer(Modifier.height(Space.xxs))
    if (!day.finished) {
        Note("Today isn't over. Misses, cooling and any XP loss are worked out at ${DayEnd.label(GameClock.dayEndHour)}; this is the day so far.")
    }
    if (day.paused) Note("A pause day: nothing is judged, so no heat and no loss. What you did still pays.")

    Group("QUESTS") {
        Line("Due", "${day.questsDue}")
        Line("Done", "${day.questsDone}")
        if (day.questsSkipped > 0) Line("Skipped", "${day.questsSkipped}")
        if (day.questsSnoozed > 0) Line("Snoozed to the next day", "${day.questsSnoozed}")
        if (day.questsMissed > 0) Line("Missed", "${day.questsMissed}", Bbh.Danger)
        if (day.questsExcused > 0) Line("Excused (no data came in)", "${day.questsExcused}")
    }

    Group("SHARE DONE") {
        val share = day.doneShare
        if (share == null || day.judged == 0) {
            Line("Nothing was judged", "—")
        } else {
            Line("Judged", "${day.judged}")
            if (day.missed > 0) Line("Missed", "−${day.missed}", Bbh.Danger)
            if (day.skipped > 0) Line(
                if (day.skipped <= Ledger.CHEAP_SKIPS_PER_DAY) "Skipped (a third each)" else "Skipped (first ${Ledger.CHEAP_SKIPS_PER_DAY} a third, rest full)",
                "−${DayWorth.number(Ledger.skipWeight(day.skipped))}", Bbh.Warning,
            )
            Line("Done share (for losses)", percent(share), Bbh.Crystal, bold = true)
        }
    }

    val worth = DayWorth.of(day)
    Group("XP") {
        if (worth != null) {
            Line("A full day ${Leveling.GOOD_DAY_XP} ÷ ${worth.paidCount} counted", "${DayWorth.number(worth.xpEach)} each")
        }
        Line(
            if (worth != null) "Done: ${worth.paidDone} × ${DayWorth.number(worth.xpEach)}" +
                (if (day.skipped > 0 || day.snoozed > 0) " (skips, snoozes pay 0)" else "")
            else "Base: ${day.paidShare?.let { percent(it) } ?: "0%"} of ${Leveling.GOOD_DAY_XP}",
            auditSigned(day.baseXp),
        )
        if (day.perfectBonus > 0) Line("Perfect-day boost", auditSigned(day.perfectBonus), Bbh.Cash)
        if (day.taxXp > 0) Line("Heat tax (${day.taxPercent}%)", auditSigned(-day.taxXp), Bbh.Warning)
        if (day.milestoneXp > 0) Line("Milestones", auditSigned(day.milestoneXp), Bbh.Cash)
        if (day.decayXp > 0) Line("Weak day: XP lost", auditSigned(-day.decayXp), Bbh.Danger)
        Line("The day", auditSigned(day.netXp), bold = true)
        Line("Total", "${auditWhole(day.xpBefore)} → ${auditWhole(day.xpAfter)}")
        Line(
            "Level", if (day.levelAfter == day.levelBefore) "${day.levelAfter}" else "${day.levelBefore} → ${day.levelAfter}",
            if (day.levelAfter > day.levelBefore) Bbh.Primary else if (day.levelAfter < day.levelBefore) Bbh.Danger else Bbh.Text,
        )
    }

    Group("HEAT") {
        Line("Start of day", "${day.heatBefore}")
        if (worth != null && day.judged > 0) {
            Line("A blank day ${Ledger.HEAT_FOR_BLANK_DAY} ÷ ${day.judged} judged",
                "${DayWorth.number(worth.heatPerMiss)} a miss · ${DayWorth.number(worth.heatPerMiss / Ledger.SKIPS_PER_MISS)} a cheap skip")
        }
        Line(if (day.finished) "Added for misses and skips" else "Added for skips", "+${day.heatAdded}",
            if (day.heatAdded > 0) Bbh.Danger else Bbh.Text)
        if (day.heatSaved > 0) Line("Kept off by a shield", "${day.heatSaved}", Bbh.Crystal)
        if (day.heatCooled > 0) Line("Cooled overnight", "−${day.heatCooled}", Bbh.Success)
        if (day.heatCapped) Line("Held between 0 and ${Ledger.HEAT_MAX}", "")
        if (day.heatWiped) Line("Milestone reached: wiped to 0", "", Bbh.Success)
        Line("End of day", "${day.heatAfter}", bold = true)
    }

    if (day.shieldsBefore > 0 || day.shieldsAfter > 0 || day.shieldUsed || day.shieldEarned) {
        Group("SHIELDS") {
            if (day.shieldUsed) Line("Used: no loss, no heat for misses", "−1", Bbh.Crystal)
            if (day.shieldEarned) Line("Earned for strong days", "+1", Bbh.Crystal)
            Line("Banked", "${day.shieldsBefore} → ${day.shieldsAfter}")
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = BbhType.Caption, color = Bbh.Hazmat)
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Text(title, style = BbhType.Label, color = Bbh.Muted)
        content()
    }
}

@Composable
private fun Line(label: String, value: String, color: Color = Bbh.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = BbhType.BodySmall, color = if (bold) Bbh.Text else Bbh.Muted, modifier = Modifier.weight(1f),
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
        Text(value, style = BbhType.BodySmall, color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}
