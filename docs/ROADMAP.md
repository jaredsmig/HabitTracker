# Roadmap

v1 replaces Finch as fast as possible. Everything else comes after, as its own PR, one Lab build
at a time.

## v1 (this PR)

- The Finch goal list, editable: daily, weekly days, until-done, multi-count (0/2, 0/3)
- Week strip with check-offs on past days, levels/ranks/heat/purity/attributes, drawn avatar
- Health Connect: steps, Cronometer nutrition, weight, workouts → auto-complete + Stats tab (was Vitals)
- Optional link per quest (website or app link) — tap to jump to Duolingo, YNAB, Cronometer…
- In-app updates, BBH Lab with hazard banner + back-to-main, feature picker in the real app
- Every weekly style: fixed days (deadline, or can slide until next time), N days a week (Darebee/Yoga 3×/week)
- Settings: theme switch (Heisenberg / System), export/import backup; Android auto-backup
- Skip (the day's first two cost a third of a miss's heat, more cost a full miss; one a week holds the streak, more reset it) and snooze (owe 2× tomorrow), Finch-style
- Daily targets (steps, calories under a limit, active time, activity burn) as rings or bars:
  measures only (no XP since "Leveling that makes sense"), no penalty when missed
- Undo on the popup for a check, skip or snooze; "How it works" page in the app
- XP popups restyled as a slide-in system card (or minimal pill, or off); thin, expandable Lab banner
- Reminders (morning, and an evening warning before heat rises) and hourly background sync

## Decisions so far

- Two apps (real + BBH Lab), not one swapped in place: unfinished code never touches real data.
- Misses tax XP (heat), and a weak day loses XP (below the difficulty's safe line), so you can
  level down. Heat itself no longer drains XP.
- Backup: Android auto-backup + manual export file; no cloud backend for now. The export also
  carries the computed standing (XP, level, heat, shields, streaks, each day's score) as a
  read-only report; import ignores it and replays the history.
- Look-only choices get built both ways with a switch in Settings rather than a question.
- Skips cost a little (unlimited); snooze pushes to tomorrow, owed twice.
- Attributes (Chemistry, Muscle, Stamina, Discipline: the periodic-table stat tiles) are gone
  from the app: too much to maintain. Each quest still stores its old value so backups and Lab
  snapshots load; nothing reads it.
- Sync detail (what each source sent, permissions, the raw food log) lives only in Settings →
  Sync & connections; Today and Stats show one "Synced 3m ago" line with a Sync button.
- No meal guessing: Cronometer sends Health Connect no meal names and unreliable times, so food
  data gives only the day's kcal and whether any food (with calories) was logged.
- Vitamin check (approved): a quest completes itself when a Health Connect nutrition entry's name
  contains the text you set (any letter case). Name only, no nutrient amounts. Only the match and
  its time are kept per day, never food names. A day with no nutrition at all is excused like other
  Health Connect quests; a day with food but no match is a miss.
- Logging always wins: "Food diary complete" is a hand check; with it, a calorie limit passes only
  on a day it's checked, and going over on such a day is an honest miss (judged, no heat, streak
  still breaks).
- Smart goals (approved): an "at least" target can Ramp to a goal by a date (from the recent
  median, a step each Monday) or Beat recent (each Monday: the median of the 14 days with data
  before it, plus a percentage, never below a floor). The calorie limit got its own modes (below). Choosing a
  mode records its start date (and a ramp its baseline), so past days keep the goal they had.
  Targets pay no XP (see Leveling below).
- "Only after opening the app" (approved): a per-quest switch for quests with an app link
  (Duolingo; not piano, which is often played from sheet music). No hand check until that app
  was opened that day; under a minute it checks off with a warning, never a wait (Android Usage
  access). It never auto-completes; without Usage access it never blocks. Nothing stored.
- Today's calorie limit (approved): tap the calorie ring to open Cronometer; press and hold it to
  type that day's limit (Cronometer's number after the weigh-in). It is stored per date and wins
  over the mode for that day only, even on Show only; the next day goes back to the setting.
- The calorie ring shows what's left by default ("Budget"), with a red overflow arc and a red
  warning on Today past the limit; "Eaten" (fills up) stays as a Look switch.
