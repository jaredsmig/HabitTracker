# Breaking Bad Habits

A personal Android habit tracker that plays like a leveling anime: your habits are daily quests,
finishing them earns XP, and your avatar climbs from a mild-mannered chemistry teacher to
**Say My Name**. It replaces Finch, starting from the same goal list.

Health Connect fills in what it can: steps, food logged in **Cronometer**, weight and workouts. So
"Weigh myself" ticks itself off, and a calorie limit checks itself against what Cronometer logged.

## The game

| Thing | How it works |
|---|---|
| **Quests** | Daily; fixed weekdays (optionally with a grace day or two to make up a miss for half XP); N days a week, any days (Darebee and Yoga are 3× a week); or "until done". Some count more than once a day (Brush teeth 0/2). Tap the circle on the right (or swipe right) to check one off; tap anywhere else on it to open its detail view: streak, the last five weeks, XP earned and every action. |
| **Order and tidying** | Drag a quest by its handle (⋮⋮) to reorder; the order holds on every day. The eye icon hides finished quests. |
| **Skip / snooze** | Drag a quest left: past the first mark it says **Skip** (with the heat it adds), further on it says **Snooze** (today only). Letting go early does nothing. Both are also in the quest's detail view. **Skip** today: costs a third of what missing it would, streak paused, no XP, and the day can't be perfect. **Snooze** to tomorrow: nothing lost today, but tomorrow you owe it twice. |
| **YNAB** | Two automatic quests. **Categorize & cover** (daily) is done when nothing is uncategorized, unapproved or overspent. **Reconcile accounts** (weekly or monthly) is done once every chosen account was reconciled since the period began. Settings → Sync & connections shows exactly what it sees and adds either quest in one tap. Read-only. Connect with a personal access token, stored encrypted on the phone and nowhere else. |
| **Milestones** | A goal with a deadline (a weight, a number you enter, a steps or workout total, a quest count or streak). Reaching one pays 500 XP + 80 per day it ran (max 15,000) and wipes heat; 25/50/75% checkpoints pay 5% each; a passed date pays for the distance covered and can be extended. From the Player tab. |
| **Reminders and background sync** | Two optional daily notifications, each with its own switch and time in Settings: a morning "quests available" and an evening warning that fires only while quests are still open. An hourly background sync lets Health Connect and YNAB complete quests with the app closed (Health Connect needs "background access" allowed in Settings → Sync & connections). |
| **Logging always wins** | **Food diary complete** is a quest you check off once the whole day is in Cronometer; it unlocks once Cronometer has sent some food with calories. With it, a calorie limit only passes on a day it's checked. Checked and still over? An honest miss: the streak breaks and it pays nothing, but no heat. So: complete and under beats complete and over, which beats an incomplete day, which is no better than logging nothing. Cronometer doesn't send meal names and its times aren't reliable, so the app doesn't guess meals. |
| **Targets** | Measured, not checked off: steps, staying under a calorie limit, active minutes, activity calories (the Samsung Health rings). Shown as rings or bars at the top of Today, filled from Health Connect. Hitting one earns +30 XP; missing one costs nothing. Goals and on/off are in Settings. The calorie ring shows what's **left** by default: it starts full, drains as you eat, and past the limit turns red with an overflow arc and a red warning on Today (Settings → Look can switch it back to filling up). |
| **Smart goals** | An "at least" target (steps, active time, activity burn) can set its own goal, in Settings → Goals. **Ramp to goal**: starts at your recent median (the last 14 days with data) and climbs to your goal by a date, a step each Monday. **Beat recent**: each Monday the week's goal is your median of the 14 days with data before it, plus a percentage (+10% to start), never below a floor. Every past day is judged against the goal it had that day. The calorie limit stays a fixed number. |
| **XP** | 10 per unit, +15 for finishing a quest, +50 for a perfect day. Streaks add up to +50%. |
| **Levels & ranks** | Mr. White → Desert Cook → Heisenberg Rising → Heisenberg (the hat, ~2 weeks in) → The Superlab → Empire Business → The One Who Knocks → Say My Name (~5 months). |
| **Heat** | Missed quests add heat, relative to the size of the day: a day with everything missed adds 40, half missed adds 20, whether you had 2 quests or 12. A skip weighs a third of a miss. Today's chip shows what tonight would add if the rest is left undone. Perfect days burn heat off. Running hot taxes your XP (−15%, then −40% when Wanted). A miss is judged at day's end, when a grace period runs out, or on Sunday night for N-a-week quests. |
| **Forgiving heat** | The default penalty style: a lighter XP tax (10% Hot, 25% Wanted), heat fades by 2 a day, every 3 perfect days earn a shield (hold 2) that takes a day of misses, a redemption quest burns 20 extra heat when you're at 50 or more, and an auto quest isn't held against you on a day its source sent nothing. **Pause** (Player tab or Settings) stops all judging while you're sick or away. Settings can switch back to Classic. |
| **Level down (Classic)** | Under Classic, heat also takes XP away: every night that ends Hot drains 2% of the XP span of the level you're in, every night that ends Wanted drains 5% (about 14 or 36 XP a night at level 15). Stay hot long enough and you drop a level, maybe a rank, with a "[SYSTEM] LEVEL LOST" message. Cooling below 50 stops it; a milestone's heat wipe stops that night's drain. Today shows "−N XP tonight" when it's coming. XP never goes below zero. Forgiving never drains. |
| **Purity** | Share of quests done over the last 7 days. |
| **Auto-complete** | A quest can complete itself from Health Connect: steps ≥ N, any weigh-in, calories ≤ N, or a workout type. |

**Settings** (the fourth tab) is a short menu, each row showing how it is set now:
**Sync & connections** (a Sync now button, Health Connect permissions and what each kind of data brought, today's food from Cronometer record by record, YNAB, background sync; Today and Vitals show just one "Synced 3m ago" line that links here), **Goals & targets** (daily targets, rings or bars),
**Reminders**, **Game rules** (penalty style, pause, how the game works), **Look** (Heisenberg, System or
Desert theme, row density, card frames, calorie ring, XP popup style), **Lab builds**, **Backup** (export or import your progress as a file;
Android's own Google backup covers the app too) and **About** (version and update check).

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
