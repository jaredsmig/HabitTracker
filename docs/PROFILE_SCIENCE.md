# How Bloom designs a profile

This is the reasoning Claude follows (and Bloom's starter rules boil down). Read it top to bottom
before designing. Plain words, real coffee science.

## The goal

Brewed coffee tastes best around **19–22% extraction** (how much of the dry coffee dissolved) at
a strength that suits the method. Under-extracted coffee is sour, thin and salty; over-extracted
is bitter, dry and hollow. Every lever below moves extraction or strength. Change one thing at a
time when redoing a profile.

## What to find out about the coffee first

Search the roaster's own page first, then importers and competition write-ups. Collect:

| Fact | Why it matters |
|---|---|
| Roast level (from the roaster's words, the bag colour in the photo, or "espresso/omni/filter roast") | The biggest lever: sets the temperature band |
| Process: washed, natural, honey, anaerobic, co-ferment, wet-hulled | Solubility and how loud the fruit already is |
| Altitude (masl) | Higher grown = denser = harder to extract |
| Variety: Gesha, SL28/34, Ethiopian landraces, Pink Bourbon, Caturra, Castillo… | Dense florals want heat; some are delicate |
| Decaf method (EA/sugarcane, Swiss Water, CO2) | Decaf is porous, extracts fast, goes flat if pushed |
| Tasting notes | What success should taste like |
| Roast date | Under ~7 days: lots of CO₂, longer bloom; over ~6 weeks: shorter bloom, a bit hotter |
| Is it a Fellow Drop? | Then Fellow's own recipe wins (see below) |

Write what you found in the entry's `research` field (two or three plain sentences, with where
it came from), and fill any empty facts (`origin`, `process`, `variety`, `altitudeMasl`,
`roastLevel`, `tastingNotes`). Never invent facts: leave unknowns blank and say so.

## Fellow Drops come first

Fellow posts "Fellow's Take on <Coffee> by <Roaster> | Brew Recipe" on its Brew Talks blog for
every Drop, with brew.link profile links for the Aiden and the Series 1. If the coffee is a Drop:

- Set `fellowDrop: true`.
- Use Fellow's profile as the result with `source: "fellow"`, its brew.link as `link`, and the
  post's URL as `reference`. Don't redesign it unless the owner asked for a redo.
- Shared links can be read without logging in:
  `GET https://l8qtmnc692.execute-api.us-west-2.amazonaws.com/v1/shared/<code>` (Aiden) and
  `/v2/shared/<code>/espresso` (Series 1). The app also does this itself when a coffee is added.

Learn from Fellow's recipes too. What they publish follows the same pattern as below: light,
high-grown coffees around 96°C (205°F) at 1:17 with a 2–3x bloom; darker roasts down to 85°C
(185°F) at about 1:16; temperature and ratio adjusted before anything else.

## Aiden (drip)

The Aiden brews in two modes; one profile holds both. `ss*` = single serve (a mug), `batch*` =
a carafe. Fields and the limits Fellow's server enforces:

| Field | Range | What it does |
|---|---|---|
| `ratio` | 14–20, steps of 0.5 | Water per gram of coffee. Higher = lighter body, more clarity, more extraction |
| `bloomEnabled`, `bloomRatio` | 1–3x, steps of 0.5 | Water for the bloom, as a multiple of the coffee's weight |
| `bloomDuration` | 1–120 s | How long CO₂ gets to escape |
| `bloomTemperature` | 50–99 °C, steps of 0.5 | |
| `ssPulsesNumber`, `ssPulsesInterval` | 1–10 pulses, 5–60 s apart | More, shorter pulses = more agitation = more extraction |
| `ssPulseTemperatures` | one per pulse, 50–99 °C | Rising for light roasts, falling for dark |
| `batchPulses*` | same | Carafe batches need fewer, longer pulses (the bed is deeper) |
| `title` | ≤ 50 chars, A–Z a–z 0–9 space !@#$%&*-+?/.,:)( | No accents or curly quotes |

Starting points by roast (°C):

| Roast | Temp | Ratio | Bloom | Pulses (single serve) |
|---|---|---|---|---|
| Light | 95–96.5 | 1:16.5–17 | 2.5–3x, 35–45 s | 3–4, every 15–20 s, rising +0.5–1° |
| Medium-light | 93.5–95 | 1:16.5 | 2.5x, 35–40 s | 3, every 20 s |
| Medium | 92–93 | 1:16 | 2x, 35–40 s | 3, every 25 s |
| Medium-dark | 89.5–91 | 1:15.5–16 | 2x, 40–45 s | 2, every 30 s, falling |
| Dark | 85–88 | 1:15.5 | 2x, 45 s | 2, every 30 s, falling 1–1.5° |

Then nudge:

- **Altitude:** ≥ 2000 m +1°; 1700–2000 m +0.5°; under 1200 m −0.5°.
- **Dense florals** (Gesha, SL28/34, Ethiopian landraces, most Kenyans): +0.5° and favour 1:17;
  they reward heat and clarity.
- **Natural / honey:** −0.5°, ratio +0.5. Already sweet and soluble; keep the fruit clean.
- **Anaerobic / co-ferment / infused:** −1°, ratio +0.5, fewer pulses. Too hot turns them boozy.
- **Decaf:** −1.5°, bloom 30 s, ratio 16. Porous; extracts fast and goes woody if pushed.
- **Very fresh** (< 7 days off roast): bloom +10 s. **Older** (> 6 weeks): bloom −10 s, +0.5°.
- Bloom temperature: same as the first pulse, or +0.5° for light roasts.
- Batch: 2 pulses, 30 s apart, around the single-serve temperature (a deeper bed extracts more).

## Espresso Series 1

A pressure-profiling machine: pre-infusion → up to 10 pressure stages → optional ramp-down. One
temperature for the whole shot. Limits enforced by Fellow's server:

| Field | Range | Notes |
|---|---|---|
| `dose` | 6–30 g | 18 g is the default basket |
| `ratio` | ≤ 5 | yield = dose × ratio |
| `temperature` | 50–94 °C | 94 is the ceiling |
| `preInfusionEnabled`, `preInfusionFillFlowRate` (mL/s), `preInfusionHoldPressure` (bar), `preInfusionDuration` (s) | | When off, send the three as `null` |
| `infusion` | list of `{duration ≤ 120 s, pressure ≤ 9 bar}` | The main curve |
| `rampDownEnabled`, `rampDownEndPressure` ≤ 9, `rampDownDuration` | | Easing off late cuts bitterness and channeling |
| `decliningTemp` | `"on"` / `"off"` | Temperature falls through the shot: good for dark roasts |
| `grindSize` | 0–10 | Advisory only (the machine has no grinder) |
| `transition` | `"smooth"` | |
| `adaptive` | true / false | Leave false unless you know why |

Starting points:

| Roast | Temp | Ratio | Pre-infusion | Curve | Ramp-down |
|---|---|---|---|---|---|
| Light | 93.5–94 | 1:2.3–2.6 (or a 1:3 "turbo" at 6 bar for very light) | 3 bar, flow 4, 8–10 s | 7 bar 8 s → 8 bar 16 s | to 6 bar over 6 s |
| Medium-light | 93–93.5 | 1:2.2–2.3 | 3 bar, 8 s | same, shorter | to 6 bar |
| Medium | 91.5–92.5 | 1:2 | 3 bar, flow 4.5, 6 s | 9 bar 24 s | to 6 bar over 5 s |
| Medium-dark | 89–90 | 1:2 | 2.5 bar, 4 s | 9 bar 8 s → 7 bar 12 s (lever-style) | to 5 bar, declining temp on |
| Dark | 86.5–88 | 1:1.8 | 2.5 bar, 4 s | same | to 5 bar, declining temp on |

Why: light roasts are dense and hard to wet, so a long low-pressure soak saturates the puck
evenly, and a softer peak with a longer ratio gives sweetness instead of sourness. Dark roasts
dissolve fast, so a short soak, a peak, then a declining "lever" curve keeps them syrupy rather
than ashy. Apply the same altitude, process and decaf nudges as the Aiden (−0.5 to −1.5°).
For milk drinks (the owner's `note` says so), go a little shorter (ratio −0.2) for body.

## Redesigning from feedback

When `redo` is true, read `feedback` and change the fewest levers:

| Tastes | Aiden | Series 1 |
|---|---|---|
| Sour, thin, salty | +1° or ratio +0.5, or one more pulse | +1°, ratio +0.2, longer pre-infusion |
| Bitter, dry, harsh | −1° or ratio −0.5, fewer pulses | −1°, ratio −0.2, add or deepen the ramp-down |
| Flat, muddy, no sweetness | +0.5°, longer bloom | longer soak, lower peak (8 bar) |
| Too strong / heavy | ratio +0.5 | ratio +0.2 |
| Too weak / watery | ratio −0.5 | ratio −0.2 |
| Boozy, over-fermented (naturals) | −1°, fewer pulses | −1° |

Say in `why` what changed and why. Clear `redo` (set it to false) when done; keep `feedback`.

## Writing the result

For each machine write `source: "claude"`, the `profile`, a plain-words `why` (2–4 sentences:
which facts drove which settings), and `designedAt`. Leave `link` and `fellowId` empty: the app
saves the profile to the machine and fills those. Profiles must already be inside the limits
above; the app snaps anything out of range, but don't rely on it.
