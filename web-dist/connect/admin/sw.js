/* OYO Admin OS PWA — stale-while-revalidate shell: repeat opens are instant from cache, refreshed in background. */
const CACHE = 'oyo-admin-v2'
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
  e.respondWith((async () => {
    const cache = await caches.open(CACHE)
    const cached = await cache.match(e.request, { ignoreSearch: true })
    const network = fetch(e.request).then(r => {
      if (r.ok && SHELL.includes(url.pathname)) cache.put(e.request, r.clone()).catch(() => {})
      return r
    }).catch(() => null)
    if (cached) return cached // instant; background fetch above refreshes the cache
    const fresh = await network
    if (fresh) return fresh
    return cache.match('/admin/', { ignoreSearch: true })
  })())
})