- Calories have explicit modes (approved): Off, Show only (no goal; the default when nothing is
  stored, because the owner doesn't want a made-up number), Fixed, Ramp down to a goal by a date,
  and Below your recent self (median minus a %, never below a floor of 1,200 to start). Only
  Fixed, Ramp and Below recent are a limit: the ring, the over-limit card and the Stats limit tick
  need one. A stored `CALORIES_MAX:x:1` stays Fixed, `:0` stays Off. The calorie median counts
  only days with food logged and prefers days marked Food diary complete. `CaloriesAtMost` quests
  are separate and unchanged.
- Today's calorie ring, or the "🍽 kcal logged" tile under Show only, opens Cronometer.
- Milestones live under Settings → Goals & targets (not the Player tab); the closest ones still
  show on Today.
- The old meal quest is renamed once to "Food diary complete" in the real app (a DataStore flag),
  only when its name looks like the old one. Nothing else about it changes.
- Lab shows a short summary of a build's notes by default (a PR's `## Summary`, else the first
  sentence of each "What changed" bullet), with the full notes behind a toggle.
- Lift is a switch in Settings → Look, off by default (the owner logs workouts in another app for
  now). Off only hides the tab and the "Workout logged in Lift" auto-complete choice; it keeps the
  tables, the coach setup and the backup fields, and a quest already using that rule still loads
  and still counts workouts logged in Lift.
- Numbers over paragraphs: swiping a quest shows what letting go is worth (+13 XP, +3 heat,
  snooze's cost), from a replay with that one change (core `WhatIf`), so it matches the popup.
  "How today scores" (tap the numbers line under Today's date, or the player bar's ⓘ) shows the
  day's 100 XP cut into one slice per quest, the heat a miss or skip adds today, and why a full
  day is 100: a level is counted in full days.
- Less text: screens show a short label and at most one short helper line; the longer "why" and
  "how" sit behind a small ⓘ that opens on tap. Errors stay visible. The Game guide keeps its full
  text.
- Lift coach (approved, Dec 2026): nothing about the plan is stored but the setup (gear, days,
  length, lifts swapped out; DataStore and snapshots); the weeks are worked out again
  from it and the logged workouts (core `Coach`). After each ticked set the app asks "How was
  that?": Easy, Right or Hard (core `Effort`), stored as reps left (RIR 3+, 1–2, 0), and a coach
  workout keeps its plan day letter (database v16). The workout shows one set at a time with a
  rest screen between (like Liftoff; "List" switches to the set table, a look choice). Progression (core
  `Progression`): way too hard (3+ reps under the range) drops to the owned weight the e1RM
  allows for the bottom of the range, even more than one step, and the rest of that lift's sets
  move there at once (with Undo); a bit too hard (1–2 under, or 0 left below the top) holds
  the weight, twice drops one step, on the lightest cuts a set; Easy on a set moves the rest of that
  lift's sets up to the next owned weight at once (with Undo), at any reps; next time, every
  set at the top with 3+ left jumps to the next owned weight; at the top with 1–2 left holds, twice
  moves up; in range adds 2, 1 or 0 reps per set by what was left (blank counts as 1–2). Any
  lift can be swapped (always for pain, never progressed through). No-gear lifts (bodyweight
  squats, push-ups) are only picked when nothing with gear fits. A week with missed days is repeated; changing days a week keeps your place (each past week is
  judged by the days it had, kept in the setup). Deload every
  5th week (same weight, half the sets), or early when 2+ lifts stall. Dumbbells are per
  dumbbell. The coach picks every weight, starting safe (asked for by the owner): a lift never
  logged starts from the newest logged lift of the same movement (what its best set says for 10
  reps, scaled by how the two lifts compare, less 15%), else from that lift's own safe start;
  rounded down to a weight owned. Each day's warm-up is made from its lifts (two moves for the
  first lift's muscles, one per other lift, then a light set of the first lift at about half its
  weight). No XP, heat or quest rules change.
- One-off workouts and swaps (asked for by the owner, Dec 2026): "Generate a workout" builds one
  day outside the plan (core `QuickWorkout`): pick full body, upper, legs, push, pull or abs and
  30/45/60 min (3/4/5 lifts, plus an ab move when abs are on). Full body starts with the movements
  trained longest ago. Weights use the plan's rules. It is logged as a coach workout with day "Q",
  so it feeds the coach but never ticks off a plan day. "Swap for similar" (workout ⋮ menu, and
  Swap on the generate page) picks a lift of the same movement, else the same muscle, that fits
  the gear. Exercise pictures are drawn by the app (start and finish, Darebee-style); the step
  text is public-domain data. Next asked for: the coach's plan saved as routines.
