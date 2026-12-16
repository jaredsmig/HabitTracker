# Workout covers push-ups — design

## Why
The daily push-ups + sit-ups quest is filler for days without a real workout. On a workout day
it should be a free 2-for-1: not owed, no XP, no heat, no miss, streak kept. On any other day
(rest day, travel) it stays due. Driven by what was actually done, never by the schedule.

## Goals / non-goals
- Goal: a per-quest switch "Not needed on workout days".
- Goal: the streak never breaks on a workout day.
- Non-goal: any XP or heat for the covered quest. Not a completion, just not owed.
- Anti-goal: a workout day that silently fails to excuse the quest (e.g. a skip already set).

## Approaches
1. **Flag on the covered quest, workout day from data + a picked quest (chosen).**
2. Flag that treats any quest with a strength/calisthenics/Lift rule as "the workout". Rejected:
   implicit, can fire on unrelated quests.
3. A new schedule type ("days without a workout"). Rejected: schedules are date-only; this needs
   the day's data and check-ins.

## Design
- `Habit.offWorkout: Boolean` and `Habit.workoutQuestId: Long?` (optional).
- Stored as a suffix on the auto-rule string: `+offwork` or `+offwork:<id>`. No Room migration.
  Old rows decode to off.
- A workout day is any of: Health Connect session of kind STRENGTH or CALISTHENICS; a finished
  Lift workout (`HealthDay.liftWorkouts > 0`); the picked quest checked off that day (by hand or by
  its own rule).
- Ledger: on a workout day an `offWorkout` quest plays out like the existing "not needed" path
  (not due, not judged, streak kept). A skip or snooze mark set that day does not block it: the
  workout wins. A snooze carried in from yesterday still counts as owed.
- Today: "○ not needed · workout today". Detail sheet explains the rule.
- Edit screen: switch + optional picker of the workout quest (daily/weekly quests only).
- Wrap: deal workout quests (the picked one) before quests they cover; after each swipe, skip
  cards whose live row is no longer open.

## Left to the builder
- Exact wording and placement of the switch; Snapshot already carries the rule string.

## Revision (Dec 16): generic "quest covers quest"
The owner asked for the generic form. `Habit.coveredBy: Set<Long>` replaces the workout switch and
the built-in workout-day check. A covered quest isn't needed on a day any covering quest is done,
by hand or by its own rule. It's editable from either end: "Not needed on days you finish" on the
covered quest, "Also covers" on the covering one. Stored as `+coveredby:2,5`. XP and heat are the
same as any "not needed" day: out of the day's count.
