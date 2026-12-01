# Release process

Same loop as the Habit Tracker app. `.github/workflows/android.yml` makes two kinds of release:

- **A PR opens:** core tests run, a **Bloom Lab** APK is built and published as the prerelease
  `preview-pr-<N>`, and a comment on the PR says how to try it (updated on every push).
- **A PR merges (push to `main`):** the production APK is published as `v1.0.<commit count>` with
  a `latest.json` next to it. The newest three are kept. `pr-preview-cleanup.yml` deletes the
  PR's Lab build when it closes.

Inbox commits (`inbox/**`), docs and `.claude/**` never trigger a build.

## On the phone

1. **Bloom → Lab** lists every open PR. **Try it** downloads that build and hands it to Android's
   installer; it goes into *Bloom Lab* (yellow icon and banner), beside the real app.
2. **Notes** shows the PR description. **Review & merge** asks once, then merges.
3. A few minutes later the real Bloom shows **Update ready**. One tap installs it.

The repo is private, so the app reads releases with the GitHub token you saved in Settings
(Contents and Pull requests: Read and write). Bloom Lab is a separate app: give it the token too.

| | Bloom | Bloom Lab |
|---|---|---|
| Package | `com.bloombrew.app` | `com.bloombrew.app.lab` |
| Icon | brown | yellow |
| Build type | `release` | `lab` (debuggable, so an older PR can install over a newer one) |

## Signing

The key is committed only **encrypted** (`app/signing/bloom.jks.enc`, AES-256, PBKDF2). The
`BLOOM_SIGNING_PASSWORD` repository secret unlocks it and is also the key's password. The very
first build on `main` makes the key, commits the encrypted copy (`[skip ci]`), and signs with it.

**Don't lose the password.** Without it, new builds can't install over the existing app.

## One-time setup

1. Add the `BLOOM_SIGNING_PASSWORD` secret (repo Settings → Secrets and variables → Actions):
   a long random password, also saved in your password manager.
2. Push `main` (or run the workflow from the Actions tab) to make the first production release.