- A bigger home library (asked for by the owner, Dec 2026): about 200 dumbbell and bodyweight
  lifts (252 built-in in all), each with drawn start and finish pictures and steps (from
  free-exercise-db, public domain, or written for the app). They show in the picker, Swap and
  history; the coach's plan and generated workouts still pick from the coach's own lists. Lifts
  done on a bench need Bench in setup, hanging ones need the pull-up bar, and kit setup can't ask
  about (ab wheel, bands, kettlebells) is never suggested. Swap shows the same move done another
  way first and keeps each group short.
- Lifting (the Lift tab): a workout counts on the day it started (a session past midnight belongs
  to the day you began it); the first session of an exercise sets no PRs (there is nothing to
  beat yet); warm-up sets never count toward volume, records or PRs; the rest timer is in-app only
  (it buzzes if the app is running, no notification).
- Leveling that makes sense (approved, then replaced by the share-of-the-day XP above in the same
  wave): no streak multiplier, no target XP, no half-XP make-ups. A fixed curve rather than one
  sized from the quest list, because the list isn't versioned (archiving or rescheduling rewrites
  the past).
- Heat is relative to the day: a blank day adds 40, half missed adds 20, a skip weighs a third
  of a miss.
- Skips and cooling, tightened (approved after simulating a month of patterns): the day's first 2
  skips weigh a third of a miss, every skip after that a full miss, in heat and in the share
  losses are judged on. Only a perfect day (−25) or a strong day (90%+, −5) cools heat for its
  work; a weaker day cools only by the tier's fade. The redemption quest asks for half the day's
  quests (snoozed ones aside, rounded up, never more than are left open) instead of a fixed 5.
  Your usual pace is unchanged; coasting on skips or dropping a couple every day now builds heat,
  and falling off then coming back recovers as fast as before.
- Skips and streaks (approved): a skip never adds to a quest's streak. Each quest gets one skip
  a week (Monday to Sunday) that holds its streak; a second skip that week, or skipping two due
  days in a row (even across a Sunday), resets it to 0. A paused or shielded day's skip doesn't
  count. Heat and XP for skips are unchanged.
