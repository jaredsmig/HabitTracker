package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.Difficulty
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Leveling
import com.breakingbadhabits.core.Milestones
import com.breakingbadhabits.core.PenaltyRules
import com.breakingbadhabits.core.Rank

/** The rules of the game in plain words. Numbers come from the code, so they can't go stale. */
@Composable
fun GameGuideDialog(rules: PenaltyRules, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        title = { Text("How it works") },
        containerColor = Bbh.Surface1,
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Section("Quests", "Your habits. Tap the circle on the right, or swipe right, to check one off. Tap " +
                    "anywhere else on a quest to open it up: its streak, the last five weeks, and every action.")
                Section("XP", xpText())
                Section("Levels and ranks", levelsText())
                Section("Streaks", "Doing the same quest on consecutive days builds its streak. A streak is for " +
                    "pride: it doesn't change what a quest pays. A skip never adds to it. Each quest gets " +
                    "${Ledger.FREE_SKIPS_PER_WEEK} skip a week (Monday to Sunday) that holds the streak; a second " +
                    "skip that week, or skipping it twice in a row, resets it to 0.")
                Section("Perfect day", "Everything judged that day done. It pays +${Leveling.PERFECT_BONUS} XP on " +
                    "top of the day's ${Leveling.GOOD_DAY_XP} (the only XP bonus there is; heat taxes it too) and " +
                    "burns off the most heat.")
                Section("Targets", "The rings or bars at the top: steps, calories, active time. Your phone measures " +
                    "them. They pay no XP and missing one costs nothing: they're there so you can see how the day " +
                    "is going. Calories start as Show only: what you logged, no limit; tap it to open Cronometer. " +
                    "With a limit, staying under is decided at the end of the day. A goal can be smart " +
                    "(Settings → Goals): Ramp climbs from your recent median to a goal by a date, a step each " +
                    "Monday; Beat recent sets each week to your median of the last 14 days with data plus a " +
                    "percentage, never below a floor. A calorie limit does the same going down. Each day is " +
                    "judged against the goal it had that day.")
                Section("Heat", "The punishment for missed quests. A meter from 0 to 100, like a wanted level. " +
                    "Heat depends on how much of the day you missed, not on how many quests you have: " +
                    "missing everything due adds ${Ledger.HEAT_FOR_BLANK_DAY}, missing half adds " +
                    "${Ledger.heatFor(misses = 1, skips = 0, judged = 2)}. On a 12-quest day one miss adds " +
                    "${Ledger.heatFor(misses = 1, skips = 0, judged = 12)}. Your first ${Ledger.CHEAP_SKIPS_PER_DAY} skips " +
                    "a day cost a third of a miss each; every skip after that costs a full miss. A perfect day " +
                    "removes ${Ledger.HEAT_COOL_PERFECT}; a strong day (${pct(Leveling.STRONG_SHARE)}+ done) removes " +
                    "${Ledger.HEAT_COOL_STRONG}; a weaker day removes nothing. " +
                    (if (rules.dailyDecay > 0) "It also fades by ${rules.dailyDecay} a day on its own. " else "") +
                    "Below ${HeatLevel.HOT.min} nothing happens. From ${HeatLevel.HOT.min} you earn " +
                    "${rules.taxPercent(HeatLevel.HOT)}% less XP, from ${HeatLevel.WANTED.min} you earn " +
                    "${rules.taxPercent(HeatLevel.WANTED)}% less, until it cools. Heat never takes XP away by " +
                    "itself: weak days do (see Missed days).")
                Section("Missed days", "A finished day below your tier's safe line loses part of your current " +
                    "level's XP: ${rules.decaySummary}. In between, the loss shrinks in a straight line. At level " +
                    "10 a blank day costs ${rules.decayFor(0.0, Leveling.totalXpFor(10))} XP, against " +
                    "${Leveling.GOOD_DAY_XP} for a good day. Lose enough and you drop a level, maybe a rank. Today " +
                    "shows what tonight would cost if the day ended now. Pause days, days with nothing due and " +
                    "days a shield takes cost nothing. XP never goes below zero.")
                Section("Difficulty", "One setting, in Settings → Game rules. Every tier earns XP the same way; " +
                    "it only changes what a weak day costs and the ways back. You are on ${rules.difficulty.title}.")
                Table(
                    listOf("", "Blank day", "Safe at", "Heat tax"),
                    Difficulty.entries.map { d ->
                        val r = d.rules
                        listOf(d.title, "−${fraction(r.decayShare)} level", "${pct(r.safeShare)}+",
                            "${r.taxPercent(HeatLevel.HOT)}% / ${r.taxPercent(HeatLevel.WANTED)}%")
                    },
                )
                Section("Shields", "A strong day is ${pct(Leveling.STRONG_SHARE)} or more of the day done. Strong " +
                    "days earn shields. A shield is spent on its own on a finished day below your safe line: that " +
                    "day loses no XP, adds no heat for its misses and breaks no streaks. Skips still cost their " +
                    "heat. " + (if (rules.shields) "" else "${rules.difficulty.title} has no shields."))
                Table(
                    listOf("", "Earned by", "Hold", "Start"),
                    Difficulty.entries.map { d ->
                        val r = d.rules
                        listOf(d.title, r.shieldRule ?: "none", "${r.maxShields}", "${r.startShields}")
                    },
                )
                if (rules.excuseMissingData) {
                    Section("No data, no penalty", "A quest that completes itself from Health Connect or YNAB is " +
                        "not held against you on a day that source sent nothing at all. Its streak pauses.")
                }
                if (rules.redemption) {
                    Section("Redemption", "When heat is ${rules.redemptionFromHeat} or more, the day offers a " +
                        "redemption quest: finish ${rules.redemptionAsk} that day (snoozed ones aside, rounded up) " +
                        "and ${rules.redemptionCool} extra heat burns off that night.")
                }
                Section("Logging always wins", "Check off Food diary complete once the whole day is in Cronometer " +
                    "(it unlocks once Cronometer has sent some food with calories). With that quest, a calorie limit " +
                    "only passes on a day it's checked, so stopping logging at lunch never looks like a good day. " +
                    "Checked it and still went over? That's an honest miss: its streak breaks and it pays nothing, " +
                    "but it adds no heat. Best to worst: diary complete and under the limit; complete and over (no " +
                    "heat); not complete (both quests missed, heat for both); nothing logged (no better).")
                Section("Pause", "Sick or travelling? Pause from the Player tab or Settings. To plan ahead, tap a day " +
                    "still to come on the Stats calendar (or Tomorrow on Today) and choose Pause this day. Nothing is judged on a " +
                    "paused day: no heat either way, no XP lost, no broken streaks, no shield used. Quests you " +
                    "check off still pay XP.")
                Section("Skip, snooze and move", "Drag a quest left: past the first mark it says Skip, with the heat " +
                    "it adds (a third of a miss for your first ${Ledger.CHEAP_SKIPS_PER_DAY} a day, a full miss after; no XP; one skip a week holds the streak, more reset it). Daily quests only skip. A quest on set days " +
                    "either must be done that day (garbage: not done is a miss; its detail view has Move to tomorrow " +
                    "for a holiday, at no cost) or can slide until next time (laundry: it waits at no cost until its " +
                    "next day, then counts as one miss; drag further for Snooze, which hides it till tomorrow. The day before its next day there's no Snooze: do it or skip it). " +
                    "An N-a-week quest can only be skipped on the week's last day (Sunday, or Saturday if Sunday " +
                    "is paused): each session still owed that night is its own skip, priced the same way. To take one back, swipe the same way " +
                    "again: right on a checked-off quest, left on a skipped or snoozed one.")
                Section("Milestones", "A goal with a deadline, like a weight by a date. Reaching one pays " +
                    "${Milestones.PAYOUT_BASE} XP plus ${Milestones.PAYOUT_PER_DAY} for each day it runs " +
                    "(up to ${"%,d".format(Milestones.PAYOUT_MAX)}): a small boost of a few good days. It also wipes your heat " +
                    "to zero. Passing 25%, 50% and 75% of the way gets a note but no XP. If the date passes first, " +
                    "you're paid for how far you got and can set a new date for the rest. Add and edit them in " +
                    "Settings → Goals & targets → Milestones.")
                Section("Purity", "Your daily XP % averaged over the last 7 finished days (skips and snoozes count as not done). Just a score.")
                Section("Cash", "Your total XP shown as a pile of money. For fun, for now.")
            }
        },
    )
}

