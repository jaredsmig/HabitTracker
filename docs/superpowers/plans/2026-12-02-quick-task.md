# Quick Task Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a one-off "quick task" from Today with an optional due date; an overdue one costs a growing number of misses through the existing heat rules; one-offs sit at the top of Today.

**Architecture:** The rule lives in `core/` (`Habit.dueOn`, the `Schedule.UntilDone` branch of `Ledger.compute`, plus a small `QuickTask` helper object for icon guess, due label and Today ordering). The app stores `dueOn` in a new nullable Room column (v13) and adds a bottom sheet on Today, a due line on rows, and a Due date row on the edit screen for one-offs.

**Tech Stack:** Kotlin, JUnit 4 (core), Jetpack Compose Material 3, Room.

**Spec:** `docs/superpowers/specs/2026-12-02-quick-task-design.md`

## Global Constraints

- Nothing else about the game changes: repeating quests, heat/XP/shields/redemption/pause rules, the order of non-one-off rows.
- A one-off with `dueOn == null` behaves exactly as today (never judged).
- Penalty: due day not done = 1 miss; each later non-pause day adds 1 (2, 3, …). Done on/after due = judged 1, done. Before due = not judged.
- Pause days never judged and do not grow `n`.
- No real names or figures in tests, docs or PR text. Run `sh scripts/check-no-secrets.sh` before every commit.
- Core tests: `./gradlew -p tools/core-only :core:test --max-workers=1` (retry on a transient download error). The app can't compile here; CI is the compiler.
- Plain words in app text.

## Review Focus

1. A one-off whose due date is before the day it was created (a past date picked in the edit screen): `n` counts from `max(due, createdOn)`, so it starts at 1 on its first day, not with a pile of misses for days it didn't exist. Pinned in Task 1.
2. Archived one-off past due — no judging. Test in Task 1.
3. A snooze/skip mark stored on an overdue one-off — ignored. Test in Task 1.
4. Clearing the due date in the edit screen must actually save null (EditForm must carry `dueOn`, or a save from the full screen silently drops it). Covered in Task 5 by carrying the field through `EditForm` and `save`.
5. A finished one-off (done earlier) with a due date in the past must not reappear or be judged. Test in Task 1.

---

### Task 1: Core rule — dated one-offs are judged with growing misses

**Files:**
- Modify: `core/src/main/kotlin/com/breakingbadhabits/core/Habit.kt` (add field to `Habit`, update `UntilDone` KDoc)
- Modify: `core/src/main/kotlin/com/breakingbadhabits/core/Ledger.kt` (the `Schedule.UntilDone ->` branch, ~line 880; the class KDoc line "until done: never")
- Test: `core/src/test/kotlin/com/breakingbadhabits/core/DueDateTest.kt`

**Interfaces:**
- Produces: `Habit.dueOn: LocalDate? = null` (last constructor param). Meaningful only with `Schedule.UntilDone`.