- N-a-week skip on the last day (owner's call): an N-a-week quest can be skipped on the week's
  last open day (Sunday, or Saturday if Sunday is paused). Each session still owed that night is
  its own skip, counted with the day's other skips: the day's first 2 cost a third of a miss, the
  rest a full miss. Never costs more than leaving them undone. Streak: one session skipped is the
  week's free skip; two or more reset it. Other days still have no skip.
- Today always shows today; the week picker is gone. Past days are reached from the calendar at
  the top of Stats: tap a day for its read-only Day summary, then "Edit this day's check-ins".
- On Today only the check circle checks a quest off; tapping the rest of the row opens its
  detail view. Swipes act by distance with visible stages (left: Skip, then Snooze; right:
  Done), never by speed. The detail view opens by tapping, never by swiping. Swiping the same
  way again takes an action back: right un-checks a quest checked by hand, left un-skips or
  un-snoozes.
- Difficulty (approved) replaces the penalty style: 🧪 Chemistry Teacher (¼ level lost on a blank
  day, safe at 60%, forgiving heat, shields: hold 2, start 1, 5 strong of the last 7), ⚗️ The Cook
  (default; ⅓, safe at 75%, forgiving heat, 1 shield for 7 strong days in a row), 🎩 The One Who
  Knocks (½, safe at 90%, classic heat with a 25% / 50% tax, no shields). Same XP and curve in
  every tier. A stored Forgiving (or nothing) reads as The Cook, Classic as The One Who Knocks;
  the old `penalty_style` key stays readable and a new `difficulty` key is written. The whole
  history replays under the current tier, starting from its starting shields.
- XP is the share of the day (approved): `100 × (judged − misses − skips/3) / judged`, from the
  same count as relative heat, so more quests never pay more; a day with nothing judged earns and
  loses nothing; +20 for a perfect day (the only bonus, taxed like the rest). A level costs good
  days: 3, 7, 14, 30 at levels 1, 5, 10, 20 (straight lines between, to a tenth of a day), +1 a
  level after. Ranks at 2/3/5/8/11/15/22: the hat after ~3 weeks of strong play, the top after
  ~a year. A weak day loses `span × tierShare × (safe − done) / safe`; Classic's nightly drain is
  gone. An honest calorie miss counts as not done for XP (it still adds no heat). Pause days still
  pay for what was done. Shields: a strong day is 90%+; a day below the safe line spends one.
- No spending: every GitHub product has a $0 budget; the repo is public so Actions is free.
- YNAB is read-only, via a personal access token kept encrypted on the phone (Android
  Keystore). The token is never in the database, a Lab snapshot, an export file or the repo.
- Quest links can be a YouTube video picker (`yt:@channel|length` in the quest's link). It uses a
  YouTube Data API key the owner pastes in Settings, kept in the same vault as the YNAB token. The
  channel's video list is public, so it's cached in a file and refreshed at most weekly; recent
  picks (public video ids) sit in plain DataStore.
- Pianote opens Musora's app (`com.drumeo`): Pianote's own Android app left the Play Store in 2024.
- The day ends at 4am (asked for by the owner), changeable in Settings → Game rules → Day ends at
  (midnight to 6am; DataStore, and in snapshots). Until then it's still the day before, for
  everything: check-offs, Health Connect (steps, food, vitamins, weight, workouts), Lift workouts
  and app screen time. Misses, heat and cooling are judged at that hour. Going forward only, with one
  exception: hand check-ins the older app filed under Dec 5, 2026 for taps between midnight and
  4am were moved once to Dec 4 (core `DayEnd.carryBack`). Health data needs no move: each sync
  re-reads the last 14 days into 4am days. YNAB reconcile dates have no time, so they stay as YNAB gives them.
  One exception for food and vitamins: Cronometer already files each entry under a diary day and
  stamps it with that day's date (12:00am when no time was given), so a nutrition entry keeps its
  calendar day at any time, even between midnight and 4am (core `DayEnd.nutritionDateOf`). A
  vitamin on the 11th's diary timed 12:33am counts for the 11th. Calories eaten are summed from
  the entries so the same rule holds.
- Today's order: open quests go by the time you usually check them off (median of the last 30
  days of hand check-ins, at least 3; before 4am counts as the night before), then quests with no
  times yet in your own order, then automatic quests. A drag keeps your own order (sortOrder plus a
  "manual order" setting) until it's reset in Settings → Look or on Today. Each check-in keeps the
  time of day of its last tap (`doneAtMinute`, database v8); the game never reads it. Automatic
  quests get no times.

- "Not needed" on Today: a quest that reads as done but asked nothing of you today (an N-a-week or
  N-a-month quest already done earlier in its period, with no tap today, like a weekly reconcile)
  gets its own part of the end-of-list row instead of counting under done. Tucked away by
  default, with a switch in Settings → Look. Read from the replay (core `HabitDay.notNeeded`).
- Categorize & cover on a quiet day (approved): if no YNAB check all day found anything to
  categorize, approve or cover, the quest isn't owed that day, like a weekly quest already done:
  out of the day's count, no XP, no miss, streak kept, filed under "not needed". It counts as
  done only on a day something came in and you cleared it. Each budget day keeps one more fact,
  `hadWork` (database v13); rows from before it read as true, so past days score as they did.
- Notification look (look-only): reminders come in three styles under Settings → Reminders:
  Progress (default: a ring with today's done/total, a bar and plain words), Logo (the full-colour
  app logo inside the same ring, plus the bar) and Classic (the old "[SYSTEM]" text). Same counts-only rule. "Send a test
  notification" posts both reminders at once with today's counts, or made-up ones on a day with
  nothing left; tests use their own ids, so they never replace a real reminder. The status-bar
  icon is the whole launcher mark (tile, hat, glasses) in one colour, not just the hat.
- Nudge replaces the morning count (asked for by the owner): at most one notification a day,
  about one quest. From the nudge's start time until the evening reminder's time it looks every
  half hour: an open quest 30 minutes past its usual time is named ("You're usually done by
  9:10am. Your 4-day streak ends at midnight."), the one highest on Today's list first (usual
  time, or your dragged order); from halfway through that window, with nothing late, the
  longest open streak of 2+ days among quests with no usual time yet is named instead. A quest
  is never named before its usual time.
  Otherwise it stays quiet. Only the day it last went out is stored (DataStore), nothing else.
  If the phone hides private notifications on the lock screen, it reads "A quest is waiting".
- The evening reminder leads with one number (asked for by the owner): "Finish N more to keep
  heat down tonight", the fewest quests that stop midnight raising heat. Worked out by replaying
  today with quests ticked (core `Reminders.toKeepHeatDown`), so it includes the night's cooling
  and a shield. The XP line shows only when it needs more than that number.
- "Send a test notification" sends the nudge the app would send at that very moment; when it
  wouldn't send one, a made-up one marked "Example" stands in.
- Design (look-only, being tried in Lab): Settings → Look → Design switches between Classic (the
  status-window look) and Fresh (flat cards with no border or brackets, bigger and bolder titles,
  sentence-case headings instead of "[ TITLE ]", rounder corners, round emoji tiles, a flat nav
  bar). A new Graphite theme (neutral greys, sky blue, mint) works with either. BBH Lab starts on
  Fresh, and so does the real app (the owner chose it, Dec 2026); Classic stays one tap away.
  Under Fresh, Today's top is compact so quests start higher: one header (day, level, rank,
  done/due and XP on one line; sync, all quests and hide-done as icons; one day bar; only the
  tonight chips, on one line), smaller rings with just a label under each (no status or smart-goal
  lines), and one slim milestone row instead of two cards. Sync moved into the header: tap to
  sync, press and hold for the details.
