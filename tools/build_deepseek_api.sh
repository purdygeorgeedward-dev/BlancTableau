#!/usr/bin/env bash
# Reproducible frontend from an exact audited upstream revision; never download runtime executable JS.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
target="${1:?output assets directory required}"
target="$(realpath -m "$target")"
repo=https://github.com/deepseek-ai/chat-demo.git
revision=cdf9617c5f265d58e0e1805635b2c10a3d41284d
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
git -C "$work" init -q
git -C "$work" fetch --quiet --depth 1 "$repo" "$revision"
git -C "$work" checkout --quiet --detach FETCH_HEAD
test "$(git -C "$work" rev-parse HEAD)" = "$revision"
python3 "$here/patch_deepseek_api.py" "$work"
(
 cd "$work"
 pnpm install --frozen-lockfile
 pnpm type
 pnpm build
 # Preserve dependency license information alongside upstream MIT license.
 pnpm licenses list --prod --json > dist/DEPENDENCY-LICENSES.json
 python3 "$here/deepseek_notices.py" dist
)
test -s "$work/dist/index.html"
test -s "$work/dist/LICENSE"
test -s "$work/dist/DEPENDENCY-LICENSES.json"
# Add both the official license and notices to the packaged output.
printf '%s\n' "$repo $revision" > "$work/dist/UPSTREAM.txt"
mkdir -p "$(dirname "$target")"
rm -rf "$target"
mv "$work/dist" "$target"