- [ ] **Step 1: Write the failing tests** in `DueDateTest.kt`, using the `ScheduleKindsTest` style (`Ledger.compute(habits, checkins, emptyMap(), since, today, paused = …)`), a fixed Monday `mon = 2026-11-23`, a one-off `h = Habit(1, "h1", "•", Schedule.UntilDone, createdOn = mon, dueOn = due)` and a daily quest `d = Habit(2, …, Schedule.Daily)` checked every day so the day has a size:
  - `no due date is never judged`: `dueOn = null`, undone for a week → `l.day(x)!!.heatJudgedBy[1L] == null` every day, `heatMisses == 0`.
  - `before the due date it costs nothing`: due `mon+3`, today `mon+3` → days `mon..mon+2` have no `heatJudgedBy[1L]`.
  - `due day undone is one miss`: due `mon`, today `mon+1` → `day(mon).heatJudgedBy[1L] == 1`, `day(mon).heatMisses == 1`.
  - `each later day adds one more miss`: due `mon`, today `mon+3` → `heatJudgedBy[1L]` on `mon, mon+1, mon+2, mon+3` = `1, 2, 3, 4`; `heatMisses` same values.
  - `a pause day is not judged and does not grow the count`: due `mon`, paused `{mon+1}`, today `mon+2` → `day(mon+1).heatJudged == 0`, `day(mon+2).heatJudgedBy[1L] == 2`.
  - `done late stops it`: checkin `(1, mon+2, 1)`, due `mon`, today `mon+4` → `day(mon+2).heatJudgedBy[1L] == 1` and `day(mon+2).heatMisses == 0`; days `mon+3`, `mon+4` have no row for 1 and no `heatJudgedBy[1L]`.
  - `done early is not judged`: checkin `(1, mon, 1)`, due `mon+3`, today `mon+5` → no `heatJudgedBy[1L]` any day.
  - `archived is never judged`: `archived = true`, due `mon`, today `mon+3` → no `heatJudgedBy[1L]`.
  - `a snooze mark does not dodge it`: `DayMark(1, mon+1, MarkKind.SNOOZE)` (use the existing `DayMark` constructor), due `mon` → `day(mon+1).heatJudgedBy[1L] == 2`.
  - `due before it was created counts from the day it was created`: `createdOn = mon+2`, due `mon`, today `mon+3` → `day(mon+2).heatJudgedBy[1L] == 1`, `day(mon+3) == 2`.
  - `hidden until seven days before the due date`: due `mon+10`, today `mon+3` → `l.day(mon+2)!!.habits` has no row for 1; `l.day(mon+3)` has one (`mon+3 == due−7`).
  - `checked off early on a hidden day still shows as done`: due `mon+10`, checkin `(1, mon+1, 1)` → `day(mon+1)` has a complete row for 1, nothing judged.
  - `coming up lists it from seven days before`: due `mon+10`, today `mon` → `l.upcoming(mon+2, hs)` has no ONE_OFF for 1, `l.upcoming(mon+3, hs)` does.
  - `snooze works before the due date`: `DayMark(1, mon+1, SNOOZE)`, due `mon+3` → row on `mon+1` is `snoozed`, `canSnooze` true on an open row of `mon` (undated and before-due), false on the row of the due day.
  - `an overdue one-off spoils a perfect day and builds heat`: due `mon`, daily done each day, today `mon+1` → `!day(mon).perfect` and `l.heat > 0`.

- [ ] **Step 2: Run to see them fail**

Run: `./gradlew -p tools/core-only :core:test --max-workers=1 --tests '*DueDateTest*'`
Expected: compile failure (`dueOn` unknown).

