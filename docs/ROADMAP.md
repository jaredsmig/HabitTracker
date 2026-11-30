# Roadmap

v1 replaces Finch as fast as possible. Everything else comes after, as its own PR, one Lab build
at a time.

## v1 (this PR)

- The Finch goal list, editable: daily, weekly days, until-done, multi-count (0/2, 0/3)
- Week strip with check-offs on past days, levels/ranks/heat/purity/attributes, drawn avatar
- Health Connect: steps, Cronometer nutrition, weight, workouts → auto-complete + Vitals tab
- Optional link per quest (website or app link) — tap to jump to Duolingo, YNAB, Cronometer…
- In-app updates, BBH Lab with hazard banner + back-to-main, feature picker in the real app
- Every weekly style: fixed days, fixed days + grace, N days a week (Darebee/Yoga 3×/week)
- Settings: theme switch (Heisenberg / System), export/import backup; Android auto-backup
- Skip (+3 heat, streak paused) and snooze (owe 2× tomorrow), Finch-style
- Daily targets (steps, calories under a limit, active time, activity burn) as rings or bars:
  bonus XP when hit, no penalty when missed
- Undo on the popup for a check, skip or snooze; "How it works" page in the app
- XP popups restyled as a slide-in system card (or minimal pill, or off); thin, expandable Lab banner
- Reminders (morning, and an evening warning before heat rises) and hourly background sync

## Decisions so far

- Two apps (real + BBH Lab), not one swapped in place: unfinished code never touches real data.
- Misses tax XP (heat) but never take progress away.
- Backup: Android auto-backup + manual export file; no cloud backend for now.
- Look-only choices get built both ways with a switch in Settings rather than a question.
- Skips cost a little (unlimited); snooze pushes to tomorrow, owed twice.
- Penalties default to Forgiving (shields, redemption quest, pause, no penalty when a source sent no data); Classic stays available as a Settings switch.
- No spending: every GitHub product has a $0 budget; the repo is public so Actions is free.
- YNAB is read-only, via a personal access token kept encrypted on the phone (Android
  Keystore). The token is never in the database, a Lab snapshot, an export file or the repo.

## How features arrive from here

PR #1 is the foundation and now takes fixes only. Once it's merged, every feature below is its
own pull request, listed by name in the Lab tab, tried in BBH Lab, and merged when approved.

## Next (rough order, open to change)

0. **Milestones**: a goal with a deadline rather than a daily habit, e.g. "reach 185 lb by
   March 1". Its own screen: start value, target value, target date, a progress line against
   the pace needed, and what Health Connect measures it from (weight first; could also be a
   step total, a streak length, a lift). Reaching one pays a large one-off reward (much bigger
   than a day's XP) and possibly something else: a badge, a rank flourish, or a cash payout
   once cash buys things. Questions to settle before building: what the reward is; what
   happens if the date passes (extend, fail, partial credit); whether there are checkpoints
   along the way; which measures beyond weight.
1. **Reminders**: a daily "[SYSTEM] quests available" notification, plus a nudge when heat is rising.
2. **Deeper per-quest integrations**: many goals are links out to other apps or sites. Make each
   one smarter where an API or Health Connect signal exists (e.g. pushups/situps from a workout
   app, Duolingo streak). YNAB is done: "categorize & cover" (daily) and "reconcile accounts" (weekly or monthly) auto-complete, and automatic quests can't be checked by hand; tapping one explains what it's waiting for.
3. **Background Health Connect sync** so auto-quests complete without opening the app.
4. **YouTube suggestion engine**: suggest videos tied to quests (a Darebee workout, a piano
   lesson, an ASL lesson) and learn from what you watch.
5. **Weightlifting (a Hevy replacement)**: log workouts (exercises, sets, reps, weight, rest
   timer) with routines and history, plus **progression suggestions**: what weight and reps to do
   next based on what you did last time (e.g. double progression, RPE-based bumps, deloads after
   stalls). Finished workouts complete strength quests on their own, write a workout to Health
   Connect, and train Muscle. Questions to settle before building it: import history from Hevy
   (CSV export)? Which progression style? Plate math, barbell vs. dumbbell? Rest-timer
   notifications?
6. **Rewards**: spend the cash pile on cosmetics (lab coats, the RV, the car wash).
7. **History & charts**: weight trend, steps, calories vs target, per-quest streak calendar.

