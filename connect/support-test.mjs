import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// In-app support: open ticket, send, admin list, reply, close, permissions.
process.env.OYO_ADMIN_SECRET = 'test-secret'
const dir = mkdtempSync(tmpdir() + '/oyo-sup-'), file = dir + '/sup.sqlite'
const port = 18796, origin = 'http://127.0.0.1:' + port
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
  const reg = await fetch(origin + '/connect/api', {
    method: 'POST',
    headers: {origin, 'content-type': 'application/json'},
    body: JSON.stringify({op: 'login', phone: '+967700000031', name: 'دعم', kind: 'shop'})
  })
  cookie = reg.headers.getSetCookie().map(x => x.split(';')[0]).join('; ')
  uid = (await reg.json()).id

  // client opens a ticket
  const open = await call(cookie, {op: 'supportOpen', subject: 'مشكلة ربط Google', body: 'لا أستطيع الربط'})
  assert.equal(open.status, 200)
  const ticketId = open.v.id

  // client lists tickets
  const tickets = await call(cookie, {op: 'supportTickets'})
  assert.equal(tickets.status, 200)
  assert.equal(tickets.v.length, 1)
  assert.equal(tickets.v[0].subject, 'مشكلة ربط Google')

  // client sends a follow-up
  assert.equal((await call(cookie, {op: 'supportSend', id: ticketId, body: 'هل من رد؟'})).status, 200)

  // client reads messages
  const msgs = await call(cookie, {op: 'supportMessages', id: ticketId})
  assert.equal(msgs.v.length, 2)

  // admin login
  const login = await call('', {op: 'adminLogin', secret: 'test-secret'})
  const adminToken = login.v.token

  // admin lists tickets
  const atickets = await call('', {op: 'adminTickets', adminToken})
  assert.equal(atickets.status, 200)
  assert.equal(atickets.v.length, 1)

  // admin replies
  assert.equal((await call('', {op: 'adminSupportReply', adminToken, id: ticketId, body: 'سنراجع الإعدادات'})).status, 200)

  // client sees the reply (sender admin)
  const msgs2 = await call(cookie, {op: 'supportMessages', id: ticketId})
  assert.equal(msgs2.v.length, 3)
  assert.equal(msgs2.v[2].sender, 'admin')

  // admin closes
  assert.equal((await call('', {op: 'adminSupportClose', adminToken, id: ticketId, status: 'closed'})).status, 200)

  // wrong admin token rejected
  assert.equal((await call('', {op: 'adminTickets', adminToken: 'wrong'})).status, 401)

  console.log('support-test: OK')
} finally {
  server.close()
}
