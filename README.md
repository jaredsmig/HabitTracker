# Breaking Bad Habits

A personal Android habit tracker that plays like a leveling anime: your habits are daily quests,
finishing them earns XP, and your avatar climbs from a mild-mannered chemistry teacher to
**Say My Name**. It replaces Finch, starting from the same goal list.

Health Connect fills in what it can: steps, food logged in **Cronometer**, weight and workouts. So
"Weigh myself" ticks itself off, and a calorie limit checks itself against what Cronometer logged.

## The game

| Thing | How it works |
|---|---|
| **Quests** | Daily; fixed weekdays, either a deadline ("must be done that day") or "can slide until next time" (it waits at no cost until its next day comes round, then counts as one miss); N days a week, any days (Darebee and Yoga are 3× a week); or "until done". Some count more than once a day (Brush teeth 0/2). Tap the circle on the right (or swipe right) to check one off; tap anywhere else on it to open its detail view: streak, the last five weeks, XP earned and every action. **See full history** there opens every month as a calendar, with current and best streak, how often it got done in the last 30 and 90 days, and all the XP it earned. |
| **Order and tidying** | Drag a quest by its handle (⋮⋮) to reorder; the order holds on every day. The eye icon hides finished quests. |
| **Skip / snooze / move** | Drag a quest left: past the first mark it says **Skip** (with the heat it adds). **Skip**: the day's first two cost a third of a miss's heat, any more a full miss; streak paused, no XP, and the day can't be perfect. Daily quests get Skip only. Quests on set days are either **must be done that day** (like garbage night: not done = a miss; the detail view has **Move to tomorrow** for when the day itself moves, at no cost) or **can slide until next time** (like laundry: it stays on the list at no cost until its next day, then counts as one miss; dragging further says **Snooze**, which hides it till tomorrow at no cost; the day before its next day there is no Snooze, only Skip). |
| **YNAB** | Two automatic quests. **Categorize & cover** (daily) is done when nothing is uncategorized, unapproved or overspent. **Reconcile accounts** (weekly or monthly) is done once every chosen account was reconciled since the period began. Settings → Sync & connections shows exactly what it sees and adds either quest in one tap. Read-only. Connect with a personal access token, stored encrypted on the phone and nowhere else. |
| **Quest links** | A quest can open a website, an app (Duolingo, Cronometer, YNAB, Pianote…, or any installed app), or a **video picker**: tap ▶, say how long you've got (10 / 20 / 30 / 45 / 60+ min, or Any) and it picks a random video of that length from a YouTube channel, never one of your last ten. The starter Yoga quest picks from Yoga With Adriene. Picking needs a free YouTube Data API key pasted in Settings → Sync & connections, kept encrypted on the phone like the YNAB token. |
| **Milestones** | A goal with a deadline (a weight, a number you enter, a steps or workout total, a quest count or streak). Reaching one is a small boost, 200 XP + 2 per day it ran (max 400, about 2 to 4 good days), and wipes heat; 25/50/75% checkpoints are noted but pay no XP; a passed date pays for the distance covered and can be extended. In Settings → Goals & targets → Milestones; the closest ones also show on Today. |
| **Reminders and background sync** | Two optional daily notifications, each with its own switch and time in Settings: a morning "quests available" and an evening warning that fires only while quests are still open and says what is at stake ("+20 heat at midnight. Finish 3 more to keep your level.", or that a banked shield covers tonight). An hourly background sync lets Health Connect and YNAB complete quests with the app closed (Health Connect needs "background access" allowed in Settings → Sync & connections). |
| **Logging always wins** | **Food diary complete** is a quest you check off once the whole day is in Cronometer; it unlocks once Cronometer has sent some food with calories. With it, a calorie limit only passes on a day it's checked. Checked and still over? An honest miss: the streak breaks and it pays nothing, but no heat. So: complete and under beats complete and over, which beats an incomplete day, which is no better than logging nothing. Cronometer doesn't send meal names and its times aren't reliable, so the app doesn't guess meals. |
| **Targets** | Measured, not checked off: steps, calories, active minutes, activity calories (the Samsung Health rings). Shown as rings or bars at the top of Today, filled from Health Connect. They pay no XP and missing one costs nothing. Goals and on/off are in Settings → Goals & targets. Calories have five choices: **Off**, **Show only** (the default: a "🍽 1,540 kcal logged" tile, no limit), **Fixed**, **Ramp down** or **Below your recent self**. With a limit, the calorie ring shows what's **left**: it starts full, drains as you eat, and past the limit turns red with an overflow arc and a red warning on Today (Settings → Look can switch it back to filling up). Tapping the calorie ring or the food tile opens Cronometer. |
| **Smart goals** | A target can set its own goal, in Settings → Goals. **Ramp to goal**: starts at your recent median (the last 14 days with data) and climbs to your goal by a date, a step each Monday. **Beat recent**: each Monday the week's goal is your median of the 14 days with data before it, plus a percentage (+10% to start), never below a floor. The calorie limit mirrors both going down: **Ramp down** from your median intake to a goal by a date, or **Below your recent self**, your median minus a percentage, never below a "Never below" (1,200 to start). Its median counts only days with food logged, and prefers days marked Food diary complete. Every past day is judged against the goal it had that day. |
| **XP** | A day pays for the share of it you did, not the number of quests: everything due done is a good day, 100 XP; 70% done pays 70. Ten quests or fifty, a good day is 100, so adding quests never earns more. A skip earns no XP (the first two a day cost only a third of a miss in heat). **Perfect day: +20**, the only bonus. Milestones pay their own one-off reward. Heat taxes what a day earns. The Player tab's **How XP works** card shows your numbers, and each popup on Today says where the day stands ("+70 XP · 70% done"). Everything done, the last check shows "[SYSTEM] PERFECT DAY". |
| **Levels & ranks** | A level costs good days: 3 at level 1, 7 at level 5, 14 at level 10, 30 at level 20, then one more each level. Ranks by real time under strong play (about 90% of every day done): Mr. White → Desert Cook (lv 2, a few days) → Heisenberg Rising (lv 3, ~a week) → Heisenberg (lv 5, the hat, ~3 weeks) → The Superlab (lv 8, ~6 weeks) → Empire Business (lv 11, ~3 months) → The One Who Knocks (lv 15, ~5½ months) → Say My Name (lv 22, ~a year). A level gained or lost while the app was closed is announced the next time you open it. |
| **Heat** | Missed quests add heat, relative to the size of the day: a day with everything missed adds 40, half missed adds 20, whether you had 2 quests or 12. The day's first two skips weigh a third of a miss each; more weigh a full miss. Today's chip shows what tonight would add if the rest is left undone. A perfect day burns 25 off and a strong day (90%+ done) 5; a weaker day burns off only the nightly fade. Running hot offers a redemption quest: finish half the day's quests to burn 20 more. Running hot taxes your XP (how much depends on the difficulty). A miss is judged at day's end, when a sliding quest's next day comes round, or on Sunday night for N-a-week quests. |
| **Difficulty** | One setting in Settings → Game rules, three tiers. All earn XP the same way; they differ in what a weak day costs. **🧪 Chemistry Teacher**: a blank day loses ¼ of a level, 60% done or better loses nothing; forgiving heat (10% / 25% tax, fades 2 a day, redemption quest, no blame when a source sent nothing); shields: hold 2, start with 1, earn one when 5 of the last 7 days were strong. **⚗️ The Cook** (default): ⅓ of a level, safe at 75%; forgiving heat; hold 1 shield, earned by 7 strong days in a row. **🎩 The One Who Knocks**: ½ a level, safe at 90%; classic heat (no fade, no redemption, missing data counts) with a heavier tax (25% / 50%); no shields. A strong day is 90% done or more; a shield is spent on its own on a day below the safe line: no XP lost, no heat for its misses, streaks kept. **Pause** (Player tab or Settings) stops all judging while you're sick or away. An old Forgiving setting reads as The Cook, Classic as The One Who Knocks. |
| **Missed days** | A finished day below your tier's safe line loses part of the current level's XP, after the day's gains, so you can drop a level, maybe a rank, with a "[SYSTEM] LEVEL LOST" message. Today shows "−N XP tonight if left like this" when it's coming. Pause days, days with nothing due and shielded days lose nothing. XP never goes below zero. Heat no longer drains XP itself. |
| **Lift** (off by default) | Turn it on in **Settings → Look → Lift tab**; off only hides it, and its data is kept. When on, it is a tab, a Hevy-style workout log: start an empty workout or one from a routine, log sets (weight × reps, warm-up / drop / to-failure), tick a set to start the rest timer, and see last time's numbers beside each set. Routines, workout history, and per-exercise records (heaviest set, best estimated one-rep max, volume). A quest with the auto-complete "Workout logged in Lift" finishes when you finish a workout (any, or one routine). |
| **Stats** | The third tab. Today's numbers on top, then charts for the last week, month or three months: weight (each weigh-in plus a 7-day average, and the change, e.g. "−3.2 lb in 27 days"), steps against each day's goal, calories (against each day's limit when one is set: red when over; faded when the food diary wasn't marked complete; hidden while calories are Off), active time and activity burn when those targets are on, and XP per day with heat and level-ups. Tap a bar or point to read it. Three months shows one bar per 7 days. |
| **Purity** | Your daily XP % (skips and snoozes count as not done) averaged over the last 7 finished days. Just a score. |
| **Auto-complete** | A quest can complete itself from Health Connect: steps ≥ N, any weigh-in, calories ≤ N, or a workout type. Coming back to the app looks at once, then a few more times over two minutes while such a quest is still open, so an entry just made in Cronometer is picked up. |

