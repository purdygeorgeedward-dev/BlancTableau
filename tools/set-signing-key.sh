#!/usr/bin/env bash
# Run once, in Termux on the phone:  bash set-signing-key.sh
# Makes the app's signing key on the phone and saves it in this repository's
# GitHub Actions secrets. The key and password are never printed or committed.
set -euo pipefail

REPO=purdygeorgeedward-dev/Plain-White-Wrapper
DIR="$HOME/.pww-signing"
KEY="$DIR/pww.keystore"
PASSFILE="$DIR/password"

say() { printf '\n== %s ==\n' "$1"; }

if ! command -v keytool >/dev/null 2>&1 || ! command -v gh >/dev/null 2>&1; then
  say "Installing Java and the GitHub tool"
  pkg install -y openjdk-17 gh
fi

if ! gh auth status >/dev/null 2>&1; then
  say "Sign in to GitHub: copy the code shown, then follow the prompts"
  gh auth login --hostname github.com --git-protocol https --web
fi

existing="$(gh secret list --repo "$REPO")"

umask 077
mkdir -p "$DIR"

if [ ! -s "$KEY" ] || [ ! -s "$PASSFILE" ]; then
  # A different key would stop new builds installing over old ones.
  if printf '%s\n' "$existing" | grep -q '^PWW_KEYSTORE_BASE64'; then
    say "A key is already saved on GitHub. Nothing changed."
    exit 0
  fi
  say "Making the key"
  # Keep any half-made key out of the way instead of deleting it.
  if [ -e "$KEY" ]; then mv "$KEY" "$KEY.old.$(date +%s)"; fi
  PWW_PASS="$(head -c 48 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | cut -c1-32)"
  export PWW_PASS
  keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -alias pww \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Plain White Wrapper" -storepass:env PWW_PASS >/dev/null 2>&1
  printf '%s' "$PWW_PASS" > "$PASSFILE"
  unset PWW_PASS
fi

say "Saving it to GitHub"
base64 "$KEY" | gh secret set PWW_KEYSTORE_BASE64 --repo "$REPO"
gh secret set PWW_KEYSTORE_PASSWORD --repo "$REPO" < "$PASSFILE"
printf '%s' pww | gh secret set PWW_KEY_ALIAS --repo "$REPO"

say "DONE. The signing key is set up."
echo "A backup copy stays in Termux, in ~/.pww-signing"
