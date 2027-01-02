// OYO Admin OS V1.0 — security and functional tests on an isolated in-memory DB.
// Never touches production Durable Object state.
import {DatabaseSync} from 'node:sqlite'
import {createServer} from 'node:http'
import assert from 'node:assert/strict'
import {handler} from './core.mjs'

const db = new DatabaseSync(':memory:')
db.exec('PRAGMA foreign_keys=ON;')
db.atomic = fn => { db.exec('BEGIN IMMEDIATE'); try { const a = fn(); db.exec('COMMIT'); return a } catch (e) { db.exec('ROLLBACK'); throw e } }
const origin = 'http://127.0.0.1:18799'
const server = createServer(handler({ db, origin, scan: async () => { throw Error('OCR disabled') }, asset: () => '<html></html>' }))
await new Promise(r => server.listen(18799, '127.0.0.1', r))

async function call(op, fields = {}, token = '') {
  const r = await fetch(origin + '/connect/api', {
    method: 'POST', headers: { 'content-type': 'application/json', origin },
    body: JSON.stringify({ op, adminToken: token, ...fields })
  })
  return { status: r.status, body: await r.json().catch(() => ({})) }
}
const ok = (r, msg) => assert.equal(r.status, 200, `${msg}: ${JSON.stringify(r.body)}`)

