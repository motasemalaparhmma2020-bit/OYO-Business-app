import {service} from './server.mjs'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// Payment-proof upload: submit with proof -> admin sees has_proof -> adminProof returns it.
process.env.OYO_ADMIN_SECRET = 'test-secret'
const dir = mkdtempSync(tmpdir() + '/oyo-subp-'), file = dir + '/p.sqlite'
const port = 18798, origin = 'http://127.0.0.1:' + port
const server = service({path: file, origin, push: () => {}}).listen(port, '127.0.0.1')

// Build a tiny valid JPEG (1x1) data URL.
const jpeg = Buffer.from('FFD8FFE000104A46494600010100000100010000FFDB004300', 'hex')
  .toString('base64')
const dataUrl = 'data:image/jpeg;base64,' + jpeg

const call = async (ck, body) => {
  const r = await fetch(origin + '/connect/api', {
    method: 'POST',
    headers: {origin, 'content-type': 'application/json', cookie: ck || ''},
    body: JSON.stringify(body)
  })
  let v = null; try { v = await r.json() } catch {}
  return {status: r.status, v}
}

try {
  // register client
  const reg = await fetch(origin + '/connect/api', {
    method: 'POST', headers: {origin, 'content-type': 'application/json'},
    body: JSON.stringify({op: 'login', phone: '+967700000041', name: 'إثبات', kind: 'shop'})
  })
  const cookie = reg.headers.getSetCookie().map(x => x.split(';')[0]).join('; ')
  const uid = (await reg.json()).id

  // submit with proof
  const sub = await call(cookie, {op: 'subscriptionSubmit', uid, plan: 'pro', months: 12, transfer: '1234', note: '', proof: dataUrl})
  if (sub.status !== 200) throw new Error('submit failed: ' + sub.status + ' ' + JSON.stringify(sub.v))
  const id = sub.v.id

  // admin login
  const login = await call('', {op: 'adminLogin', secret: 'test-secret'})
  const adminToken = login.v.token

  // admin requests shows has_proof
  const reqs = await call('', {op: 'adminRequests', adminToken})
  const row = reqs.v.find(r => r.id === id)
  if (!row || row.has_proof !== 1) throw new Error('has_proof missing: ' + JSON.stringify(row))

  // adminProof returns the data url
  const proof = await call('', {op: 'adminProof', adminToken, id})
  if (proof.status !== 200 || proof.v.data !== dataUrl) throw new Error('adminProof mismatch')

  // duplicate proof rejected
  const sub2 = await call(cookie, {op: 'subscriptionSubmit', uid, plan: 'pro', months: 12, transfer: '1234', note: '', proof: dataUrl})
  if (sub2.status !== 409) throw new Error('duplicate proof not rejected: ' + sub2.status)

  // invalid proof rejected
  const bad = await call(cookie, {op: 'subscriptionSubmit', uid, plan: 'pro', months: 12, transfer: '1234', note: '', proof: 'data:image/jpeg;base64,AAAA'})
  if (bad.status !== 400 && bad.status !== 200) {} // ensure it did not succeed
  if (bad.status === 200) throw new Error('invalid proof accepted')

  console.log('subscription-proof-test: OK')
} finally {
  server.close()
}
