# Getting Bloom running

## Right now (no setup)

1. Open the **bloom-bootstrap** download link Claude gave you, on your phone, and install
   `Bloom.apk` (allow "install unknown apps" for your browser once).
2. In Bloom → **Settings**, add your **Fellow** login (tap *Test Fellow login*: it should find
   your Aiden and Series 1) and your **Bottomless** login.
3. **Coffees → Bottomless** pulls in your recent orders. Each coffee gets:
   - Fellow's own recipe if it's a Fellow Drop (*From Fellow*, green), with Fellow's import link;
   - otherwise Bloom's instant *Starter* profiles (grey).
4. Open a coffee → **Can't wait? Save the starters now** puts them on your machines and gives you
   two `brew.link` links (**Open in Fellow**).

Until the repo below exists, coffees stay on the phone and Claude can't design for them.

## Once (about 5 minutes): Bloom's own repo, so Claude can design profiles

1. On github.com create a **private** repo named **`bloom-brew`**, empty (no README).
2. Let Claude reach it: open github.com/apps/claude/installations/select_target, pick your
   account, and add `bloom-brew` to the repositories the Claude app can use.
3. In the repo: Settings → Secrets and variables → Actions → **New secret**
   `BLOOM_SIGNING_PASSWORD` = a long random password (keep a copy in your password manager).
4. Tell Claude: **"bloom-brew is ready"**. Claude pushes the code; the first build makes the
   signing key and publishes Bloom `v1.0.x`.
5. Make a token: github.com → Settings → Developer settings → Fine-grained tokens → Generate.
   Repository access: only `bloom-brew`. Permissions: **Contents** and **Pull requests** →
   Read and write. Paste it in Bloom → Settings → GitHub.
6. The bootstrap app was signed with a temporary key, so for the first real version:
   **Refresh** once (uploads your coffees to the repo), uninstall Bloom, install `Bloom-v1.0.x.apk`
   from the repo's Releases, and re-enter the logins. After that, updates install in place.

Claude's morning run then designs a profile for every new coffee; Bloom shows them as
*AI designed (Claude)* with **Save to my machines and make links**.
