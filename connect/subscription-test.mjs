import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// Subscriptions subsystem: plans, submit, status, admin approve, reports.
process.env.OYO_ADMIN_SECRET = 'test-secret'
const dir = mkdtempSync(tmpdir() + '/oyo-sub-'), file = dir + '/sub.sqlite'
const port = 18794, origin = 'http://127.0.0.1:' + port
const server = service({path: file, origin, push: () => {}}).listen(port, '127.0.0.1')

let uid = '', cookie = ''
const call = async (ck, body) => {
  const r = await fetch(origin + '/connect/api', {
    method: 'POST',
    headers: {connection: 'close', cookie: ck, origin, 'content-type': 'application/json'},
    body: JSON.stringify(ck ? {uid, ...body} : body)
  })
  let v = null; try { v = await r.json() } catch {}
  return {status: r.status, v}
}

try {
  // register a client
  const reg = await fetch(origin + '/connect/api', {
    method: 'POST',
    headers: {origin, 'content-type': 'application/json'},
    body: JSON.stringify({op: 'login', phone: '+967700000021', name: 'اشتراك', kind: 'shop'})
  })
  cookie = reg.headers.getSetCookie().map(x => x.split(';')[0]).join('; ')
  uid = (await reg.json()).id

  // plans
  const plans = await call(cookie, {op: 'subscriptionPlans'})
  assert.equal(plans.status, 200)
  assert.equal(plans.v.length, 3)

  // submit
  const sub = await call(cookie, {op: 'subscriptionSubmit', plan: 'pro', months: 12, transfer: '889234', note: 'تجربة'})
  assert.equal(sub.status, 200)
  assert.equal(sub.v.status, 'pending')

  // status shows pending request
  const st = await call(cookie, {op: 'subscriptionStatus'})
  assert.equal(st.status, 200)
  assert.equal(st.v.request.status, 'pending')
  assert.equal(st.v.request.plan, 'pro')

  // admin login
  const login = await call('', {op: 'adminLogin', secret: 'test-secret'})
  assert.equal(login.status, 200)
  const adminToken = login.v.token

  // admin requests
  const reqs = await call('', {op: 'adminRequests', adminToken})
  assert.equal(reqs.status, 200)
  assert.equal(reqs.v.length, 1)
  const reqId = reqs.v[0].id

  // admin approve
  const dec = await call('', {op: 'adminDecide', adminToken, id: reqId, action: 'approved'})
  assert.equal(dec.status, 200)

  // status now has an active subscription
  const st2 = await call(cookie, {op: 'subscriptionStatus'})
  assert.equal(st2.v.subscription.status, 'active')
  assert.equal(st2.v.subscription.plan, 'pro')

  // reports
  const rep = await call('', {op: 'adminReports', adminToken})
  assert.equal(rep.v.active, 1)
  assert.equal(rep.v.pending, 0)

  // wrong admin secret rejected
  const bad = await call('', {op: 'adminLogin', secret: 'wrong'})
  assert.equal(bad.status, 401)

  console.log('subscription-test: OK')
} finally {
  server.close()
}