try {
  // ADM-00: default shared secret must be rejected when no secret is configured.
  process.env.OYO_ADMIN_SECRET = ''
  let r = await call('adm.login', { secret: '123456' })
  assert.equal(r.status, 503, 'unconfigured admin secret must refuse login')

  process.env.OYO_ADMIN_SECRET = 'test-owner-secret-not-produced'
  r = await call('adm.login', { secret: '123456' })
  assert.equal(r.status, 401, 'default password must never work')
  r = await call('adm.login', { secret: process.env.OYO_ADMIN_SECRET })
  ok(r, 'owner login'); const owner = r.body.token
  r = await call('adm.login', { username: 'MOTASEM', password: process.env.OYO_ADMIN_SECRET })
  ok(r, 'owner alias login'); assert.equal(r.body.role, 'owner')
  assert.equal((await call('adm.me', {}, owner)).body.role, 'owner')

  const dash = await call('adm.dashboard', {}, owner)
  ok(dash, 'dashboard'); assert.equal(dash.body.active, 0)

  // Employee with restricted role
  r = await call('adm.employeeUpsert', { username: 'collector1', name: 'موظف التحصيل', role: 'collector', password: 'strongpass123' }, owner)
  ok(r, 'create employee')
  r = await call('adm.login', { username: 'collector1', password: 'wrong' })
  assert.equal(r.status, 401, 'wrong employee password rejected')
  r = await call('adm.login', { username: 'collector1', password: 'strongpass123' })
  ok(r, 'employee login'); const emp = r.body.token

  // Subscriber CRM
  r = await call('adm.subscriberSave', { name: 'متجر الاختبار', phone: '+967771234567', shopName: 'متجر اختبار' }, owner)
  ok(r, 'create subscriber')
  const subs = await call('adm.subscribers', { q: '777' }, owner)
  ok(subs, 'search subscribers'); assert.equal(subs.body.length, 1)
  const uid = subs.body[0].id

  // Collection cycle: employee records & matches, owner approves (separation of duties)
  r = await call('adm.collectionRecord', { uid, amount: 1200000, reference: 'REF-TEST-9001', method: 'bank' }, emp)
  ok(r, 'employee records collection'); const col = r.body.id
  r = await call('adm.collectionMatch', { id: col }, emp)
  ok(r, 'employee matches collection')
  r = await call('adm.collectionApprove', { id: col }, emp)
  assert.equal(r.status, 403, 'collector cannot give final approval')
  r = await call('adm.collectionApprove', { id: col }, owner)
  ok(r, 'owner approves collection')
  const funds = await call('adm.funds', {}, owner)
  assert.equal(funds.body.find(f => f.name === 'الصندوق الرئيسي').balance, 1200000)

  // Expense updates fund
  r = await call('adm.expenseAdd', { kind: 'خوادم', amount: 250000, fund: 'الصندوق الرئيسي', note: 'استضافة' }, owner)
  ok(r, 'record expense')
  const reports = await call('adm.reports', {}, owner)
  assert.equal(reports.body.collectedCash, 1200000)
  assert.equal(reports.body.expenses, 250000)

  // Read-only audit log
  const audit = await call('adm.audit', {}, owner)
  ok(audit, 'audit log')
  assert(audit.body.some(a => a.action === 'collection.approve'), 'approval audited')
  assert(audit.body.some(a => a.action === 'expense.record'), 'expense audited')

  // Legacy admin ops now honor server-side RBAC
  assert.equal((await call('adminPlanUpsert', { code: 'starter', name: 'مبتدئ', m3: 100000, m6: 180000, m12: 300000 }, emp)).status, 403)
  ok(await call('adminPlanUpsert', { code: 'starter', name: 'مبتدئ', m3: 100000, m6: 180000, m12: 300000 }, owner), 'owner creates plan')

  // Logout invalidates session on server
  ok(await call('adm.logout', {}, emp), 'employee logout')
  assert.equal((await call('adm.me', {}, emp)).status, 401, 'logged out session rejected')

  // Subscriber flow: discount applied at submission, proof never deleted, renewal keeps remaining time
  const loginRes = await fetch(origin + '/connect/api', {
    method: 'POST', headers: { 'content-type': 'application/json', origin },
    body: JSON.stringify({ op: 'login', phone: '+967771234599', name: 'مشترك التجديد', kind: 'shop' })
  })
  const subLogin = await loginRes.json()
  assert.equal(loginRes.status, 200, 'subscriber login ' + JSON.stringify(subLogin))
  const cookie = loginRes.headers.get('set-cookie').split(';')[0]
  const subCall = async (op, fields = {}, expected = 200) => {
    const res = await fetch(origin + '/connect/api', {
      method: 'POST', headers: { 'content-type': 'application/json', origin, cookie },
      body: JSON.stringify({ uid: subLogin.id, op, ...fields })
    })
    const body = await res.json().catch(() => ({}))
    assert.equal(res.status, expected, `${op} ${JSON.stringify(body)}`)
    return body
  }
  ok(await call('adminDiscountUpsert', { kind: 'percent', value: 10, reason: 'اختبار' }, owner), 'create discount')
  const proof = 'data:image/jpeg;base64,' + Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0, 16, ...Array(20).fill(1)]).toString('base64')
  const req = await subCall('subscriptionSubmit', { plan: 'starter', months: 3, transfer: 'REF-SUB-9001', proof })
  assert.equal(req.status, 'pending', 'subscription request created')
  const row = db.prepare("SELECT price,transfer FROM sub_requests WHERE id=?").get(req.id)
  assert.equal(row.price, 90000, '10% discount applied to 100000 price')
  ok(await call('adminRequestDelete', { id: req.id }, owner), 'pending request soft-cancelled instead of deleted')
  assert.equal(db.prepare('SELECT status FROM sub_requests WHERE id=?').get(req.id).status, 'cancelled', 'request record preserved')
  assert.equal(db.prepare('SELECT COUNT(*) c FROM sub_proofs WHERE request_id=?').get(req.id).c, 1, 'payment proof preserved')
  const proof2 = 'data:image/jpeg;base64,' + Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0, 16, ...Array(20).fill(2)]).toString('base64')
  const req1 = await subCall('subscriptionSubmit', { plan: 'starter', months: 3, transfer: 'REF-SUB-9003', proof: proof2 })
  ok(await call('adminDecide', { id: req1.id, action: 'approved' }, owner), 'approve subscription')
  assert.equal((await call('adminRequestDelete', { id: req1.id }, owner)).status, 409, 'approved financial record cannot be deleted')
  const first = db.prepare("SELECT end FROM subscriptions WHERE uid=? AND status='active'").get(subLogin.id)
  const req2 = await subCall('subscriptionSubmit', { plan: 'starter', months: 3, transfer: 'REF-SUB-9002' })
  ok(await call('adminDecide', { id: req2.id, action: 'approved' }, owner), 'approve renewal')
  const second = db.prepare("SELECT start,end FROM subscriptions WHERE uid=? AND status='active'").get(subLogin.id)
  assert(second.end > first.end + 80 * 86400000, 'renewal preserves remaining term and adds 3 months')

  console.log('PASS: OYO Admin OS ADM-00/ADM-01/ADM-03/ADM-04/ADM-06/ADM-07 security & workflow tests (24 assertions)')
} finally {
  await new Promise(r => server.close(r))
  db.close()
}
