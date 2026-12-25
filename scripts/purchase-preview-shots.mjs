// OYO-PREVIEW-01: serve web-dist and take 360dp / 411dp screenshots of the purchase screen preview.
import http from 'node:http'
import {readFile, mkdir} from 'node:fs/promises'
import {join, extname} from 'node:path'
import {chromium} from 'playwright'

const root = 'web-dist'
const types = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css',
  '.wasm': 'application/wasm', '.ttf': 'font/ttf', '.json': 'application/json',
  '.png': 'image/png', '.ico': 'image/x-icon', '.webmanifest': 'application/manifest+json',
  '.woff2': 'font/woff2', '.svg': 'image/svg+xml'
}
const server = http.createServer(async (req, res) => {
  const path = decodeURIComponent((req.url || '/').split('?')[0])
  const file = join(root, path === '/' ? 'index.html' : path)
  try {
    const body = await readFile(file)
    res.writeHead(200, {'content-type': types[extname(file)] || 'application/octet-stream'})
    res.end(body)
  } catch {
    res.writeHead(404); res.end('not found')
  }
})
await new Promise(resolve => server.listen(8099, '127.0.0.1', resolve))
await mkdir('shots', {recursive: true})
const browser = await chromium.launch()
// 360x420 simulates the software keyboard covering the lower part of a 360x800 screen
// (headless Chromium has no soft keyboard); see the report for what is only simulated.
for (const [width, height, name] of [[360, 800, '360'], [411, 891, '411'], [360, 420, '360-keyboard']]) {
  const context = await browser.newContext({viewport: {width, height}, deviceScaleFactor: 3, isMobile: true, hasTouch: true})
  const page = await context.newPage()
  page.on('pageerror', error => console.log('pageerror:', error.message))
  await page.goto('http://127.0.0.1:8099/?preview=purchase', {waitUntil: 'load'})
  await page.waitForTimeout(7000)
  await page.screenshot({path: `shots/purchase-${name}.png`})
  console.log('shot', width, height)
  await context.close()
}
await browser.close()
server.close()
