# In-app updates and the Lab list

The repo is **public**, so the app reads its own releases straight from the GitHub API with no
token: the update banner in the real app and the feature list in Settings → Lab builds both just work.

Nothing personal is published. Your quests, check-ins and health data live only in the app's
database on your phone (and in your Google backup / export files). The repo holds code, and the
signing key only in encrypted form (see RELEASE_PROCESS.md → Signing).

## Optional: a token for a higher rate limit

Unauthenticated GitHub API calls are limited to 60 an hour per IP address. Each app open costs
about three, and opening a build's notes in Lab costs two more the first time (they're then kept
until the app closes), so this only matters if you open the app constantly. If it ever does, add a
fine-grained read-only token for this repo as the `UPDATE_READ_TOKEN` secret, and the next build
will carry it.

## What happens when

| Situation | Result |
|---|---|
| No network / GitHub down / rate limited | No banner, an error in the Lab list. The app works normally. |
| A release still uploading | Ignored until `latest.json` is there. |
| Download or installer fails | Opens the release page in your browser instead. |
| First install of anything | Android asks you to allow "install unknown apps" for Breaking Bad Habits once. |
