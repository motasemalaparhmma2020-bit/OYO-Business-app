// Copy OYO Admin OS PWA files into every directory the Worker serves assets from.
const fs = require('fs')
const path = require('path')
const root = path.resolve(__dirname, '..')
const from = path.join(root, 'connect', 'admin')
const targets = [
  // wrangler.jsonc (current): assets.directory = ./web-dist
  path.join(root, 'web-dist', 'connect', 'admin'),
  // legacy directory used by scripts/cloudflare-build.sh
  path.join(root, 'webApp', 'build', 'dist', 'wasmJs', 'productionExecutable', 'connect', 'admin'),
]
for (const to of targets) {
  fs.mkdirSync(to, { recursive: true })
  for (const file of fs.readdirSync(from)) {
    if (fs.statSync(path.join(from, file)).isFile()) fs.copyFileSync(path.join(from, file), path.join(to, file))
  }
  console.log('OYO Admin OS PWA copied to', to)
}
