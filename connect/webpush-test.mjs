import {getVapid, sendWebPush, encryptPushPayload, parseWebRegistration, b64u} from './webpush.mjs'
import assert from 'node:assert/strict'

// In-memory stand-in for the ledger database (only the webpush_keys table is touched).
const rows = new Map()
const db = {prepare: sql => ({
  get: () => rows.get('k'),
  run: (pub, priv) => { rows.set('k', {pub, priv}) },
})}

function clientKeys() {
  return crypto.subtle.generateKey({name: 'ECDH', namedCurve: 'P-256'}, true, ['deriveBits'])
}
async function decrypt(sub, clientPrivate, body, authSecret) {
  const salt = body.slice(0, 16)
  const idlen = body[20]
  const serverPublic = body.slice(21, 21 + idlen)
  const cipher = body.slice(21 + idlen)
  const uaPublic = Uint8Array.from(atob(sub.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - sub.length % 4) % 4)), c => c.charCodeAt(0))
  const serverKey = await crypto.subtle.importKey('raw', serverPublic, {name: 'ECDH', namedCurve: 'P-256'}, false, [])
  const shared = new Uint8Array(await crypto.subtle.deriveBits({name: 'ECDH', public: serverKey}, clientPrivate, 256))
  const enc = new TextEncoder()
  const hkdf = async (saltBytes, info, ikm, len) => {
    const key = await crypto.subtle.importKey('raw', ikm, 'HKDF', false, ['deriveBits'])
    return new Uint8Array(await crypto.subtle.deriveBits({name: 'HKDF', hash: 'SHA-256', salt: saltBytes, info}, key, len * 8))
  }
  const info = new Uint8Array([...enc.encode('WebPush: info\0'), ...uaPublic, ...serverPublic])
  const ikm = await hkdf(authSecret, info, shared, 32)
  const cek = await hkdf(salt, enc.encode('Content-Encoding: aes128gcm\0'), ikm, 16)
  const nonce = await hkdf(salt, enc.encode('Content-Encoding: nonce\0'), ikm, 12)
  const key = await crypto.subtle.importKey('raw', cek, 'AES-GCM', false, ['decrypt'])
  const plain = new Uint8Array(await crypto.subtle.decrypt({name: 'AES-GCM', iv: nonce, tagLength: 128}, key, cipher))
  return new TextDecoder().decode(plain.slice(0, plain.length - 1))
}

const vapid = await getVapid(db)
const again = await getVapid(db)
assert.equal(vapid.pub, again.pub)
assert.equal(vapid.pub.length, 87) // 65 bytes base64url

const pair = await clientKeys()
const clientPublic = new Uint8Array(await crypto.subtle.exportKey('raw', pair.publicKey))
const authSecret = crypto.getRandomValues(new Uint8Array(16))
const subscription = {
  endpoint: 'https://fcm.googleapis.com/fcm/send/abc123',
  keys: {p256dh: b64u(clientPublic), auth: b64u(authSecret)},
}
const registration = 'w:' + b64u(new TextEncoder().encode(JSON.stringify({e: subscription.endpoint, k: subscription.keys})))
assert.ok(parseWebRegistration(registration))
assert.equal(parseWebRegistration('bad-registration'), null)

let sent = null
const result = await sendWebPush(db, registration, 'oyo_connect_refresh', {
  request: async (url, init) => {
    sent = {url, init}
    return {ok: true, status: 201}
  },
})
assert.equal(result, 'sent')
assert.equal(sent.url, subscription.endpoint)
assert.equal(sent.init.headers['Content-Encoding'], 'aes128gcm')
assert.match(sent.init.headers.Authorization, /^vapid t=[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+, k=[A-Za-z0-9_-]{87}$/)
const payload = JSON.parse(await decrypt(subscription.keys.p256dh, pair.privateKey, sent.init.body, authSecret))
assert.equal(payload.type, 'oyo_connect_refresh')

const gone = await sendWebPush(db, registration, 'x', {request: async () => ({ok: false, status: 410})})
assert.equal(gone, 'expired')
await assert.rejects(sendWebPush(db, registration, 'x', {request: async () => ({ok: false, status: 500})}))
console.log('PASS web push VAPID + aes128gcm encryption and delivery statuses')
