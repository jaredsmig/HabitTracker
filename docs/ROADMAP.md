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

## Decisions so far

- Two apps (real + BBH Lab), not one swapped in place: unfinished code never touches real data.
- Misses tax XP (heat) but never take progress away.
- Backup: Android auto-backup + manual export file; no cloud backend for now.
- Look-only choices get built both ways with a switch in Settings rather than a question.

## Next (rough order, open to change)

1. **Reminders**: a daily "[SYSTEM] quests available" notification, plus a nudge when heat is rising.
2. **Deeper per-quest integrations**: many goals are links out to other apps or sites. Make each
   one smarter where an API or Health Connect signal exists (e.g. pushups/situps from a workout
   app, Duolingo streak, YNAB "categorized today").
3. **Background Health Connect sync** so auto-quests complete without opening the app.
4. **YouTube suggestion engine**: suggest videos tied to quests (a Darebee workout, a piano
   lesson, an ASL lesson) and learn from what you watch.
5. **Rewards**: spend the cash pile on cosmetics (lab coats, the RV, the car wash).
6. **History & charts**: weight trend, steps, calories vs target, per-quest streak calendar.
7. **Backup/export** of progress to a file.
