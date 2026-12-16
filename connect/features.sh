#!/usr/bin/env bash
# Copy browser runtimes only. No secret, model, customer image or server code in ASSETS.
set -euo pipefail
target=$1
pkg=$2
mkdir -p "$target"
npm install --prefix "$pkg" --no-save --no-audit --no-fund --ignore-scripts tesseract.js@6.0.1 tesseract.js-core@6.0.0 @tesseract.js-data/eng@1.0.0 @wllama/wllama@2.3.7
modules=$pkg/node_modules
cp "$modules"/tesseract.js/dist/{tesseract.esm.min.js,worker.min.js} "$target/"
cp "$modules"/tesseract.js-core/tesseract-core-lstm.wasm.js "$target/"
cp "$modules"/@tesseract.js-data/eng/4.0.0_best_int/eng.traineddata.gz "$target/"
cp "$modules"/@wllama/wllama/esm/index.min.js "$target/wllama.js"
cp "$modules"/@wllama/wllama/esm/single-thread/wllama.wasm "$target/"
for module in tesseract.js tesseract.js-core @wllama/wllama @tesseract.js-data/eng; do
  for f in "$modules/$module/"LICENCE* "$modules/$module/"LICENSE* "$modules/$module/dist/"*.LICENSE.txt; do
    if [[ -f $f ]]; then cat "$f"; echo; fi
  done
done >"$target/NOTICE.txt"
