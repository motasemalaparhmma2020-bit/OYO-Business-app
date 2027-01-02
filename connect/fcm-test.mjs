import {generateKeyPairSync,verify} from 'node:crypto'
import {createFcm} from './fcm.mjs'
import assert from 'node:assert/strict'
const {privateKey,publicKey}=generateKeyPairSync('rsa',{modulusLength:2048})
let oauth=0
const messages=[]
const secret=JSON.stringify({project_id:'oyo-test',client_email:'fake@example.invalid',private_key:privateKey.export({format:'pem',type:'pkcs8'})})
const push=createFcm(secret,{request:async(url,options)=>{
 if(url.includes('oauth2.googleapis.com')){
  oauth++;const jwt=options.body.get('assertion'),[h,b,s]=jwt.split('.')
  assert.ok(verify('RSA-SHA256',Buffer.from(h+'.'+b),publicKey,Buffer.from(s,'base64url')))
  assert.equal(JSON.parse(Buffer.from(b,'base64url')).scope,'https://www.googleapis.com/auth/firebase.messaging')
  return Response.json({access_token:'TEST',expires_in:3600})
 }
 assert.equal(options.headers.Authorization,'Bearer TEST')
 messages.push(JSON.parse(options.body).message)
 return Response.json({name:'test'})
}})
// OYO-SYNC-04: the payload carries the event kind only — never an amount, a phone or a document id.
const doc='11111111-1111-4111-8111-111111111111',decision='22222222-2222-4222-8222-222222222222',test='33333333-3333-4333-8333-333333333333'
assert.equal(await push('test-token'),'sent')
assert.equal(await push('test-token'),'sent')
assert.equal(await push('test-token','sent:'+doc),'sent')
assert.equal(await push('test-token','decision:'+decision),'sent')
assert.equal(await push('test-token','staffsale:u-1:1700000000000'),'sent')
assert.equal(await push('test-token','test:'+test),'sent')
assert.equal(oauth,1);assert.equal(messages.length,6)
assert.deepEqual(messages.map(m=>m.data),[
 {type:'oyo_connect_refresh',kind:'other'},
 {type:'oyo_connect_refresh',kind:'other'},
 {type:'oyo_connect_refresh',kind:'doc'},
 {type:'oyo_connect_refresh',kind:'doc'},
 {type:'oyo_connect_refresh',kind:'staff'},
 {type:'oyo_connect_refresh',kind:'test',testId:test}
])
for(const m of messages)assert.equal(m.android.priority,'HIGH')
const wire=JSON.stringify(messages.map(m=>m.data))
assert.ok(!wire.includes(doc)&&!wire.includes(decision)&&!wire.includes('staffsale')&&!wire.includes('+967'))
assert.ok(wire.includes('"doc"'))
assert.equal(createFcm(''),null)
console.log('PASS FCM HTTP v1 signed JWT, cached OAuth, private generic payload with event kind only (mock transport)')
