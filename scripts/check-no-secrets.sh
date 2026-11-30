#!/bin/sh
# Fails if anything that looks like a secret is tracked by git. The repo is public: see CLAUDE.md.
# Run before committing; CI runs it on every build. A clean result is a net, not proof.
set -eu
cd "$(git rev-parse --show-toplevel)"
fail=0

# 1. File types that should never be tracked. The signing key is allowed only encrypted.
bad_files="$(git ls-files | grep -iE '(\.(jks|keystore|p12|pfx|pem|key)$|(^|/)\.env(\..*)?$|(^|/)local\.properties$|google-services\.json$|(^|/)id_(rsa|ed25519)$)' || true)"
if [ -n "$bad_files" ]; then
  echo "Secret-type files are tracked:"; echo "$bad_files" | sed 's/^/  /'; fail=1
fi

# 2. Well-known credential shapes, and long literals assigned to secret-sounding names.
#    Interpolated values like "Bearer $token" do not match: only literal strings do.
patterns='ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{20,}|gh[ousr]_[A-Za-z0-9]{30,}|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{30,}|xox[baprs]-[A-Za-z0-9-]{10,}|-----BEGIN [A-Z ]*PRIVATE KEY-----|Bearer [A-Za-z0-9._-]{30,}|(api[_-]?key|secret|token|passw(or)?d|auth)[A-Za-z_]*["'"'"']?[[:space:]]*[:=][[:space:]]*["'"'"'][A-Za-z0-9+/_=-]{24,}["'"'"']'
hits="$(git grep -nIiE "$patterns" -- . ':!scripts/check-no-secrets.sh' || true)"
if [ -n "$hits" ]; then
  echo "Possible secrets in tracked files:"; echo "$hits" | cut -c1-160 | sed 's/^/  /'; fail=1
fi

if [ "$fail" -ne 0 ]; then
  echo "Refusing: remove the above (and rotate anything real) before committing."
  exit 1
fi
echo "No secrets found in tracked files."
