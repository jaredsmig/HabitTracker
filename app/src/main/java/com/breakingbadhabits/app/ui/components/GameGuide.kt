package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
                    "pride: it doesn't change what a quest pays.")
                Section("Perfect day", "Every quest due that day done. It pays no extra XP, but it burns off the most " +
                    "heat" + (if (rules.shields) " and counts toward a shield" else "") + ".")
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
                    "${Ledger.heatFor(misses = 1, skips = 0, judged = 12)}. A skip costs a third of a miss. " +
                    "A perfect day removes ${Ledger.HEAT_COOL_PERFECT}; any work at all removes ${Ledger.HEAT_COOL_ACTIVE}. " +
                    (if (rules.dailyDecay > 0) "It also fades by ${rules.dailyDecay} a day on its own. " else "") +
                    "Below ${HeatLevel.HOT.min} nothing happens. From ${HeatLevel.HOT.min} you earn " +
                    "${rules.taxPercent(HeatLevel.HOT)}% less XP, from ${HeatLevel.WANTED.min} you earn " +
                    "${rules.taxPercent(HeatLevel.WANTED)}% less, until it cools." +
                    if (rules.drainPercent(HeatLevel.HOT) > 0 || rules.drainPercent(HeatLevel.WANTED) > 0) ""
                    else " You never lose XP or levels.")
                if (rules.drainPercent(HeatLevel.HOT) > 0 || rules.drainPercent(HeatLevel.WANTED) > 0) {
                    Section("Level down", "On ${rules.style.label}, heat also takes XP away. Every night that ends " +
                        "Hot loses ${rules.drainPercent(HeatLevel.HOT)}% of your current level's XP span; every night " +
                        "that ends Wanted loses ${rules.drainPercent(HeatLevel.WANTED)}%. At level 20 that is " +
                        "${rules.xpDrain(HeatLevel.HOT.min, Leveling.totalXpFor(20))} or " +
                        "${rules.xpDrain(HeatLevel.WANTED.min, Leveling.totalXpFor(20))} XP a night, against " +
                        "${Leveling.GOOD_DAY_XP} for a good day. Stay hot long enough " +
                        "and you drop a level, maybe a rank. Cool off below ${HeatLevel.HOT.min} and it stops. Today " +
                        "shows what tonight would take. XP never goes below zero.")
                }
                if (rules.shields) {
                    Section("Shields", "Every ${rules.perfectDaysPerShield} perfect days earn a shield; you can hold " +
                        "${rules.maxShields}. A shield takes a day of missed quests for you: no heat, no broken " +
                        "streaks. It is spent on its own. Skips still cost their heat.")
                }
                if (rules.excuseMissingData) {
                    Section("No data, no penalty", "A quest that completes itself from Health Connect or YNAB is " +
                        "not held against you on a day that source sent nothing at all. Its streak pauses.")
                }
                if (rules.redemption) {
                    Section("Redemption", "When heat is ${rules.redemptionFromHeat} or more, the day offers a " +
                        "redemption quest: finish ${rules.redemptionQuests} quests that day (fewer if fewer are due) " +
                        "and ${rules.redemptionCool} extra heat burns off that night.")
                }
                Section("Logging always wins", "Check off Food diary complete once the whole day is in Cronometer " +
                    "(it unlocks once Cronometer has sent some food with calories). With that quest, a calorie limit " +
                    "only passes on a day it's checked, so stopping logging at lunch never looks like a good day. " +
                    "Checked it and still went over? That's an honest miss: its streak breaks and it pays nothing, " +
                    "but it adds no heat. Best to worst: diary complete and under the limit; complete and over (no " +
                    "heat); not complete (both quests missed, heat for both); nothing logged (no better).")
                Section("Pause", "Sick or travelling? Pause from the Player tab or Settings. Nothing is judged on a " +
                    "paused day: no heat either way, no broken streaks, no perfect day. Quests you check " +
                    "off still pay XP.")
                Section("Penalty style", "You are on ${rules.style.label}. Settings can switch between Forgiving " +
                    "and Classic (heavier XP tax, no shields, no redemption, no fade, and heat drains XP).")
                Section("Skip and snooze", "Drag a quest left. Past the first mark it turns yellow and says Skip " +
                    "with the heat it adds (the streak pauses): let go to skip. Keep dragging and it turns blue and " +
                    "says Snooze: let go to push it to tomorrow (nothing lost today, but you owe it twice). Let go " +
                    "early and nothing happens. Quests on a flexible schedule can't be skipped, so they don't swipe left.")
                Section("Milestones", "A goal with a deadline, like a weight by a date. Reaching one pays " +
                    "${Milestones.PAYOUT_BASE} XP plus ${Milestones.PAYOUT_PER_DAY} for each day it runs " +
                    "(up to ${"%,d".format(Milestones.PAYOUT_MAX)}), and wipes your heat to zero. Passing 25%, 50% and " +
                    "75% of the way pays ${Milestones.CHECKPOINT_SHARE_PERCENT}% of that each. If the date passes first, " +
                    "you're paid for how far you got and can set a new date for the rest. Add and edit them in " +
                    "Settings → Goals & targets → Milestones.")
                Section("Purity", "The share of your quests you did over the last 7 days. Just a score.")
                Section("Cash", "Your total XP shown as a pile of money. For fun, for now.")
            }
        },
    )
}

