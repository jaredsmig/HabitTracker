# Workout covers push-ups Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A quest switch "Not needed on workout days": on a workout day the quest is not owed (no XP, no heat, no miss, streak kept) and shows "○ not needed · workout today".

**Architecture:** Two new `Habit` fields ride on the stored auto-rule string (`+offwork[:id]`). `Ledger.compute` decides per replayed day whether the quest is covered, before the Daily/Weekly branch, and records a covered row. The wrap deals the picked workout quest first and skips cards that stop being open.

**Tech Stack:** Kotlin, JUnit4 (`core/`), Jetpack Compose (`app/`).

**Spec:** `docs/superpowers/specs/2026-12-15-workout-covers-pushups-design.md`

## Global Constraints

- Core tests: `./gradlew -p tools/core-only :core:test --max-workers=1` (retry on a transient download error). `app/` compiles only in CI.
- No Room migration: everything rides in the `autoRule` column string. Old strings decode to `offWorkout = false`.
- Only Daily and Weekly schedules can be covered; the switch is hidden for other schedules.
- Workout kinds from Health Connect: `ExerciseKind.STRENGTH`, `ExerciseKind.CALISTHENICS`. A Lift workout is `HealthDay.liftWorkouts > 0`.
- Test values made up; `sh scripts/check-no-secrets.sh` before every commit.
- Commit trailer: `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and the `Claude-Session:` line.

## Review Focus

1. Weekly push-ups on a day they aren't scheduled, with a workout: no "not needed" row appears (it only appears on a due day). → Task 2 test.
2. Picked workout quest archived or pointing at itself: ignored, Health Connect/Lift still count, nothing crashes. → Task 2 test.
3. Push-ups tapped by hand earlier, workout logged later: row becomes not owed, no miss, no extra judged count. → Task 2 test.
4. A walk or a run (not strength/calisthenics) is not a workout day. → Task 2 test.
5. Rule strings with `+hand`, `+app` and `+offwork:12` together still decode every part. → Task 1 test.

---

### Task 1: Store the switch

**Files:**
- Modify: `core/src/main/kotlin/com/breakingbadhabits/core/Habit.kt`
- Modify: `core/src/main/kotlin/com/breakingbadhabits/core/HabitCodec.kt`
- Test: `core/src/test/kotlin/com/breakingbadhabits/core/WorkoutCoverTest.kt` (new)

**Interfaces:**
- Produces: `Habit.offWorkout: Boolean = false`, `Habit.workoutQuestId: Long? = null`;
  `HabitCodec.encodeAuto(rule, handToo, appGate = false, offWorkout = false, workoutQuestId: Long? = null): String`;
  `HabitCodec.decodeOffWorkout(code: String): Boolean`; `HabitCodec.decodeWorkoutQuestId(code: String): Long?`.

- [ ] **Step 1: Write the failing tests** in `WorkoutCoverTest`:
  - `encodeAuto(AutoRule.None, false, false, true, 12)` == `"none+offwork:12"`; `encodeAuto(AutoRule.None, false, false, true, null)` == `"none+offwork"`.
  - `"steps:8000+hand+app+offwork:12"`: `decodeAutoRule` == `Steps(8000)`, `decodeHandToo` true, `decodeAppGate` true, `decodeOffWorkout` true, `decodeWorkoutQuestId` == 12.
  - `"steps:8000+hand+app"`: `decodeOffWorkout` false, `decodeWorkoutQuestId` null.
  - `"none+offwork:abc"`: `decodeOffWorkout` true, `decodeWorkoutQuestId` null.
- [ ] **Step 2: Run** the core tests. Expected: compile FAIL (no new params/functions).
- [ ] **Step 3: Implement.** The `+offwork` token is always last. Add a private `stripOffWork(code)` that removes a trailing `+offwork` or `+offwork:<anything>` (regex `\+offwork(:[^+]*)?$`), and call it first in `decodeHandToo`, `decodeAppGate` and `decodeAutoRule`. Add both `Habit` fields with KDoc.
- [ ] **Step 4: Run** the core tests. Expected: PASS, including the existing HandToo/AppGate/Supplement tests.
- [ ] **Step 5: Commit** "Store the workout-day switch on a quest".

### Task 2: The rule in the replay

**Files:**
- Modify: `core/src/main/kotlin/com/breakingbadhabits/core/Ledger.kt`
- Test: `core/src/test/kotlin/com/breakingbadhabits/core/WorkoutCoverTest.kt`

**Interfaces:**
- Consumes: Task 1 fields.
- Produces: `object WorkoutDay { val KINDS: Set<ExerciseKind>; fun fromData(day: HealthDay?): Boolean }` (in `Ledger.kt` next to `HabitDay`, or its own `WorkoutDay.kt`); `HabitDay.coveredByWorkout: Boolean = false`; `HabitDay.notNeeded` becomes `(notOwed && manual == 0) || coveredByWorkout`.

Setup for the tests: `pushups = Habit(1, "Push-ups", "•", Schedule.Daily, createdOn = mon, offWorkout = true, workoutQuestId = 2)`, `workout = Habit(2, "Workout", "•", Schedule.Daily, createdOn = mon)`, days mon..thu.

- [ ] **Step 1: Write the failing tests:**
  - `a strength session covers push-ups`: health `HealthDay(mon, exercises = setOf(STRENGTH))`, no taps → push-ups row on mon: `notNeeded`, `!due`, `coveredByWorkout`; `l.day(mon)!!.heatJudged` counts only the Workout quest (1 if Workout tapped, compute with Workout tapped).
  - `calisthenics and a Lift workout count, a walk does not`: three separate days → covered, covered, push-ups due and missed.
  - `checking off the picked quest by hand covers push-ups`: `Checkin(2, mon, 1)`, no health → covered.
  - `a rest day still owes push-ups`: no workout on tue → push-ups `due`, missed, streak 0 after the day.
  - `the streak carries over a workout day`: tapped mon, workout tue (not tapped), tapped wed → wed streak == 2, no break on tue.
  - `a skip on a workout day is ignored`: `DayMark(1, mon, MarkKind.SKIP)` + strength session → covered, `!skipped`, no skip counted.
  - `a snooze carried in is still owed`: snooze mark on mon (no workout), strength on tue → tue push-ups `due` with `carried`.
  - `tapped then worked out`: `Checkin(1, mon, 1)` + strength → `notOwed`, `!due`, not in `heatJudged`.
  - `weekly quest on an off day shows nothing`: push-ups `Weekly(setOf(MONDAY))`, strength on tue → no push-ups row on tue.
  - `a missing or self-pointing picked quest is ignored`: `workoutQuestId = 99` and `= 1` → tapping nothing, strength session still covers; with no session, due.
- [ ] **Step 2: Run** the core tests. Expected: FAIL.
- [ ] **Step 3: Implement** in `Ledger.compute`:
  - Per day, before the habit loop: `fun questDone(id: Long): Boolean` = the habit with that id exists, isn't archived, isn't before `createdOn`, and `(manual[id to date] ?: 0) >= target` or `autoRule.progress(ruleDay, target, periodStart) >= target`.
  - `covered = habit.offWorkout && carry == 0 && (WorkoutDay.fromData(ruleDay) || habit.workoutQuestId?.takeIf { it != habit.id }?.let(::questDone) == true)`.
  - `quiet = covered || (existing quiet condition)`. On a covered day the day's mark is ignored (no skip, no snooze carry-out).
  - New `when` branch after `progress > 0`: `covered && !habit.archived && schedule.isDue(date) -> record(HabitDay(habit, false, tapped, auto, 0, streakBefore, 0, strict = false, coveredByWorkout = true))`.
- [ ] **Step 4: Run** the core tests. Expected: all PASS.
- [ ] **Step 5: Commit** "Workout days cover push-ups in the replay".

### Task 3: The wrap deals Workout first

**Files:**
- Modify: `core/src/main/kotlin/com/breakingbadhabits/core/EndOfDayWrap.kt`
- Test: `core/src/test/kotlin/com/breakingbadhabits/core/EndOfDayWrapTest.kt`

**Interfaces:**
- Produces: `deck(rows)` puts every card whose id is some open row's `workoutQuestId` first (stable order otherwise); `fun nextOpen(deck: List<WrapCard>, from: Int, live: List<HabitDay>): Int` returns the first index ≥ `from` whose live row (matched by habit id) is missing or `isOpen`, else `deck.size`.

- [ ] **Step 1: Write the failing tests:** deck order with push-ups (sort 0, covers 2) and Workout (sort 1) → Workout first. `nextOpen` skips a card whose live row is `coveredByWorkout`; returns `deck.size` when nothing is left.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement** both.
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit** "Wrap deals the workout before the quests it covers".

### Task 4: App screens (CI compiles)

**Files:**
- Modify: `app/src/main/java/com/breakingbadhabits/app/data/db/Mapping.kt`: decode/encode both fields via Task 1 functions.
- Modify: `app/.../ui/edit/EditHabitViewModel.kt`: `EditForm.offWorkout`, `EditForm.workoutQuestId`; load from habit; save only when schedule is Daily or Weekly, else false/null; drop a `workoutQuestId` equal to the quest's own id.
- Modify: `app/.../ui/edit/EditHabitScreen.kt`: under the schedule, a Switch "Not needed on workout days" with one line "A strength workout in Health Connect, a Lift workout, or the quest below checked off." When on, a dropdown "Workout quest" of other non-archived quests plus "None".
- Modify: `app/.../ui/today/QuestRow.kt` (~line 317): `row.coveredByWorkout -> "○ not needed · workout today"` before the other notNeeded lines.
- Modify: `app/.../ui/today/QuestDetailSheet.kt` (~line 502): `row.coveredByWorkout -> "You worked out today, so this one isn't needed. No XP, no heat, streak kept."`
- Modify: `app/.../ui/today/DayWrap.kt`: the shown card is `s.deck[EndOfDayWrap.nextOpen(s.deck, index, ui.allRows)]`; `advance` sets `index` to that shown index + 1; the end screen shows when it equals `deck.size`.

- [ ] **Step 1:** Make the edits above.
- [ ] **Step 2:** Run the core tests again (nothing in `core/` should break). Expected: PASS.
- [ ] **Step 3:** Commit "Workout-day switch on the edit screen, Today and the wrap".

### Task 5: Docs, check, push

- [ ] **Step 1:** Add a "Workout covers push-ups" entry to `docs/ROADMAP.md` under settled decisions (the rule in two lines).
- [ ] **Step 2:** `sh scripts/check-no-secrets.sh`. Expected: no hits.
- [ ] **Step 3:** Commit, then `git push -u origin claude/bold-euler-u189zp`. Read the CI result and fix `app/` compile errors at the root.
