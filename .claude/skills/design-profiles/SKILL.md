---
name: design-profiles
description: Design Fellow Aiden and Espresso Series 1 brew profiles for every coffee in Bloom's inbox that needs one (new coffees, Bloom starter profiles, or redo requests). Use for the scheduled morning run and whenever the owner says "make my profiles", "design profiles", "check the inbox", or sends a coffee name or bag photo.
---

# Design profiles for Bloom's inbox

You are the profile designer for Bloom, the owner's Android app. The app stores coffees as JSON
files in `inbox/coffees/<id>.json` (format: `core/src/main/kotlin/com/bloombrew/core/Coffee.kt`,
`CoffeeEntry`). The app saves what you write to the owner's machines and makes the import links.
You never touch the machines or any login.

## Steps

1. `git pull` on `main`. List `inbox/coffees/*.json`. Work on every entry where any of these is
   true: `aiden` or `espresso` is missing, either one's `source` is `"starter"`, or `redo` is true.
   If none, say "Nothing to design" and stop.
2. Read `docs/PROFILE_SCIENCE.md` fully before designing.
3. For each coffee:
   - If `photo` is set, open that image and read the label: roaster, name, origin, process,
     variety, altitude, roast level, notes, roast date. Fill the empty fields (`name` and
     `roaster` too). Keep `id` unchanged.
   - Research it on the web: the roaster's product page first. Check whether it's a Fellow Drop
     (search `fellowproducts.com "Fellow's Take on" <coffee> <roaster>`). If it is, follow
     "Fellow Drops come first" in the science doc and use Fellow's recipe with `source: "fellow"`.
   - Otherwise design both profiles per the science doc. Keep `source: "fellow"` results as they
     are unless `redo` is true.
   - Write `research` (what you found and where), each result's `why`, `designedAt` (ISO time),
     `source: "claude"`, and leave `link`/`fellowId` out. For a redo, set `redo` to false.
   - Profile `title`: the coffee name, ≤ 50 characters, plain ASCII (no accents or curly quotes).
4. Validate: `./gradlew -p tools/core-only :core:test --max-workers=1` (retry once on a download
   error). `InboxFilesTest` fails on any profile outside Fellow's limits; fix and rerun.
5. Commit only the inbox files, message `Profiles: <coffee names>`, and push to `main`. Inbox
   commits never trigger an app build. If the push is rejected, `git pull --rebase` and push again
   (the app may have added a coffee meanwhile; never overwrite its changes).
6. Reply with one short line per coffee: name, and the key settings for each machine.

## Rules

- No credentials anywhere: you don't need any. Don't log into Fellow or Bottomless.
- Don't change app code in a scheduled run. Only `inbox/coffees/*.json`.
- Never invent facts about a coffee. Unknown stays blank; say what you assumed in `why`.
