# Breaking Bad Habits — working rules

## This repository is public. These rules are permanent.

Everything committed here is readable by anyone, forever, including in history.

- **No secrets in the repo, ever.** No API keys, access tokens, passwords, cookies, or signing
  keys: not in code, tests, fixtures, docs, build files, CI config, commit messages, PR text or
  comments. The one signing key is committed only encrypted (`app/signing/bbh.jks.enc`); its
  password lives in the `BBH_SIGNING_PASSWORD` GitHub secret.
- **Service credentials are typed into the app by its owner and never leave the phone.** The YNAB
  token (and any future one) is stored only through `TokenVault`, encrypted with a
  non-exportable Android Keystore key. It must never be written to the Room database, a Lab
  snapshot (`Snapshot`), an export file, DataStore, a log line, or a crash message. Do not add a
  build-time or CI path for supplying such a token.
- **No personal data in the repo.** No real budget, health, weight or account figures, no account
  or budget names, no email addresses, no screenshots from the owner's devices. Tests and
  examples use made-up values.
- **CI secrets** are read only through `secrets.*` in workflow `env:` blocks and are never echoed.
- **Before every commit** run `sh scripts/check-no-secrets.sh`. CI runs it too and fails the
  build on a hit. It is a net, not a substitute for looking at the diff.
- **If something sensitive is committed anyway:** stop and tell the owner at once. The secret
  must be rotated; rewriting history is the owner's decision.

## How work ships

- Each feature is its own branch and pull request into `main`. The PR title is the feature's
  name as it appears in the app's Lab tab, so keep it short and plain.
- Every PR body starts with `## Summary`: 3 to 5 one-line bullets in plain words. That is what
  BBH Lab shows by default (tap the Lab banner, or **Notes** on a build in the Lab list). The three
  sections follow it, titled exactly `## What changed`, `## Where to look and what to test` and
  `## How it works`; Lab shows them under "Full notes". Write them for a phone: plain words, short
  bullets, and say where in the app to go and what to try there. The body is public like
  everything else, so no real figures or names in it.
- CI builds every PR into BBH Lab; the owner tries it on the phone and merges. Merging publishes
  the production build, which the app offers as an update. See `docs/RELEASE_PROCESS.md`.
- Never merge a PR or push to `main` unless the owner asks.
- CI is in iteration mode to keep runs short: the core tests run on every build, R8 is still
  off. See the header of `.github/workflows/android.yml`.

## Building and testing

- A cloud session usually cannot compile the Android app (Google's Maven host is blocked), so
  CI is the compiler. Read the job log on failure and fix the root cause.
- The game rules live in `core/` (plain Kotlin) and are tested here:
  `./gradlew -p tools/core-only :core:test --max-workers=1` (retry on a transient download error).
- Put rules in `core/` with tests; keep Android code in `app/` thin around them.
- Nothing is stored but what the owner did and what was measured. XP, levels, heat and streaks
  are recomputed from that history (`Ledger`), so a new rule must be derivable in the replay.
- A database change needs a Room migration that matches the entity exactly, and usually a
  matching field in `Snapshot` (with a default, so older snapshots still load).

## Decisions and preferences

- Ask the owner before building anything that changes how the game works or what data is
  kept. For look-only choices, build both and add a switch in Settings.
- Settled decisions and the feature queue are in `docs/ROADMAP.md`.
- Write app text and docs in plain words; the owner reads on a phone.
