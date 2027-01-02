#!/usr/bin/env bash
# Add the authenticated Connect UI to the same Kotlin/Wasm distribution.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
dist=${1:?distribution directory required}
mkdir -p "$dist/connect/runtime" "$dist/store"
cp "$root/connect/"{index.html,connect.js,statement.mjs} "$dist/connect/"
cp "$root/connect/store.html" "$dist/store/index.html"
cp "$root/connect/store.js" "$dist/store/store.js"
cp "$root/connect/admin.html" "$dist/admin.html"
# OYO Admin OS V1.0 — installable RTL PWA (12 screens) served under /admin/
mkdir -p "$dist/connect/admin"
cp "$root/connect/admin/"* "$dist/connect/admin/"
for page in privacy.html terms.html data-deletion.html; do
  cp "$root/webApp/src/webMain/resources/$page" "$dist/$page"
done
for weight in regular bold; do
  font=$(find "$root/shared/src" -type f -iname "ibm_plex_sans_arabic_${weight}.*" -print -quit)
  if [[ -n "$font" ]]; then cp "$font" "$dist/connect/runtime/$weight.ttf"; fi
done
# Existing optional local OCR / AI runtimes; no remote secrets in assets.
if [[ ${OYO_SKIP_OPTIONAL_RUNTIME:-0} != 1 ]]; then
  scratch=$(mktemp -d)
  trap 'rm -rf -- "$scratch"' EXIT
  bash "$root/connect/features.sh" "$dist/connect/runtime" "$scratch" || echo 'Optional OCR/AI assets unavailable; manual input remains available.' >&2
fi
