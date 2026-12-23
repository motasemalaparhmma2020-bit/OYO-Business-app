// OYO service worker: shows system notifications for web push events.
self.addEventListener('install', () => self.skipWaiting())
self.addEventListener('activate', event => event.waitUntil(self.clients.claim()))

self.addEventListener('push', event => {
  let data = {}
  try { data = event.data ? event.data.json() : {} } catch { data = {} }
  const body = (data && typeof data.body === 'string' && data.body) ||
    'لديك تحديث جديد في المعاملات. افتح تطبيق أويو للمراجعة.'
  event.waitUntil(self.registration.showNotification('أويو', {
    body, dir: 'rtl', lang: 'ar', icon: '/icon-192.png', badge: '/icon-192.png',
    tag: 'oyo-push', renotify: true, data: { url: '/' },
  }))
})

self.addEventListener('notificationclick', event => {
  event.notification.close()
  event.waitUntil((async () => {
    const list = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
    for (const client of list) { if ('focus' in client) return client.focus() }
    if (self.clients.openWindow) return self.clients.openWindow('/')
  })())
})