**Settings** (the fourth tab) is a short menu, each row showing how it is set now:
**Sync & connections** (a Sync now button, Health Connect permissions and what each kind of data brought, today's food from Cronometer record by record, YNAB, background sync; Today and Stats show just one "Synced 3m ago" line that links here), **Goals & targets** (daily targets, rings or bars),
**Reminders**, **Game rules** (difficulty, pause, how the game works), **Look** (Heisenberg, System or
Desert theme, whether Lift shows, row density, card frames, calorie ring, XP popup style), **Lab builds**, **Backup** (export or import your progress as a file;
Android's own Google backup covers the app too) and **About** (version and update check).

Screens stay short: a label and at most one short line, with the longer explanation behind a small
ⓘ you tap. Errors always stay on screen, and the Game guide keeps its full text.

Nothing but your taps and the Health Connect numbers is stored. XP, level, heat and streaks are all
recomputed from that history, so editing a past day re-derives everything. The rules live in
[`core/`](core/src/main/kotlin/com/breakingbadhabits/core) and are unit-tested.

## How changes reach your phone

1. I open a pull request. CI builds it into **BBH Lab**, a second app with a hazard-striped
   "TEST LAB" banner.
2. In the real app, open **Settings → Lab builds**, pick the feature by name, and tap **Try it**. BBH Lab
   starts from a copy of your real progress, held in memory, so nothing you do there is saved.
   Tap the banner for the build's notes: what changed, what to test, and how it works.
   **← Back to main** in the banner returns you to the real app.
3. Like it? **Review & merge** opens the PR. Merging publishes the production build, and the real
   app offers it as an update the next time you open it.

Details: [`docs/RELEASE_PROCESS.md`](docs/RELEASE_PROCESS.md). How updates read releases (no
token needed; the repo is public): [`docs/IN_APP_UPDATES.md`](docs/IN_APP_UPDATES.md). Where this is headed:
[`docs/ROADMAP.md`](docs/ROADMAP.md).

## Building

```bash
./gradlew :core:test          # game rules, any JDK
./gradlew assembleDebug       # needs the Android SDK
./gradlew -p tools/core-only :core:test   # just the rules, no Android plugin (works in a cloud session)
```

Stack: Kotlin, Jetpack Compose (Material 3), Hilt, Room, DataStore, OkHttp + kotlinx.serialization,
Health Connect. minSdk 26. The avatar is drawn in code, not taken from the show.
