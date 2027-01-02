/* OYO Admin OS PWA — network-first for API/pages, cache for static shell only. */
const CACHE = 'oyo-admin-v1'
const SHELL = ['/admin/', '/admin/index.html', '/admin/styles.css', '/admin/app.js', '/admin/manifest.webmanifest', '/admin/icon-192.png', '/admin/icon-512.png']
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()))
})
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()))
})
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url)
  if (e.request.method !== 'GET' || url.origin !== self.location.origin || !url.pathname.startsWith('/admin/')) return
  e.respondWith(fetch(e.request).then(r => {
    if (r.ok && SHELL.includes(url.pathname)) {
      const copy = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copy))
    }
    return r
  }).catch(() => caches.match(e.request).then(r => r || caches.match('/admin/'))))
})
