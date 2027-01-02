import {service} from './server.mjs'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

process.env.OYO_ADMIN_SECRET = 'test-secret'
const dir = mkdtempSync(tmpdir() + '/oyo-crud-'), file = dir + '/c.sqlite'
const port = 18799, origin = 'http://127.0.0.1:' + port
const server = service({path: file, origin, push: () => {}}).listen(port, '127.0.0.1')

const call = async (body) => {
  const r = await fetch(origin + '/connect/api', {method:'POST', headers:{origin,'content-type':'application/json'}, body: JSON.stringify(body)})
  let v = null; try { v = await r.json() } catch {}
  return {status: r.status, v}
}

try {
  const login = await call({op:'adminLogin', secret:'test-secret'})
  const adminToken = login.v.token

  // plan upsert (create)
  const created = await call({op:'adminPlanUpsert', adminToken, code:'trial', name:'تجريبي', m3:100000, m6:180000, m12:300000, features:['ميزة 1','ميزة 2']})
  if (created.status !== 200) throw new Error('plan create failed')
  // plan upsert (edit)
  const edited = await call({op:'adminPlanUpsert', adminToken, code:'trial', name:'تجريبي محسّن', m3:120000, m6:200000, m12:320000, features:['ميزة 1']})
  if (edited.status !== 200) throw new Error('plan edit failed')
  // plan delete
  if ((await call({op:'adminPlanDelete', adminToken, code:'trial'})).status !== 200) throw new Error('plan delete failed')

  // discount create + delete
  const disc = await call({op:'adminDiscountUpsert', adminToken, kind:'percent', value:10, reason:'خصم تجريبي'})
  if (disc.status !== 200 || !disc.v.id) throw new Error('discount create failed')
  if ((await call({op:'adminDiscountDelete', adminToken, id:disc.v.id})).status !== 200) throw new Error('discount delete failed')

  // unauthorized CRUD rejected
  if ((await call({op:'adminPlanUpsert', adminToken:'bad', code:'x', name:'x', m3:1, m6:1, m12:1, features:[]})).status !== 401) throw new Error('auth not enforced')

  console.log('admin-crud-test: OK')
} finally {
  server.close()
}