/** The XP rule in plain words, from the constants. */
private fun xpText(): String =
    "A day pays for the share of it you did, not for how many quests it had. Everything due done is a good " +
        "day: ${Leveling.GOOD_DAY_XP} XP. 70% done pays ${Leveling.dayXp(0.7)}. Ten quests or fifty, a good " +
        "day pays the same, so adding quests never earns more. A skip earns no XP; the first ${Ledger.CHEAP_SKIPS_PER_DAY} a day cost only a third of a miss. Perfect day: " +
        "+${Leveling.PERFECT_BONUS}, the only bonus. Targets are just measures; milestones pay their own " +
        "one-off reward. Heat can tax what a day pays (see Heat), and a weak day can lose XP (see Missed days)."

private fun pct(share: Double) = "${Math.round(share * 100)}%"

private fun fraction(share: Double): String = when (Math.round(1 / share).toInt()) {
    2 -> "½"
    3 -> "⅓"
    4 -> "¼"
    else -> pct(share)
}

/** The level curve in plain words, from the constants. */
private fun levelsText(): String {
    fun days(level: Int) = Leveling.daysNumber(Leveling.goodDays(level))
    fun after(rank: Rank) = Leveling.daysNumber(Leveling.goodDaysTo(rank.minLevel))
    return "XP raises your level, and a level costs good days (${Leveling.GOOD_DAY_XP} XP each). Level 1 takes " +
        "${days(1)} good days, level 5 takes ${days(5)}, level 10 takes ${days(10)}, level 20 takes ${days(20)}, " +
        "and each level after that one more. Levels unlock ranks, and each rank changes your avatar: " +
        "${Rank.HEISENBERG.title} (the hat) at level ${Rank.HEISENBERG.minLevel}, after ${after(Rank.HEISENBERG)} " +
        "good days (about three weeks of strong play), and ${Rank.SAY_MY_NAME.title} at level " +
        "${Rank.SAY_MY_NAME.minLevel}, after ${after(Rank.SAY_MY_NAME)} (about a year). Weak days can take a " +
        "level back (see Missed days)."
}

/** A small table: a header row, then one row per entry. */
@Composable
private fun Table(header: List<String>, rows: List<List<String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(header).plus(rows).forEachIndexed { i, cells ->
            Row(Modifier.fillMaxWidth()) {
                cells.forEachIndexed { c, text ->
                    Text(
                        text, Modifier.weight(if (c == 0) 1.6f else 1f),
                        fontSize = 11.sp, lineHeight = 14.sp,
                        fontWeight = if (i == 0 || c == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == 0) Bbh.Muted else Bbh.Text,
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    Column {
        Text(title, fontWeight = FontWeight.Bold, color = Bbh.Crystal, fontSize = 14.sp)
        Text(body, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
