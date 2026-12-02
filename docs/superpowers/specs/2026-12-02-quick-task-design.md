# Quick task

## Why

The owner is replacing Google Tasks. A one-off reminder ("buy contacts", "a gift for a friend")
takes too long to add today: the full quest screen, an icon typed in through the emoji
keyboard, and an "Until done" schedule that never costs anything, so a task the owner wants
done by a certain day doesn't push back. The owner wants a fast way to add one, with an
optional due date, and a penalty that keeps growing while it's overdue. It stays on the list;
it never disappears.

## Goals

- Add a one-off in a few seconds from Today: a name, an optional due date, then Save.
- No typing an icon.
- A due one-off that isn't done costs a miss on its due day, and one more miss each day
  after that, until it's done.
- One-offs sit at the top of Today.

## Non-goals (the owner said: don't change anything else)

- Repeating quests, the full add/edit screen's existing fields, subtasks, starring, times of
  day: unchanged / not added.
- How heat, XP, shields, redemption and pause work: unchanged. The penalty is ordinary misses
  fed into the existing rules.
- One-offs without a due date: exactly as they work now (never judged, never cost anything).
- The order of everything else on Today (usual time, or your own dragged order): unchanged.

## Anti-goals

- A quick task with a due date that can be dodged by ignoring it.
- A quick-add flow that needs the keyboard's emoji page or any field besides the name.

## Approaches (penalty)

- **A. Growing misses (chosen).** Overdue one-offs count as misses through the normal heat
  and day share: 1 on the due day, then 2, 3, … Uses what exists; the owner asked for
  "penalize me in the app" without changing how the app works.
- B. Growing XP loss that doubles each day: rejected, it goes around heat and shields.

## What the owner sees

**Quick add.** A new button on Today (next to the existing + new-quest button, which still
opens the full screen) opens a panel from the bottom with the keyboard up:

```
New task
▌Buy contacts
[Today] [Tomorrow] [Pick a day…]        (none picked = no due date)
                              🛒   Save
```

- Enter on the keyboard or **Save** adds it. An empty name can't be saved.
- The icon is picked from the name by a small keyword table (buy/shop → 🛒, gift/present →
  🎁, call/phone → 📞, email/mail → ✉️, pay/bill → 💳, doctor/dentist/appointment → 🩺,
  book/schedule → 📅, clean → 🧹, fix/repair → 🔧, otherwise ✅). Tapping it opens a grid of
  about 30 common icons. No keyboard.
- It creates an ordinary "Until done" quest: target 1, no auto rule, no link, created today.

**On Today.**
- Open one-offs come first: overdue ones (most overdue first), then by due date, then ones
  with no date in their existing order. Everything else follows in its usual order.
- A one-off with a due date shows a small line under its name: "Due today", "Due tomorrow",
  "Due Fri", "Due Dec 18", and once past due, in red: "Overdue · 1 day", "Overdue · 3 days".

**Edit screen.** On an "Until done" quest only, a **Due date** row: pick a day, or clear it.
Nothing else on that screen changes.

## The rule (core, replayed from history like everything else)

A one-off with a due date `due`, not finished before the day being replayed (`date`), not
archived:

- `date` before `due`: as now: shown, not judged, costs nothing.
- `date` on or after `due`: it is owed `n` occurrences, where `n` is 1 on the due day and
  grows by 1 for each later day that isn't a pause day (pause days are never judged and don't
  add to `n`).
  - Done that day: judged 1, done (it earns its share like any quest done that day). The
    penalty stops; it's finished.
  - Not done: judged `n`, missed `n`. Today's count is a projection, like any open quest; it
    only lands at midnight.
- Skip or snooze on and after the due day don't dodge it: the swipe actions aren't offered
  on it there, and a stored mark is ignored (treated as not done).
- Its streak doesn't matter (a one-off), and it never "slides".
- Changing or clearing the due date re-judges the past (the whole history replays), which is
  how every edit already works.

Because heat is relative to the day's size (`heatFor`), the penalty is capped at a blank day's
heat per day (40), but an overdue task quickly dominates the day: a few days overdue drags the
day's done share down, which cuts XP and triggers the tier's weak-day XP loss. That is the
"bigger and bigger" pressure, inside the existing rules.

## Storage

- `Habit.dueOn: LocalDate?` in core (null = no due date; only meaningful on Until done).
- Room: `HabitEntity.dueOn: String?` (ISO date), migration 12 → 13 adds the nullable column.
  `Snapshot` carries habits as `HabitEntity`, so the field travels with a default of null and
  older snapshots still load.

## Tests (core)

- No due date: unchanged behaviour (never judged).
- Before due: not judged. Due day not done: 1 miss. Each later day: 2, 3, … Pause day: not
  judged and `n` doesn't grow. Done late: judged 1 done, no more misses after. Archived: none.
- A snooze/skip mark on an overdue one-off doesn't avoid the miss.
- Today ordering helper: overdue first, then by due date, then undated, then the rest.
- Icon guess from the name.

## Builder's calls (owner can veto)

- The due line under the name and the edit-screen Due date row (owner approved).
- Quick add button: a second small button beside the existing + on Today's header.
- The keyword table and icon grid contents.
- Pause days don't grow `n`.
- Skip/snooze aren't offered on an overdue or due-today dated one-off.

## Added after review (owner approved)

- **No past due dates.** The date pickers (quick add and edit screen) only offer today or later.
  The core still counts from `max(due, createdOn)` as a guard.
- **Off Today until 7 days before the due date.** A dated one-off has no row on Today before
  `due − 7 days` (unless it was checked off that day). Coming up lists it from that day on.
  It is always in **All quests**, where a one-off gets a ✓ button to check it off early (marks
  it done today).
- **Snooze on one-offs.** The usual snooze swipe (hide for today, back tomorrow, no cost):
  any time on an undated one-off, and on a dated one only *before* its due date. From the due
  date on there is no snooze, and a stored snooze is ignored, so the penalty can't be dodged.
