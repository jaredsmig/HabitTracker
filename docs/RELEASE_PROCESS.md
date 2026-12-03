# Release process

Two kinds of release exist: **the three most recent production APKs**, plus **one Lab build per
open pull request**. Both are made by `.github/workflows/android.yml`.

## Iteration mode (current)

While the app is taking shape, CI is tuned for cheap, fast loops:

- The core unit tests (the game rules in `core/`) run on every build, PR and production, and
  a failure stops the run. They are quick. Locally: `./gradlew -p tools/core-only :core:test`.
- No R8 on any build (`bbh.minify=false` in `gradle.properties`), so every Lab build is the
  quick unminified one and the `full-preview` label does nothing. Production stays unminified
  too until a minified Lab build has been tried: the app's Room, Hilt, serialization and Health
  Connect code can't have its keep-rules checked without running a minified build.
- Changes that only touch `docs/` or Markdown don't trigger a build, and PR title edits don't
  either (push a commit to rebuild with a new title).
- A run is capped at 20 minutes.

**Locking it in later:** set `bbh.minify=true` (after trying a minified Lab build), then bring
back the fast/full speed selection if it's worth having.

## The loop

1. **A PR opens.** CI runs the tests, builds a BBH Lab APK, publishes it as the prerelease
   `preview-pr-<N>`, and posts a comment on the PR (updated on every push).
2. **You open Breaking Bad Habits → Lab.** Every open PR is listed by its title, which is the
   feature's name. A badge on the tab counts builds you haven't seen. The real app never installs
   a Lab build: **Open in Lab** opens BBH Lab on its own build list, and you install or update
   there (**Try it**), replacing whichever PR Lab had before. Google Play Protect blocked an
   update of the real app as "can install potentially harmful apps", since it installed
   another app (BBH Lab). So the real app installs only its own updates, and BBH Lab only its own
   builds. Neither installs the other. Without BBH Lab yet, **Download** opens the
   build's release page in the browser, once.
3. **You test in BBH Lab.** The banner names the feature and PR. On every launch Lab copies your
   real progress into an in-memory database, so you test against real data and nothing is saved.
   **Switch build** picks another PR (A/B: flip between two). **← Back to main** opens the real app.
   **Build notes:** tap the banner to see what changed, where to look and what to test, and how
   it works, read live from the PR description (its `## What changed`,
   `## Where to look and what to test` and `## How it works` sections), plus the changes on the
   branch that the real app doesn't have yet. Each build in the Lab list has the same **Notes**.
   Editing the PR description updates the notes the next time Lab starts; no rebuild needed.
4. **The PR merges.** CI builds the production APK as `v1.0.<commit count>` and prunes all but
   the newest three. The real app shows the update banner next time you open it.
   **A new push to the same PR** rebuilds it. Lab notices on its next open: the banner shows
   **↑ Update** and the build's card says **Update to newer build**. One tap installs it.
5. **The Lab build is deleted** when the PR closes, merged or not, so it drops out of the list.

## The two apps

| | Breaking Bad Habits | BBH Lab |
|---|---|---|
| Package | `com.breakingbadhabits.app` | `com.breakingbadhabits.app.lab` |
| Icon | green element tile | hazard-yellow element tile |
| Data | on disk (`bbh.db`) | in memory, copied from the real app at launch |
| Banner | update banner when a new version exists | permanent TEST LAB banner |
| Build | `release` | `labFast` (default) or `lab` (minified) |

Both are signed with the same key. The shared key is what lets updates install in place, and
it's what lets Lab read the real app's progress. That read goes through a signature-level
permission, so no other app can make it.

### Signing

The repo is public, so the key is committed only **encrypted**: `app/signing/bbh.jks.enc`
(AES-256, PBKDF2). CI unlocks it with the `BBH_SIGNING_PASSWORD` repository secret, which is also
the keystore and key password. The decrypted `bbh.jks` exists only inside a CI run and is
git-ignored. A build without the secret fails at the first step with a message pointing here.
Local builds without the password fall back to Android's debug key. They run, but won't install
over CI builds.

**Don't lose the password.** Without it, future builds can't be signed with this key, and Android
won't install them over the existing app. You'd have to uninstall it, which loses its data unless
you export first.

### Lab build numbers

Production's `versionCode` is the commit count. A Lab build's is the minutes since 2026 plus a
million instead, so each Lab build is newer than the last one built, whichever PR it's from.
With the commit count, a PR branched from an older `main` had a lower number than the Lab build
already on the phone, and Android's installer refused it as a downgrade, debuggable or not.
The version name still carries the commit count. Lab builds stay debuggable.

### Fast and full Lab builds

R8 (minification) is most of a build's time. A PR gets the unminified `labFast` build unless it
changes dependencies, build config or proguard rules, or adds a `@Serializable` type. In those
cases it gets the minified `lab` build, the same recipe as production. Add the `full-preview`
label to force the full build.

## One-time setup

1. Add the `BBH_SIGNING_PASSWORD` repository secret (Settings → Secrets and variables → Actions).
2. Keep the repo public, so Actions minutes are free and the app can read releases.

## Bootstrapping (first time only)

There's no real app on the phone until the first merge. Either merge PR #1 and install
`BreakingBadHabits-v1.0.<n>.apk` from that release, or install `BBH-lab-pr1.apk` from the
`preview-pr-1` release to look first. After that, everything comes through the app.

`pr-preview-cleanup.yml` only runs once it's on `main`, so PR #1's own Lab build has to be deleted
by hand (or it's swept the next time any PR closes).
