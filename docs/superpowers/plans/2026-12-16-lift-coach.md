# Lift coach Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Liftoff-style coach in the Lift tab: setup, a derived 1–2 week plan, and RIR-based progression.

**Architecture:** All rules in `core/` (`CoachSetup`, `Progression`, `Coach`), pure and tested. The app stores
only the setup (DataStore + Snapshot) and two new nullable columns (database v16); screens read
`Coach.weeks(...)` and `Progression` and stay thin.

**Tech Stack:** Kotlin, JUnit (core), Room, DataStore, Compose, Hilt.

**Spec:** `docs/superpowers/specs/2026-12-16-lift-coach-design.md`

## Global Constraints

- No change to XP, heat, quests or `Ledger`. Don't touch files the `claude/bold-euler-u189zp` branch changes, except `docs/ROADMAP.md` item 5.
- Weights in pounds, dumbbells per dumbbell. Rep ranges: main 8–12, core 12–20.
- Database v16: `workout_sets.rir INTEGER` (nullable), `workouts.coachDay TEXT` (nullable). Snapshot gets `coach: String? = null`.
- Core tests: `./gradlew -p tools/core-only :core:test --max-workers=1`. Run `sh scripts/check-no-secrets.sh` before each commit.
- Made-up numbers only in tests and docs.

## Review Focus

- Setup with no dumbbells / no bench: every pattern still gets a lift (bodyweight fallback, sibling pattern).
- A lift logged with weights you don't own (e.g. 27.5 when you own 25/30): next weight snaps to owned weights.
- A week with a coach day done twice: counted once; the week still needs every letter.
- Changing days per week mid-week: days beyond the new count are ignored, the plan doesn't crash.
- All sets blank RIR: progression still works (blank = treated as RIR 1–2).

---

### Task 1: CoachSetup (encode/decode, owned weights)

**Files:** Create `core/.../CoachSetup.kt`, Test `core/src/test/.../CoachSetupTest.kt`

**Produces:** `enum Gear { BENCH, BARBELL, PULL_UP_BAR, CABLES }`; `data class CoachSetup(dumbbells: List<Double>, gear: Set<Gear>, daysPerWeek: Int, minutes: Int, core: Boolean, start: LocalDate, avoid: Set<Long>)` with `encode(): String`, `companion decode(String?): CoachSetup?`, `weightsFor(Equipment): List<Double>` (dumbbells sorted; barbell 45..400 by 5; bodyweight empty), `nextUp(eq, w)`, `nextDown(eq, w)`, `atOrBelow(eq, w)`.

- [ ] Tests: round-trip encode/decode; decode(null/garbage) = null; nextUp(DUMBBELL, 25) with [20,25,30] = 30; nextUp at the top = null; atOrBelow(DUMBBELL, 27.5) = 25; nextDown at the lightest = null.
- [ ] Implement, run, commit.

### Task 2: Progression

**Files:** Create `core/.../Progression.kt`, Test `ProgressionTest.kt`

**Produces:** `data class RepRange(lo, hi)`, `enum Verdict { NEW, WAY_TOO_HARD, TOO_HARD, TOO_EASY, TOP_HOLD, IN_RANGE }`, `data class LiftTarget(weight: Double?, reps: List<Int>, sets: Int, verdict, why: String)`; `Progression.next(sessions: List<List<LiftSet>>, range, sets, setup, equipment, deload: Boolean): LiftTarget` (sessions newest first, working sets only); `Progression.afterSet(done: LiftSet, rir: Int?, range, setup, equipment): Double?` (weight to switch to, or null). `LiftSet` gains `rir: Int? = null`.

- [ ] Tests (from the spec): 3 of 8 at 30 with [20,25,30] → 25, WAY_TOO_HARD; 7 of 8 → 30, reps all 8, TOO_HARD; TOO_HARD twice at 30 → 25; TOO_HARD on lightest → sets − 1; all 12s at RIR 3 → 30→35 if owned, TOO_EASY; 12s at RIR 2 → hold; twice → up; in range 9,9,8 RIR 3 → 11,11,10; RIR 1 → 10,10,9; RIR 0 → same; blank → +1; bodyweight 15 reps RIR 3 → 17 no cap; deload → same weight, ceil(sets/2), reps lo; afterSet 3 reps → 25; afterSet 12 RIR 4 → 35; afterSet 10 RIR 2 → null.
- [ ] Implement, run, commit.

### Task 3: Coach (catalog, weeks, days)

**Files:** Create `core/.../Coach.kt`, Test `CoachTest.kt`

**Produces:** `enum Pattern { SQUAT, HINGE, PUSH_H, PUSH_V, PULL_H, PULL_V, CORE }`; `Coach.candidates(pattern, setup): List<LibraryExercise>`; `data class CoachWorkout(startedAt, date: LocalDate, day: String?, sets: List<LiftSet>)`; `data class PlanLift(exercise: LibraryExercise, pattern, range, target: LiftTarget)`; `data class PlanDay(letter, lifts: List<PlanLift>, core: List<PlanLift>, warmUp: String, cardio: String, stretch: String, done: Boolean, restSeconds: Int)`; `data class PlanWeek(monday, number (1-based training week), block, deload: Boolean, days: List<PlanDay>)`; `Coach.weeks(setup, workouts: List<CoachWorkout>, today: LocalDate): List<PlanWeek>` (this week + next).

- [ ] Tests: 3 days → each day one lower/one push/one pull, squat 2 hinge 1 (or 1/2) and push H/V alternate; core sets per week 4 (2 days) or 6 (3–5 days); no dumbbells + no gear → only bodyweight lifts; avoid set drops a lift; same lifts across weeks 1–4, week 5 deload, week 6 new lifts where a pattern has 2+ candidates; incomplete week repeats (week number stays); duplicate day letters count once; early deload when 2 lifts stalled.
- [ ] Implement, run, commit.

### Task 4: Database v16 + snapshot + setup storage

**Files:** Modify `LiftEntities.kt` (rir, coachDay), `BbhDatabase.kt` (version 16, MIGRATION_15_16), wherever migrations are registered, `LiftRepository.kt` (toCore with rir, `setRir`, `startCoachWorkout(day: PlanDay, setup)`, `applyWeight(workoutId, position, weight)`), `SettingsRepository.kt` (`coachSetup: Flow<CoachSetup?>`, `setCoachSetup`), `Snapshot.kt` + `SnapshotStore.kt` (`coach`).

- [ ] Implement; commit (CI compiles).

### Task 5: Screens

**Files:** Create `ui/lift/CoachScreens.kt` (setup screen, Coach card, day sheet); modify `LiftHomeScreen.kt`, `LiftNav.kt`, `ActiveWorkoutScreen.kt` (RIR chips after a set is ticked, "lb each" for dumbbells, suggestion banner).

- [ ] Implement; commit.

### Task 6: Docs + PR

- [ ] ROADMAP item 5 + Decisions line; push; PR titled "Lift coach" with the Summary/sections format.