- Categorize & cover is a hand check (asked for by the owner, Dec 2026), replacing the automatic
  version, which could finish a day and then stay done after a second import with no sign it had
  been checked. Tapping it looks at YNAB first and only checks off if nothing is uncategorized,
  unapproved or overspent right then; otherwise it says what's waiting. Once checked it stays
  checked; later imports count tomorrow. A quiet day (nothing ever came in) is still "not
  needed". Stored as `ynabclean:<date>`: from that date it's by hand; days before keep their
  automatic credit, so the switch doesn't rewrite the past. Plain `ynabclean` (old backups) is
  still the automatic rule. The app switches existing quests once, from the day it runs.
- Pull down on Today to sync (asked for by the owner, Dec 2026), same as the sync icon. The spinner
  shows while any sync runs.
- A quest name with exactly one number ("23 push-ups") gets −1 / +1 buttons in its detail view.
  Only the name changes (core `NameCount`).
- Wrap up the day (asked for by the owner, Dec 2026): any time of day, Today shows a "Wrap up
  the day" card while quests are open. It deals them as a deck of cards: swipe right for Done (the
  whole quest, 3 of 3), left for Not now (the quest stays open and untouched, and is dealt again
  the next time the wrap opens), up to skip and down to snooze, each only where Today allows it; buttons do the same, and the undo
  arrow takes back the last card. Each card shows
  what each swipe is worth, from the same replay as Today's swipes. Same actions and costs as
  Today, nothing new stored. The closing recap (done, skipped, snoozed, still open, XP, tonight's
  heat, streaks kept, reset and at risk) is read from the replay (core `EndOfDayWrap`).
- Quest covers quest (approved, Dec 2026): a daily or set-day quest can be "Not needed on days
  you finish" one or more other quests (push-ups and sit-ups on a Workout day). Set from either
  end: on the covered quest, or "Also covers" on the covering one. On a day any covering quest is
  done (by hand or its own data) the covered one isn't owed: out of the day's count, no XP, no
  heat, no miss, streak kept. Filed with the other not-needed rows (counted there, and hidden
  or shown with them); shown greyed at the bottom with "○ not needed · Workout done" and an ⓘ. Being covered doesn't cover
  anything else. A skip or snooze set that day is ignored; a snooze carried in from yesterday, or
  a set-day quest's open make-up day, is still owed. Two quests that cover each other and are
  both done both count as done. Archiving the covering quest keeps its past covered days. A covering quest sits just above the first quest it covers, on Today and in
  the wrap (core `CoverOrder`), and the wrap passes over covered ones once they're done. Stored on the covered quest's rule string (`+coveredby:2,5`), no database change (core
  `Habit.coveredBy`, `HabitDay.coveredBy`).
