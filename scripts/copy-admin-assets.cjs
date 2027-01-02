// Copy OYO Admin OS PWA files into the Workers static assets directory.
const fs = require('fs')
const path = require('path')
const root = path.resolve(__dirname, '..')
const from = path.join(root, 'connect', 'admin')
const to = path.join(root, 'webApp', 'build', 'dist', 'wasmJs', 'productionExecutable', 'connect', 'admin')
fs.mkdirSync(to, { recursive: true })
for (const file of fs.readdirSync(from)) {
  if (fs.statSync(path.join(from, file)).isFile()) fs.copyFileSync(path.join(from, file), path.join(to, file))
}
console.log('OYO Admin OS PWA copied to', to)
