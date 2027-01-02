import {service} from './server.mjs'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

const dir = mkdtempSync(tmpdir() + '/oyo-acct-'), file = dir + '/a.sqlite'
const port = 18800, origin = 'http://127.0.0.1:' + port
const server = service({path: file, origin, push: () => {}}).listen(port, '127.0.0.1')

const call = async (ck, body) => {
  const r = await fetch(origin + '/connect/api', {method:'POST', headers:{origin,'content-type':'application/json', cookie: ck||''}, body: JSON.stringify(body)})
  let v = null; try { v = await r.json() } catch {}
  return {status: r.status, v}
}

try {
  const reg = await fetch(origin + '/connect/api', {method:'POST', headers:{origin,'content-type':'application/json'}, body: JSON.stringify({op:'login', phone:'+967700000051', name:'أحمد', kind:'shop'})})
  const cookie = reg.headers.getSetCookie().map(x => x.split(';')[0]).join('; ')

  // profileGet returns defaults
  const p = await call(cookie, {op:'profileGet'})
  if (p.status !== 200 || p.v.name !== 'أحمد') throw new Error('profileGet failed: ' + JSON.stringify(p.v))

  // profileUpdate
  const up = await call(cookie, {op:'profileUpdate', name:'أحمد محمّد', ownerName:'أحمد', shopName:'بقالة التجربة', shopPhone:'771234567'})
  if (up.status !== 200) throw new Error('profileUpdate failed')

  const p2 = await call(cookie, {op:'profileGet'})
  if (p2.v.name !== 'أحمد محمّد' || p2.v.shopName !== 'بقالة التجربة') throw new Error('profileUpdate not persisted: ' + JSON.stringify(p2.v))

  // OTP request returns a dev code
  const req = await call(cookie, {op:'otpRequest'})
  if (req.status !== 200 || !/^\d{6}$/.test(req.v.devCode)) throw new Error('otpRequest failed: ' + JSON.stringify(req.v))

  // wrong code rejected
  const bad = await call(cookie, {op:'otpVerify', code:'000000'})
  if (bad.status !== 400) throw new Error('wrong otp accepted')

  // correct code verifies
  const okv = await call(cookie, {op:'otpVerify', code:req.v.devCode})
  if (okv.status !== 200 || okv.v.verified !== true) throw new Error('otpVerify failed')

  const p3 = await call(cookie, {op:'profileGet'})
  if (p3.v.phoneVerified !== true) throw new Error('phoneVerified not set')

  console.log('account-profile-test: OK')
} finally {
  server.close()
}