- N-a-week quests judged on pace (approved, Dec 2026): every quest is worth the same in a day's
  count. A session done counts (and pays) on the day it's done, up to the week's quota. At the
  end of each day, sessions still owed that the open days left in the week (pause days not
  counted, one session a day) can no longer fit are lost: each is one judged quest and one miss
  that night. Three a week with none done misses one each on Friday, Saturday and Sunday; once a
  week can only be lost on Sunday. A week's totals are the same as judging it all on Sunday. The
  streak resets the night the first session is lost; sessions after that start the new streak.
  A day that loses a session isn't perfect. On Today, the last-chance day reads "do today or lose
  one", counts toward a perfect day, and can't be snoozed. Health Connect silence: a loss waits
  until the source has sent something that week, and a week silent all through is never judged
  short. N-a-month quests are unchanged (judged on the month's last night). Nothing new stored
  (core `Ledger.paceLost`, `HabitDay.mustToday`, `HabitDay.weekLost`).
- No snooze on a can-slide quest's last day (Dec 2026): the day before its next one is due, it can
  be done or skipped but not snoozed, since a snooze would only let it close as a miss. Today says
  "last day". If the next due day is a pause day the miss is dropped, so snooze stays. Display and
  choice only; scoring is unchanged (core `HabitDay.lastDay`).

## How features arrive from here

PR #1 is the foundation and now takes fixes only. Once it's merged, every feature below is its
own pull request, listed by name under Settings → Lab builds, tried in BBH Lab, and merged when approved.

## Next (rough order, open to change)

0. **Milestones** (in the "Milestones" PR): decided as XP + heat wiped on reaching it (resized
   Dec 2026 by the owner: a small boost of 2 to 4 good days, 200 + 2 a day up to 400, and
   checkpoints pay no XP; saved rewards were rewritten once by database v12, and old backups
   are resized as they load),
   partial credit + extend when the date passes, automatic 25/50/75% checkpoints with a pace
   line, and weight, hand-entered, Health Connect total and quest count/streak measures.
1. **Reminders**: a daily "[SYSTEM] quests available" notification, plus a nudge when heat is rising.
2. **Deeper per-quest integrations**: many goals are links out to other apps or sites. Make each
   one smarter where an API or Health Connect signal exists (e.g. pushups/situps from a workout
   app, Duolingo streak). YNAB is done: "categorize & cover" (daily) and "reconcile accounts" (weekly or monthly) auto-complete, and automatic quests can't be checked by hand; tapping one explains what it's waiting for. "Categorize & cover" is done at the first clean check of the day; new work can uncheck it once, and once that is cleared it stays done for the day. A day with nothing to fix stays done.
3. **Background Health Connect sync** so auto-quests complete without opening the app.
4. **YouTube suggestion engine**: suggest videos tied to quests (a Darebee workout, a piano
   lesson, an ASL lesson) and learn from what you watch.
5. **Weightlifting (a Hevy replacement)**: the logger, routines, rest timer, history and PRs are
   built (Lift tab, hidden in the real app, shown in BBH Lab). The **Lift coach** (Liftoff-style,
   in the "Lift coach" PR) adds the coaching: setup (dumbbells owned per dumbbell, other gear,
   2–5 days a week, 30/45/60 min, abs on or off), a plan for this week and next worked out from
   what you logged (warm-up, 3 main lifts, cardio finisher, abs some days, cool-down stretch;
   push/pull and squat/hinge balanced; same lifts for a 4-week block, then a deload week) and
   progression from reps and "left in tank" (RIR), below. Still open: write workouts to Health
   Connect, import history from Hevy (CSV), barbell plate math, rest-timer notifications.
6. **Rewards**: spend the cash pile on cosmetics (lab coats, the RV, the car wash).
7. **History & charts** (in the "History & charts" PR): the Vitals tab becomes **Stats**, with a
   Week / Month / 3 months switch and hand-drawn charts (weight trend with a 7-day average, steps
   and calories against each day's goal or limit as the replay judged it, active time and activity
   burn when on, XP with heat and level-ups); each quest gets a full history page (month calendars,
   streaks, 30/90-day completion, total XP). No new data: all read from the replay.

- Check off a synced quest by hand (asked for by the owner, Dec 2026): a quest only its data
  completes (a walk the watch didn't record) gets "Didn't sync? Check off by hand" on its sheet.
  It turns on the quest's existing "Also check off by hand" switch and checks it off. No rule
  changes: a tap is stored apart from synced data and the day counts whichever is more, so it
  earns XP and keeps the streak like the data would, and a later sync can't undo it.
- Type your weight on a day without the scale (asked for by the owner, Dec 2026): the weigh-in
  quest's only hand check is "No scale? Type your weight" (a bare tap asks for a weight instead).
  The weight is stored per date in its own table (`typed_weights`, database v15, and in
  snapshots), never in Health Connect's rows, so a sync can't replace it. The weigh-in rule reads
  the scale's weight, else the typed one (core `HealthDay.weighIn`), so the quest completes the
  way a weigh-in would: same XP and streak. The typed weight also shows in Stats and moves a
  weight milestone. A scale weigh-in the same day wins. It doesn't make the day count as
  "Health Connect reported", so it can't turn other quests' excused days into misses.
