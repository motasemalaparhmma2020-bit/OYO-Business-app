import {generateKeyPairSync,verify} from 'node:crypto'
import {createFcm} from './fcm.mjs'
import assert from 'node:assert/strict'
const {privateKey,publicKey}=generateKeyPairSync('rsa',{modulusLength:2048})
let oauth=0,sends=0
const secret=JSON.stringify({project_id:'oyo-test',client_email:'fake@example.invalid',private_key:privateKey.export({format:'pem',type:'pkcs8'})})
const push=createFcm(secret,{request:async(url,options)=>{
 if(url.includes('oauth2.googleapis.com')){
  oauth++;const jwt=options.body.get('assertion'),[h,b,s]=jwt.split('.')
  assert.ok(verify('RSA-SHA256',Buffer.from(h+'.'+b),publicKey,Buffer.from(s,'base64url')))
  assert.equal(JSON.parse(Buffer.from(b,'base64url')).scope,'https://www.googleapis.com/auth/firebase.messaging')
  return Response.json({access_token:'TEST',expires_in:3600})
 }
 sends++;assert.equal(options.headers.Authorization,'Bearer TEST')
 assert.deepEqual(JSON.parse(options.body).message.data,{type:'oyo_connect_refresh'})
 return Response.json({name:'test'})
}})
assert.equal(await push('test-token'),'sent');assert.equal(await push('test-token'),'sent');assert.equal(oauth,1);assert.equal(sends,2)
assert.equal(createFcm(''),null)
console.log('PASS FCM HTTP v1 signed JWT, cached OAuth, private generic payload (mock transport)')
