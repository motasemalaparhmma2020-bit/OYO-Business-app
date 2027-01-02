import {service} from './server.mjs'
import {verifyFirebaseIdToken} from './firebase-auth.mjs'
import {generateKeyPairSync, createSign} from 'node:crypto'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-AUTH-01: Firebase Phone Auth ID tokens are verified server-side; the same phone opens a
// brand-new device and restores the account.
const PROJECT='oyo-business-os'
const {publicKey,privateKey}=generateKeyPairSync('rsa',{modulusLength:2048})
const certs={test:publicKey.export({type:'spki',format:'pem'})}
const b64u=o=>Buffer.from(typeof o==='string'?o:JSON.stringify(o)).toString('base64url')
function token(claims,{kid='test',key=privateKey,header}={}){
  const head=b64u(header||{alg:'RS256',typ:'JWT',kid})
  const body=b64u(claims)
  const sign=createSign('RSA-SHA256');sign.update(head+'.'+body)
  return head+'.'+body+'.'+sign.sign(key).toString('base64url')
}
const now=()=>Math.floor(Date.now()/1000)
const claims=(phone,over={})=>({aud:PROJECT,iss:`https://securetoken.google.com/${PROJECT}`,sub:'firebase-uid-1',iat:now(),exp:now()+3600,phone_number:phone,...over})

// Unit: valid token accepted, forged / wrong audience / expired rejected.
assert.equal(verifyFirebaseIdToken(token(claims('+967772577812')),{projectId:PROJECT,certs}).phone,'+967772577812')
assert.throws(()=>verifyFirebaseIdToken(token(claims('+967772577812',{aud:'other'})),{projectId:PROJECT,certs}),/حساب آخر/)
assert.throws(()=>verifyFirebaseIdToken(token(claims('+967772577812',{exp:now()-10})),{projectId:PROJECT,certs}),/انتهت/)
const forged=token(claims('+967772577812'),{key:generateKeyPairSync('rsa',{modulusLength:2048}).privateKey})
assert.throws(()=>verifyFirebaseIdToken(forged,{projectId:PROJECT,certs}),/توقيع/)
assert.throws(()=>verifyFirebaseIdToken(token({...claims('+967772577812'),phone_number:undefined}),{projectId:PROJECT,certs}),/رقم هاتف/)

// Integration: register on device A, then open the same number from device B (fresh cookie jar).
const dir=mkdtempSync(tmpdir()+'/oyo-fb-')
const port=18801, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/fb.sqlite',origin,push:()=>{},firebaseProject:PROJECT,firebaseCertsMap:certs}).listen(port,'127.0.0.1')
async function verify(body,cookie=''){
  const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({op:'phoneVerify',...body})})
  return {status:r.status,body:await r.json(),cookie:r.headers.getSetCookie().map(x=>x.split(';')[0]).join('; ')}
}
try{
  const phone='+967772577812'
  const first=await verify({firebaseToken:token(claims(phone)),name:'تاجر أ',kind:'shop'})
  assert.equal(first.status,200,JSON.stringify(first.body)); assert.equal(first.body.created,true)
  assert.ok(first.cookie.includes('oyo='),'session cookie set')

  const second=await verify({firebaseToken:token(claims(phone))})   // new device: empty cookie jar
  assert.equal(second.status,200,JSON.stringify(second.body)); assert.equal(second.body.created,false)
  assert.equal(second.body.id,first.body.id,'same account restored on a new device')
  assert.notEqual(second.cookie,first.cookie)

  assert.equal((await verify({firebaseToken:'not-a-token'})).status,401)
  assert.equal((await verify({firebaseToken:token(claims(phone,{aud:'other'}))})).status,401)
  const foreign=await verify({firebaseToken:token(claims('+966501234567'))})
  assert.equal(foreign.status,400,'non-Yemeni numbers rejected')

  // Old cookie-only login still refuses a second device; phoneVerify is the sanctioned path.
  const legacy=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',origin,'content-type':'application/json'},body:JSON.stringify({op:'login',phone:'+967772577812',name:'x',kind:'shop'})})
  assert.equal(legacy.status,403)
  console.log('PASS Firebase phone verification: signature/aud/exp checks, new device + recovery opened, cookie-only login still guarded')
} finally { server.close() }