/** The XP rule in plain words, from the constants. */
private fun xpText(): String =
    "XP means quests done. Every quest you finish pays ${Leveling.XP_PER_QUEST} XP, whatever it is. A quest " +
        "done more than once a day pays its share each time, so Brush teeth 0/2 pays " +
        "${Leveling.questXp(1, 2)} a brush and ${Leveling.questXp(2, 2)} for both. A make-up for a missed day " +
        "pays the same ${Leveling.XP_PER_QUEST}. Nothing else pays XP: no streak bonus, no perfect-day bonus, " +
        "and targets are just measures. The one exception is a milestone, which pays its own one-off reward. " +
        "Heat can tax what quests pay (see Heat)."

/** The level curve in plain words, from the constants. */
private fun levelsText(): String {
    fun days(level: Int): String {
        val d = Leveling.goodDaysFor(level)
        return if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)
    }
    fun after(rank: Rank): Int = Math.round(Leveling.totalXpFor(rank.minLevel).toDouble() / Leveling.GOOD_DAY_XP).toInt()
    return "XP raises your level, and a level costs good days. A good day is every quest due that day done. " +
        "Levels are sized for about ${Leveling.TYPICAL_QUESTS} quests a day, so a good day is " +
        "${Leveling.GOOD_DAY_XP} XP. Level 1 takes ${days(1)} good day, level 5 takes ${days(5)}, level 10 takes " +
        "${days(10)}, and from level ${Leveling.FLAT_FROM_LEVEL} on every level takes ${days(Leveling.FLAT_FROM_LEVEL)} " +
        "(a week). Your Player tab shows what a good day of your own list is worth and how many are left to the " +
        "next level. Levels unlock ranks, and each rank changes your avatar: ${Rank.HEISENBERG.title} (the hat) at " +
        "level ${Rank.HEISENBERG.minLevel}, after about ${after(Rank.HEISENBERG)} good days (two weeks of mostly " +
        "good play), and ${Rank.SAY_MY_NAME.title} at level ${Rank.SAY_MY_NAME.minLevel}, after about " +
        "${after(Rank.SAY_MY_NAME)} (about five months). A level once reached is yours, unless Classic's drain " +
        "takes it back."
}

@Composable
private fun Section(title: String, body: String) {
    Column {
        Text(title, fontWeight = FontWeight.Bold, color = Bbh.Crystal, fontSize = 14.sp)
        Text(body, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
