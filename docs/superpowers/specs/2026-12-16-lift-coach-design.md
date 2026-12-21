# Lift coach (Liftoff-style) — design

Approved in conversation, Dec 2026. Behind `Features.LIFT_ENABLED` like the rest of the Lift tab.

## Why

Replace Liftoff's coaching and the hand-run weekly check-in: the app plans the next week or two
from what was logged, and says what weight and reps to do next.

## Goals

1. **Setup:** dumbbell pairs owned (any list of weights, per dumbbell), other gear (bench,
   barbell, pull-up bar, gym cables/machines), days a week (2–5), session length (30/45/60 min),
   core block on or off.
2. **Plan:** this week and next, each day laid out as warm-up → 3 main lifts → cardio finisher →
   core (some days) → cool-down stretch. Every day is one lower (squat or hinge), one push, one
   pull; squat/hinge and horizontal/vertical alternate across days. Core 4–6 sets a week. The
   main lifts stay the same for a whole block (4 work weeks + a deload week).
3. **Progression** per lift from the logged reps and RIR (below).
4. Dumbbell weights are per dumbbell, and labelled that way.

## Non-goals / anti-goals

- No change to XP, heat, quests or the replay. A coach workout is an ordinary workout.
- No plan stored: it is worked out again from setup + logged workouts every time.
- No cloud, no import from Liftoff/Hevy.

## Approaches considered

1. **Derived plan (picked):** core `Coach` builds the weeks from setup, the start date and the
   logged workouts; nothing about the plan is stored but the setup. Matches "nothing stored but
   what you did", replays deterministically, survives backups.
2. Generate routines into the existing routine tables each week: easy to start, but it stores
   guesses, goes stale when you skip, and can't hold warm-up/cardio/stretch blocks.
3. A new plan table: most flexible, but a second source of truth to keep in step.

## Data (approved)

- Database v16: `workout_sets.rir` (nullable INTEGER; 0–4, 4 = "4+"), and `workouts.coachDay`
  (nullable TEXT, the plan day's letter "A".."E") so the coach knows which days of a week are done.
  Both ride in `Snapshot` inside the existing entity lists, with null defaults.
- Coach setup in DataStore as one encoded string (core `CoachSetup.encode/decode`), plus a
  `coach` field in `Snapshot` (null = leave as is). It holds: dumbbells, gear, days, minutes,
  core on/off, start date (the Monday it was first saved), and lifts swapped out for pain.

## Rules (in core, tested)

Rep ranges: main lifts 8–12, core 12–20. Working sets only; warm-ups ignored.

**Next time (from the last session of that lift, at the weight it ended on):**
- *Way too hard:* a set 3+ reps under the bottom → the heaviest weight owned at or below the
  weight the e1RM (Epley, already used for PRs) says you can do for the bottom of the range.
  Can be more than one step.
- *A bit too hard:* a set 1–2 under the bottom, or RIR 0 below the top → same weight, aim for the
  bottom of the range on every set. If the session before (same weight) was also too hard → one
  step down. Already on the lightest → one set fewer.
- *Too easy:* every set at the top of the range with RIR 3+ (RPE 7 or lower) → next weight up
  that you own.
- *At the top at RIR 1–2:* hold and repeat; twice in a row at the top → next weight up. (My call,
  so the double progression can't stall at the top forever.)
- *In range:* same weight, each set aims for its reps + 2 (RIR 3+), + 1 (RIR 1–2 or blank), + 0
  (RIR 0), capped at the top.
- Bodyweight lifts: reps only, no cap.
- No history: no weight suggested ("pick one you can do 10 with 2–3 left").

**During the workout (after a set is ticked):** 3+ reps under → offer the drop weight for the
rest of that lift's sets; top of range at RIR 3+ → offer the next weight up. One tap applies it
to the remaining sets.

**Pain:** "Hurts — swap it" on a plan day adds the lift to the swapped-out list; the plan picks
the next lift of the same pattern you have gear for. Never progressed through.

**Weeks:** Monday-based calendar weeks from the start date. A week is complete when all its days
are done. Only complete weeks advance the block, so a week with missed sessions is repeated.
Block = 4 work weeks + 1 deload week (deload every 5th week), then new lifts. Early deload: if
2+ of the main lifts stalled (last 3 sessions at the same weight, reps not up, RIR going down),
the current week becomes the deload. Deload = same weight, half the sets (rounded up), bottom
of the range.

**Session length:** 30 min = 3 sets, 60 s rest, 4 min cardio; 45 = 3 sets, 90 s, 6 min;
60 = 4 sets, 90 s, 8 min. Core days get 2 core sets: every day up to 3 a week, every other day
from 4 a week (2 or 4 days → 4 sets, 3 or 5 days → 6 sets).

## Screens (thin)

- Lift home: a **Coach** card: "Set up your coach" until setup exists; then this week's days
  (done ✓, next highlighted) with Start, and a "Next week" peek. Tap a day for its blocks.
- Coach setup screen: dumbbell chips (5–50 lb plus a custom one), gear switches, days, length,
  core switch.
- Active workout: weights for dumbbell lifts say "lb each"; after ticking a set, RIR chips
  (0 1 2 3 4+); the in-session suggestion banner with Apply.

## Left to the builder

Exact copy, chip layout, stretch and cardio wording, which candidate lifts each pattern lists.

## Update (owner, Dec 2026): Liftoff-style logging

After each ticked set: "How was that?" Easy / Right / Hard, stored as RIR 3 / 2 / 0. In a coach
workout Easy moves the rest of that lift's sets up to the next owned weight at once, at any
reps, and 3+ reps short moves them down, both with Undo (no Apply tap). The workout shows one
set at a time (swipe between sets, big ✓, a rest screen that moves on by itself); "List"
switches to the table, remembered in settings.
