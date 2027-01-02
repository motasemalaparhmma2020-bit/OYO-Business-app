#!/usr/bin/env bash
# Workers Builds (Linux x64). Compile the same Kotlin and Compose sources as Android.
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT

if ! javac -version 2>&1 | grep -q '^javac 21\.'; then
  echo 'Preparing JDK 21 for the Kotlin web build'
  base=https://corretto.aws/downloads
  archive=amazon-corretto-21-x64-linux-jdk.tar.gz
  fetch() { curl --proto '=https' --proto-redir '=https' --retry 3 --connect-timeout 20 -fsSL "$1" -o "$2"; }
  fetch "$base/latest_sha256/$archive" "$work/hash"
  checksum=$(awk 'NR == 1 {print $1}' "$work/hash")
  [[ "$checksum" =~ ^[0-9a-fA-F]{64}$ ]] || { echo 'Invalid JDK checksum'; exit 1; }
  fetch "$base/latest/$archive" "$work/jdk.tgz"
  printf '%s  %s\n' "$checksum" "$work/jdk.tgz" | sha256sum -c -
  export JAVA_HOME="$work/java"
  mkdir "$JAVA_HOME"
  tar -xzf "$work/jdk.tgz" --strip-components=1 -C "$JAVA_HOME"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
javac -version

# Use a clean, isolated checkout without the Android Studio Azul vendor pin.
# No machine-specific files, credentials or old output enter the build directory.
mkdir -p "$work/project/gradle"
cp gradlew gradle.properties settings.gradle.kts build.gradle.kts "$work/project/"
cp -R gradle/wrapper gradle/libs.versions.toml "$work/project/gradle/"
for module in androidApp shared webApp; do
  mkdir "$work/project/$module"
  cp -R "$module/build.gradle.kts" "$module/src" "$work/project/$module/"
done
if [[ -d kotlin-js-store ]]; then cp -R kotlin-js-store "$work/project/"; fi
cd "$work/project"
sh gradlew --no-daemon --console=plain --max-workers=2 --no-configuration-cache \
  :webApp:wasmJsBrowserDistribution

dist=webApp/build/dist/wasmJs/productionExecutable
test -s "$dist/index.html" && test -s "$dist/webApp.js" && test -s "$dist/styles.css" || {
  echo 'Incomplete Kotlin web distribution'; ls -la "$dist"; exit 1;
}
find "$dist" -type f -name '*.map' -delete
find "$dist" -type f -name '*.wasm' -size +0c -print -quit | grep -q . || {
  echo 'Missing WebAssembly output'; exit 1;
}
sha=${WORKERS_CI_COMMIT_SHA:-$(git -C "$root" rev-parse HEAD)}
[[ "$sha" =~ ^[0-9a-f]{40}$ ]] || { echo 'Invalid commit ID'; exit 1; }
printf '%s\n' "$sha" > "$dist/version.txt"
node "$root/scripts/generate-offline-shell.cjs" "$dist" "$sha" "$root/scripts/offline-shell-template.js"
mkdir -p "$root/webApp/build/dist/wasmJs"
rm -rf -- "$root/$dist"
cp -R "$dist" "$root/$dist"
mkdir -p "$root/$dist/connect"
cp "$root/connect/"{index.html,connect.js,statement.mjs} "$root/$dist/connect/"
# OYO Admin OS V1.0 — 12 RTL admin screens
mkdir -p "$root/$dist/connect/admin"
cp "$root/connect/admin/"{index.html,styles.css,app.js} "$root/$dist/connect/admin/"
mkdir -p "$root/$dist/store"
cp "$root/connect/store.html" "$root/$dist/store/index.html"
cp "$root/connect/store.js" "$root/$dist/store/store.js"
bash "$root/connect/features.sh" "$root/$dist/connect/runtime" "$work/runtime"
for weight in regular bold; do
  font=$(find "$root/shared/src" -type f -iname "ibm_plex_sans_arabic_${weight}.*" -print -quit)
  if [[ -n "$font" ]]; then cp "$font" "$root/$dist/connect/runtime/$weight.ttf"; fi
done
echo "OYO Kotlin/Wasm ready: $sha"
du -sh "$root/$dist"