- [ ] **Step 3: Implement.** Add `val dueOn: LocalDate? = null` to `Habit`. In the `UntilDone` branch of `Ledger.compute`:
  - `val from = habit.dueOn?.let { maxOf(it, habit.createdOn) }`; `val owedNow = open && from != null && !date.isBefore(from)`.
  - The existing "mark → snoozed, continue" shortcut applies only when `!owedNow`.
  - When `owedNow`: if `complete` → `judge(id, 1)`; else `n = 1 + count of days d in (from, date] with d !in paused` → `judge(id, n)`, `miss(id, n)`.
  - Hidden before the lead time: `if (from != null && date.isBefore(from.minusDays(QuickTask.LEAD_DAYS)) && progress == 0) continue` (constant `LEAD_DAYS = 7L` defined in this task in `QuickTask.kt`).
  - `HabitDay.canSnooze` also true for `UntilDone` when `!complete` and (`dueOn == null` or the row's day is before `dueOn`) — add a `val dueAhead: Boolean = false` field set by the ledger to make this decidable without the date.
  - `Ledger.upcoming`: the `UntilDone` case returns null while `date.isBefore(due − LEAD_DAYS)`.
  - Record the row with `strict = owedNow` (so an open overdue one-off spoils the perfect day and is counted as missed in the audit).
  - Update the KDoc lines: "until done: never, unless it has a due date (see [Habit.dueOn])".

- [ ] **Step 4: Run all core tests**

Run: `./gradlew -p tools/core-only :core:test --max-workers=1`
Expected: BUILD SUCCESSFUL, no other test changed.

- [ ] **Step 5: Commit** `Quick task: dated one-offs cost a growing miss once due`.

### Task 2: Core helper — icon guess, due label, Today order

**Files:**
- Create: `core/src/main/kotlin/com/breakingbadhabits/core/QuickTask.kt`
- Test: `core/src/test/kotlin/com/breakingbadhabits/core/QuickTaskTest.kt`

**Interfaces:**
- Produces:
  - `QuickTask.ICONS: List<String>` — about 30 common icons for the grid, starting with every icon the guess can return.
  - `QuickTask.guessIcon(name: String): String` — case-insensitive whole-word prefix match on this table, first hit wins, default `"✅"`: buy/shop/order/pick up → 🛒, gift/present/birthday → 🎁, call/phone/text → 📞, email/mail/send → ✉️, pay/bill/rent → 💳, doctor/dentist/appointment/pharmacy → 🩺, book/schedule/reserve → 📅, clean/tidy/wash → 🧹, fix/repair → 🔧.
  - `QuickTask.dueLabel(due: LocalDate, today: LocalDate): String` — "Due today", "Due tomorrow", within 6 days "Due Fri" (short English weekday), else "Due Dec 18" (short English month); past: "Overdue · 1 day" / "Overdue · N days" (calendar days).
  - `QuickTask.isOverdue(due: LocalDate, today: LocalDate): Boolean` — `today.isAfter(due)`.
  - `fun <T> QuickTask.pinOneOffs(items: List<T>, oneOff: (T) -> Boolean, dueOn: (T) -> LocalDate?): List<T>` — one-offs first: dated ones by due date ascending (stable), then undated in their incoming order; then everything else in its incoming order.

- [ ] **Step 1: Write the failing tests:** `guessIcon("Buy contacts") == "🛒"`, `guessIcon("Gift for Sam") == "🎁"`, `guessIcon("CALL the bank") == "📞"`, `guessIcon("Rebuy") == "✅"` (prefix of a word only), `guessIcon("") == "✅"`, every guess result is in `ICONS`; `dueLabel` with today `2026-12-02` (Wed): same day "Due today", +1 "Due tomorrow", +2 "Due Fri", +16 "Due Dec 18", −1 "Overdue · 1 day", −3 "Overdue · 3 days"; `pinOneOffs` on `[a(daily), b(once, no date), c(once, due 12-05), d(daily), e(once, due 12-01)]` → `[e, c, b, a, d]`.
- [ ] **Step 2: Run, expect failure** (`QuickTask` unknown), same command with `--tests '*QuickTaskTest*'`.
- [ ] **Step 3: Implement** `QuickTask` as an `object` with the members above (use `Locale.ENGLISH` and `TextStyle.SHORT`).
- [ ] **Step 4: Run all core tests**, expect PASS.
- [ ] **Step 5: Commit** `Quick task: icon guess, due label and one-offs-first order in core`.

### Task 3: Storage — `dueOn` column (Room v13)

**Files:**
- Modify: `app/src/main/java/com/breakingbadhabits/app/data/db/Entities.kt` (`HabitEntity`: add `val dueOn: String? = null` with a KDoc "Added in v13: ISO date a one-off is due; null = no due date.")
- Modify: `app/src/main/java/com/breakingbadhabits/app/data/db/BbhDatabase.kt` (`version = 13`, add `MIGRATION_12_13`: `ALTER TABLE \`habits\` ADD COLUMN \`dueOn\` TEXT` — nullable, no default, matching the entity exactly)
- Modify: `app/src/main/java/com/breakingbadhabits/app/di/AppModule.kt` (register `MIGRATION_12_13` after `MIGRATION_11_12`)
- Modify: `app/src/main/java/com/breakingbadhabits/app/data/db/Mapping.kt` (`toHabit`: `dueOn = dueOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }`; `toEntity`: `dueOn = dueOn?.toString()`)

**Interfaces:**
- Consumes: `Habit.dueOn` (Task 1).
- Snapshot needs no change: it stores `HabitEntity`, and the new field defaults to null, so older snapshots load.

- [ ] **Step 1:** Check the table name used by `HabitEntity` (`@Entity(tableName = …)`) and use it in the migration.
- [ ] **Step 2:** Make the four edits.
- [ ] **Step 3:** `sh scripts/check-no-secrets.sh`, commit `Quick task: store a one-off's due date (Room v13)`. Compilation is checked by CI on the PR.

### Task 4: Today — one-offs on top, due line, quick-add sheet

**Files:**
- Modify: `app/src/main/java/com/breakingbadhabits/app/ui/today/TodayViewModel.kt` (the `rows` computation ~line 282; a new `fun addQuickTask(name: String, emoji: String, due: LocalDate?)`)
- Modify: `app/src/main/java/com/breakingbadhabits/app/ui/today/QuestRow.kt` (`subline`, and its colour where `warn` is decided ~line 231/273)
- Create: `app/src/main/java/com/breakingbadhabits/app/ui/today/QuickTaskSheet.kt`
- Modify: `app/src/main/java/com/breakingbadhabits/app/ui/today/TodayScreen.kt` (header: a second button; host the sheet)

**Interfaces:**
- Consumes: `QuickTask.pinOneOffs`, `QuickTask.guessIcon`, `QuickTask.ICONS`, `QuickTask.dueLabel`, `QuickTask.isOverdue` (Task 2), `HabitRepository.save(habit: Habit): Long` (exists).

- [ ] **Step 1: Order.** After `rows` is built (both the usual-time and manual branches), apply `QuickTask.pinOneOffs` to the open part only: `pinOneOffs(openRows, oneOff = { it.habit.schedule is Schedule.UntilDone }, dueOn = { it.habit.dueOn })` followed by the non-open rows unchanged. Do not change the manual-order or `reorder()` code.
- [ ] **Step 2: Due line.** In `subline`, add before the final `else`: an open one-off with `habit.dueOn != null` and not complete → `"📅 " + QuickTask.dueLabel(due, today)`. `subline` gains a `today: LocalDate` parameter (pass the shown date from the caller). Use `Bbh.Danger` for the line when `QuickTask.isOverdue(due, today)`.
- [ ] **Step 3: `addQuickTask`.** Saves `Habit(id = 0, name = name.trim(), emoji = emoji, schedule = Schedule.UntilDone, createdOn = LocalDate.now(), dueOn = due)` through `repo.save`. Blank names are ignored.
- [ ] **Step 4: `QuickTaskSheet`.** A `ModalBottomSheet` with: title "New task"; a name `OutlinedTextField` focused on open (`FocusRequester`), `ImeAction.Done` saves; chips **Today**, **Tomorrow**, **Pick a day…** (Material 3 `DatePickerDialog`, as in `PauseControl.kt`) — tapping the selected chip again clears it, and "Pick a day…" shows the picked date ("Fri, Dec 18") once chosen; an icon button showing the current icon (follows `guessIcon(name)` until tapped, then the chosen one sticks) that opens a grid of `QuickTask.ICONS` (`LazyVerticalGrid`, 6 columns); a **Save** button, disabled for a blank name. Saving calls `onSave(name, icon, due)` and closes.
- [ ] **Step 4b: No past dates.** Both date pickers use `SelectableDates` allowing only today or later.
- [ ] **Step 4c: Snooze.** The row's snooze uses `row.canSnooze` already; check the snooze handler in `TodayViewModel` stores a `MarkKind.SNOOZE` mark for a one-off and that the subline shows "💤 snoozed · back tomorrow, no cost" for it.
- [ ] **Step 4d: All quests.** One-off rows in `AllQuestsScreen` get a ✓ button that checks it off today (`repo.setCount(id, today, 1, minute)`), shown only while it isn't finished.
- [ ] **Step 5: Header button.** In the Today header (`TodayScreen.kt` ~line 636, beside the `+` circle), add an `IconButton` with `Icons.Filled.AddTask`, content description "Quick task", that opens the sheet. The existing `+` still opens the full new-quest screen.
- [ ] **Step 6:** `sh scripts/check-no-secrets.sh`, commit `Quick task: add from Today, one-offs on top, due line`.

### Task 5: Edit screen — Due date row on one-offs

**Files:**
- Modify: `app/src/main/java/com/breakingbadhabits/app/ui/edit/EditHabitViewModel.kt` (`EditForm.dueOn: LocalDate? = null`; load from `h.dueOn`; `save` passes `dueOn = if (f.scheduleKind == ScheduleKind.ONCE) f.dueOn else null`)
- Modify: `app/src/main/java/com/breakingbadhabits/app/ui/edit/EditHabitScreen.kt` (under the schedule picker, only when `scheduleKind == ONCE`)

- [ ] **Step 1:** Carry `dueOn` through `EditForm`, the loader and `save` as above.
- [ ] **Step 2:** The row: label "Due date", value "None" or "Fri, Dec 18"; tap opens the `DatePickerDialog`; a "Clear" text button when set. Help text: "Not done by the end of this day counts as a missed quest, and one more each day after."
- [ ] **Step 3:** `sh scripts/check-no-secrets.sh`, commit `Quick task: due date on one-offs in the edit screen`.

### Task 6: Ship

- [ ] **Step 1:** Run the full core tests once more; expect PASS.
- [ ] **Step 2:** Push the branch; open a PR titled `Quick task`, body starting with `## Summary` (3–5 one-line bullets), then `## What changed`, `## Where to look and what to test`, `## How it works`, per `CLAUDE.md`. No real names or figures.
- [ ] **Step 3:** Read the CI log; fix any compile errors at the root.
