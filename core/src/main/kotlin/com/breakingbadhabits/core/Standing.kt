package com.breakingbadhabits.core

/**
 * Where you stand, written out for the export file: everything the replay worked out (XP,
 * level, rank, heat, shields, streaks, milestones) and, day by day, how each number got there.
 *
 * Nothing here is stored or read back. Import ignores it and the replay works it all out again
 * from history, so a file with an old or edited report still loads to the right numbers. It is
 * there so an export alone explains the standing, without the app.
 *
 * The result is plain JSON values: maps with string keys (in the order written), lists,
 * strings, numbers, booleans and null. The app turns that into JSON text.
 */
object Standing {
    /** Bumped when a field is renamed or its meaning changes; adding a field doesn't. */
    const val VERSION = 1

    fun report(ledger: Ledger, habits: List<Habit>): Map<String, Any?> {
        val names = habits.associate { it.id to it.name }
        val rules = ledger.rules
        val level = ledger.level
        return linkedMapOf(
            "version" to VERSION,
            "about" to "Worked out by the app from the history in this file, as of asOf. " +
                "Import ignores this part and works it out again.",
            "asOf" to ledger.today.toString(),
            "difficulty" to linkedMapOf(
                "name" to rules.difficulty.name,
                "title" to rules.difficulty.label,
                "summary" to rules.summary,
            ),
            "xp" to linkedMapOf(
                "total" to ledger.totalXp,
                "level" to level.level,
                "intoLevel" to level.xpIntoLevel,
                "forLevel" to level.xpForLevel,
                "toNextLevel" to level.xpToGo,
                "rank" to ledger.rank.title,
                "cash" to ledger.cash,
                "tonightLoss" to ledger.tonightLoss,
            ),
            "heat" to linkedMapOf(
                "now" to ledger.heat,
                "level" to ledger.heatLevel.label,
                "xpTaxPercent" to rules.taxPercent(ledger.heatLevel),
                "pendingTonight" to ledger.pendingHeat,
                "afterTonight" to ledger.tonightHeat,
                "max" to Ledger.HEAT_MAX,
            ),
            "shields" to linkedMapOf(
                "held" to ledger.shields,
                "max" to rules.maxShields,
                "progress" to ledger.shieldProgress,
                "rule" to rules.shieldRule,
            ),
            "streaks" to habits.sortedWith(compareBy({ it.sortOrder }, { it.id })).map { h ->
                linkedMapOf(
                    "questId" to h.id,
                    "name" to h.name,
                    "streak" to (ledger.streaks[h.id] ?: 0),
                    "archived" to h.archived,
                )
            },
            "milestones" to ledger.milestones.map { m ->
                linkedMapOf(
                    "id" to m.milestone.id,
                    "name" to m.milestone.name,
                    "state" to m.state.name,
                    "value" to m.value,
                    "progress" to m.fraction,
                    "best" to m.best,
                    "checkpoints" to m.checkpoints.sorted(),
                    "reachedOn" to m.reachedOn?.toString(),
                    "xpEarned" to m.xpEarned,
                    "daysLeft" to m.daysLeft,
                )
            },
            "days" to ledger.audit.map { a -> day(a, ledger.day(a.date), names) },
        )
    }

    private fun day(a: DayAudit, d: DaySummary?, names: Map<Long, String>): Map<String, Any?> = linkedMapOf(
        "date" to a.date.toString(),
        "finished" to a.finished,
        "paused" to a.paused,
        "quests" to linkedMapOf(
            "due" to a.questsDue,
            "done" to a.questsDone,
            "skipped" to a.questsSkipped,
            "snoozed" to a.questsSnoozed,
            "missed" to a.questsMissed,
            "excused" to a.questsExcused,
        ),
        "judged" to linkedMapOf(
            "occurrences" to a.judged,
            "missed" to a.missed,
            "skipped" to a.skipped,
            "snoozed" to a.snoozed,
            "doneShare" to a.doneShare,
            "paidShare" to a.paidShare,
            "perfect" to (d?.perfect ?: false),
        ),
        "xp" to linkedMapOf(
            "base" to a.baseXp,
            "perfectBonus" to a.perfectBonus,
            "taxPercent" to a.taxPercent,
            "tax" to a.taxXp,
            "milestones" to a.milestoneXp,
            "lost" to a.decayXp,
            "before" to a.xpBefore,
            "after" to a.xpAfter,
            "levelBefore" to a.levelBefore,
            "levelAfter" to a.levelAfter,
        ),
        "heat" to linkedMapOf(
            "before" to a.heatBefore,
            "added" to a.heatAdded,
            "savedByShield" to a.heatSaved,
            "cooled" to a.heatCooled,
            "wipedByMilestone" to a.heatWiped,
            "after" to a.heatAfter,
        ),
        "shields" to linkedMapOf(
            "before" to a.shieldsBefore,
            "earned" to a.shieldEarned,
            "used" to a.shieldUsed,
            "after" to a.shieldsAfter,
        ),
        "redemption" to d?.redemption?.let {
            linkedMapOf("needed" to it.needed, "done" to it.done, "coolsBy" to it.coolsBy, "met" to it.met)
        },
        "rows" to (d?.habits ?: emptyList()).map { r ->
            val id = r.habit.id
            linkedMapOf(
                "questId" to id,
                "name" to (names[id] ?: r.habit.name),
                "due" to r.due,
                "owed" to r.owed,
                "progress" to r.progress,
                "done" to r.complete,
                "skipped" to r.skipped,
                "skipBrokeStreak" to r.skipBrokeStreak,
                "snoozed" to r.snoozed,
                "carried" to r.carried,
                "excused" to r.excused,
                "honestMiss" to r.honestMiss,
                "judged" to (d?.heatJudgedBy?.get(id) ?: 0),
                "missed" to (d?.heatMissedBy?.get(id) ?: 0),
                "skipsCounted" to (d?.heatSkippedBy?.get(id) ?: 0),
                "streak" to r.streak,
                "xp" to r.xp,
            )
        },
    )
}
