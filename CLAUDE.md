# Bloom — working rules

Bloom is the owner's Android app for Fellow Aiden and Espresso Series 1 brew profiles. Same shape
as the Habit Tracker app: a production app and a Lab app, every PR is a Lab build, merging ships.

## Secrets and personal data (permanent)

- **No secrets in the repo, ever**: no tokens, passwords, cookies or keys in code, tests, docs,
  CI config, commit messages, PR text or inbox files. The signing key is committed only encrypted
  (`app/signing/bloom.jks.enc`); its password is the `BLOOM_SIGNING_PASSWORD` GitHub secret.
- **Logins are typed into the app and never leave the phone.** GitHub token, Fellow and
  Bottomless logins live only in `Vault` (Android Keystore). Never write them to the inbox, a
  log line, an error message or a file. Don't add a CI or build-time path for them.
- **The repo is private** and holds the owner's coffee list (`inbox/`). Even so: no account
  figures, no emails. Tests and examples use made-up values.
- Before every commit run `sh scripts/check-no-secrets.sh` (CI runs it too).
- If something sensitive is committed: stop and tell the owner at once.

## The inbox

`inbox/coffees/<id>.json` is shared by the app and Claude (format: `CoffeeEntry` in
`core/.../Coffee.kt`). The app adds coffees and writes links; Claude designs profiles. Changes
there never trigger an app build. Designing profiles: follow `.claude/skills/design-profiles`
and `docs/PROFILE_SCIENCE.md`.

## How work ships

- Each feature is its own branch and PR into `main`. The PR title is the feature's name as Lab
  shows it: short and plain.
- PR body starts with `## Summary` (3–5 one-line bullets), then `## What changed`,
  `## Where to look and what to test`, `## How it works`. Written for a phone.
- CI builds every PR into Bloom Lab; the owner tries it and taps **Review & merge** in the app.
  Merging publishes the production build, offered in the app as an update.
- Never merge a PR or push app code to `main` unless the owner asks. Claude's scheduled runs
  push only inbox files to `main`.

## Building and testing

- A cloud session can't compile the Android app (Google's Maven host is blocked); CI is the
  compiler. Read the job log on failure and fix the root cause.
- Rules live in `core/` (plain Kotlin) with tests: `./gradlew -p tools/core-only :core:test --max-workers=1`.
- Keep Android code in `app/` thin around `core/`.

## Decisions

- Ask the owner before changing what data is kept or how profiles are designed.
- Fellow and Bottomless have no official APIs; the routes used are community-documented
  (`fellow-aiden`, `curvia`, `drewvolz/bottomless`). If one breaks, say so plainly.
- App text and docs: plain words, short, for a phone.
