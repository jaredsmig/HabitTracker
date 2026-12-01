# Today's calorie limit

## Why

Cronometer sets the day's calorie budget from the morning weigh-in. The owner wants BBH's
calorie limit to match it for that day, with no digging through Settings. Health Connect has no
record for a calorie goal, and Cronometer doesn't let you copy the number, so it is typed in.

## What it does

- Tap the calorie ring on Today: opens Cronometer (unchanged).
- Press and hold the ring: one number box, keyboard up. Type the number, tap **Set**.
  An empty box clears it.
- The number is the calorie limit for that day only. The next day falls back to the normal
  setting (Fixed, Ramp, Below recent, Show only).
- The ring shows "today" under it while a day's number is in use.
- With the calorie target on "Show only", the food tile takes the same press and hold; a
  typed number turns on a limit for that day only.

## Non-goals

- No reading from Cronometer or Health Connect. No reminders to set it.
- No change to XP or heat: calorie limits are measures and pay or cost nothing.

## Approaches

- Clipboard chip: rejected, Cronometer doesn't allow copying the number.
- Sheet with "Open Cronometer" and a box: more taps than needed.
- **Chosen:** tap opens Cronometer, press and hold types the number.

## How

- Stored per date in a new Room table `day_limits` (date, calories). Nothing is wiped;
  tomorrow simply has no row. A migration adds it, and `Snapshot` gets a defaulted list.
- Core: `Targets.evaluate` / `goalDetail` take the day's typed limits. A typed calorie limit
  wins over the mode for that date (`GoalBasis.TYPED`), and judges the day even when the
  target is on Show only. Tests in core.
- Builder's calls: the box accepts 500 to 9,999 kcal; anything else is refused with a short
  message.
