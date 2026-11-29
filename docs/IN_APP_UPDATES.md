# In-app updates and the Lab list: one-time setup

The repo is private, so the app reads its releases through the GitHub API with a **read-only
token baked in at build time**. Without it nothing breaks: the update banner never shows and the
Lab tab says it isn't set up.

## Setup

1. Create a **fine-grained personal access token** with access to *only* `jaredsmig/HabitTracker`,
   with **Contents: Read-only** permission and nothing else.
2. In the repo: Settings → Secrets and variables → Actions → New repository secret, named
   `UPDATE_READ_TOKEN`.

The next build carries it. Builds made before the secret existed don't have it, so install one
built afterwards, from the release page, once.

> **It expires.** Fine-grained tokens last at most a year. If the update banner and Lab list go
> quiet, check the token first.

## The trade

The token can be extracted from the APK. That's accepted, as in InfinityBottle: the APK is only
ever downloaded from this private repo, and the token can only *read* this one repo. Your
progress is never in an APK. It lives in the app's database on your phone.

## What happens when

| Situation | Result |
|---|---|
| No token / no network / GitHub down | No banner, empty Lab list with a message. The app works normally. |
| A release still uploading | Ignored until `latest.json` is there. |
| Download or installer fails | Opens the release page in your browser instead. |
| First install of anything | Android asks you to allow "install unknown apps" for Breaking Bad Habits once. |
