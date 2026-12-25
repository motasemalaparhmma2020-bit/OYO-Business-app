import {verifyGoogleIdentity} from './core.mjs'
import assert from 'node:assert/strict'

// OYO-ID-01: a Google outage must read as a retryable 503, never as the generic "request failed".
const b64 = o => Buffer.from(JSON.stringify(o)).toString('base64url')
const token = [b64({alg:'RS256',kid:'k1',typ:'JWT'}), b64({
  aud:'abc.apps.googleusercontent.com', iss:'https://accounts.google.com', sub:'123',
  nonce:'n1', exp: Math.floor(Date.now()/1000)+300
}), 'c2ln'].join('.')
const aud='abc.apps.googleusercontent.com'

await assert.rejects(() => verifyGoogleIdentity(token, aud, 'n1', async () => { throw new Error('network down') }),
  e => e.status === 503 && /الشبكة|Google/.test(e.message))
await assert.rejects(() => verifyGoogleIdentity(token, aud, 'n1', async () => ({ok:false, json:async()=>({})})),
  e => e.status === 503)
await assert.rejects(() => verifyGoogleIdentity(token, aud, 'n1', async () => ({ok:true, json:async()=>{ throw new SyntaxError('not json') }})),
  e => e.status === 503)
await assert.rejects(() => verifyGoogleIdentity(token, aud, 'wrong-nonce', async () => ({ok:true, json:async()=>({keys:[]})})),
  e => e.status === 401)
console.log('PASS google verify reports retryable failures with clear messages')
