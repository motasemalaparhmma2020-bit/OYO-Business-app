// Server-only Web Push (VAPID + RFC 8291 aes128gcm) for browser subscribers.
// The VAPID key pair lives in the ledger Durable Object, never in the repository.
const enc = new TextEncoder()

export function b64u(input) {
  const u = input instanceof Uint8Array ? input : new Uint8Array(input)
  let s = ''
  for (let i = 0; i < u.length; i++) s += String.fromCharCode(u[i])
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

export function unb64u(text) {
  const pad = '='.repeat((4 - (text.length % 4)) % 4)
  const s = atob(text.replace(/-/g, '+').replace(/_/g, '/') + pad)
  const u = new Uint8Array(s.length)
  for (let i = 0; i < s.length; i++) u[i] = s.charCodeAt(i)
  return u
}

/** Loads (or creates once) the VAPID P-256 key pair from the ledger database. */
export async function getVapid(db) {
  const row = db.prepare('SELECT pub, priv FROM webpush_keys WHERE id=1').get()
  if (row && row.pub && row.priv) return {pub: row.pub, priv: JSON.parse(row.priv)}
  const pair = await crypto.subtle.generateKey({name: 'ECDSA', namedCurve: 'P-256'}, true, ['sign', 'verify'])
  const jwk = await crypto.subtle.exportKey('jwk', pair.privateKey)
  const pub = b64u(new Uint8Array(await crypto.subtle.exportKey('raw', pair.publicKey)))
  db.prepare('INSERT OR REPLACE INTO webpush_keys(id,pub,priv) VALUES(1,?,?)').run(pub, JSON.stringify(jwk))
  return {pub, priv: jwk}
}

/** Registration strings are "w:" + base64url(JSON {e:endpoint, k:{p256dh, auth}}). */
export function parseWebRegistration(registration) {
  if (typeof registration !== 'string' || !registration.startsWith('w:')) return null
  try {
    const o = JSON.parse(new TextDecoder().decode(unb64u(registration.slice(2))))
    if (!o || typeof o.e !== 'string' || !o.e.startsWith('https://') || !o.k) return null
    if (typeof o.k.p256dh !== 'string' || typeof o.k.auth !== 'string') return null
    return {endpoint: o.e, p256dh: o.k.p256dh, auth: o.k.auth}
  } catch {
    return null
  }
}

async function hkdf(salt, info, ikm, length) {
  const key = await crypto.subtle.importKey('raw', ikm, 'HKDF', false, ['deriveBits'])
  return new Uint8Array(await crypto.subtle.deriveBits({name: 'HKDF', hash: 'SHA-256', salt, info}, key, length * 8))
}

/** RFC 8291 aes128gcm encryption of one push payload for a subscription. */
export async function encryptPushPayload(subscription, plaintext) {
  const uaPublic = unb64u(subscription.p256dh)
  const authSecret = unb64u(subscription.auth)
  const uaKey = await crypto.subtle.importKey('raw', uaPublic, {name: 'ECDH', namedCurve: 'P-256'}, false, [])
  const server = await crypto.subtle.generateKey({name: 'ECDH', namedCurve: 'P-256'}, true, ['deriveBits'])
  const asPublic = new Uint8Array(await crypto.subtle.exportKey('raw', server.publicKey))
  const shared = new Uint8Array(await crypto.subtle.deriveBits({name: 'ECDH', public: uaKey}, server.privateKey, 256))
  const keyInfo = new Uint8Array([...enc.encode('WebPush: info\0'), ...uaPublic, ...asPublic])
  const ikm = await hkdf(authSecret, keyInfo, shared, 32)
  const salt = crypto.getRandomValues(new Uint8Array(16))
  const cek = await hkdf(salt, enc.encode('Content-Encoding: aes128gcm\0'), ikm, 16)
  const nonce = await hkdf(salt, enc.encode('Content-Encoding: nonce\0'), ikm, 12)
  const key = await crypto.subtle.importKey('raw', cek, 'AES-GCM', false, ['encrypt'])
  const padded = new Uint8Array(plaintext.length + 1)
  padded.set(plaintext)
  padded[plaintext.length] = 2
  const cipher = new Uint8Array(await crypto.subtle.encrypt({name: 'AES-GCM', iv: nonce, tagLength: 128}, key, padded))
  const out = new Uint8Array(16 + 4 + 1 + 65 + cipher.length)
  out.set(salt, 0)
  new DataView(out.buffer).setUint32(16, 4096)
  out[20] = 65
  out.set(asPublic, 21)
  out.set(cipher, 86)
  return out
}

export async function vapidHeaders(db, endpoint, now = Date.now()) {
  const vapid = await getVapid(db)
  const aud = new URL(endpoint).origin
  const header = b64u(enc.encode(JSON.stringify({typ: 'JWT', alg: 'ES256'})))
  const claims = b64u(enc.encode(JSON.stringify({aud, exp: Math.floor(now / 1000) + 12 * 3600, sub: 'https://oyo-business-app.yemenpack.com'})))
  const key = await crypto.subtle.importKey('jwk', vapid.priv, {name: 'ECDSA', namedCurve: 'P-256'}, false, ['sign'])
  const sig = await crypto.subtle.sign({name: 'ECDSA', hash: 'SHA-256'}, key, enc.encode(header + '.' + claims))
  return {authorization: `vapid t=${header}.${claims}.${b64u(new Uint8Array(sig))}, k=${vapid.pub}`}
}

/**
 * Sends one event to a browser subscriber.
 * Returns 'sent' when accepted, 'expired' when the subscription is gone.
 */
export async function sendWebPush(db, registration, event, {request = fetch, now = Date.now()} = {}) {
  const sub = parseWebRegistration(registration)
  if (!sub) return 'expired'
  const headers = await vapidHeaders(db, sub.endpoint, now)
  const body = await encryptPushPayload(sub, enc.encode(JSON.stringify({type: event || 'oyo_connect_refresh'})))
  const response = await request(sub.endpoint, {
    method: 'POST',
    headers: {
      TTL: '86400',
      Urgency: 'normal',
      'Content-Encoding': 'aes128gcm',
      'Content-Type': 'application/octet-stream',
      Authorization: headers.authorization,
    },
    body,
    signal: AbortSignal.timeout(10000),
  })
  if (response.ok) return 'sent'
  if (response.status === 404 || response.status === 410) return 'expired'
  throw Error('Web push delivery failed: ' + response.status)
}
