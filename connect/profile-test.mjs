import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// Subscriber shop profile: saved once by the owner, returned by lookup to every other subscriber.
const dir=mkdtempSync(tmpdir()+'/oyo-profile-')
const port=18789, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/profile.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(r.headers.has('set-cookie')&&op==='login'){cookie=r.headers.getSetCookie().map(v=>v.split(';')[0]).join('; ');if(v.id)uid=v.id}
    if(op==='me'&&r.ok)uid=v.id
    return v
  }
}
try{
  const shop=client(),customer=client()
  await shop('login',{phone:'+967700000101',name:'محمد عبدالله السالمي',kind:'shop'})
  const profile={activity:'مؤسسة النور للتجارة',activityType:'both',shopName:'محل النور',ownerName:'محمد عبدالله السالمي',
    shopPhone:'+967777123456',governorate:'صنعاء',district:'بني الحارث',azla:'الروضة',area:'شارع الستين',market:'سوق شملان'}
  const saved=await shop('saveProfile',{profile})
  assert.equal(saved.profile.shopName,'محل النور')
  assert.equal(saved.profile.country,'YE')
  const me=await shop('me')
  assert.equal(me.shop_name,'محل النور')
  assert.equal(me.activity_type,'both')
  assert.equal(me.governorate,'صنعاء')

  await customer('login',{phone:'+967700000102',name:'عميل تجريبي',kind:'personal'})
  const found=await customer('lookup',{phone:'+967700000101'})
  assert.equal(found.name,'محمد عبدالله السالمي')
  assert.equal(found.shop_name,'محل النور')
  assert.equal(found.activity,'مؤسسة النور للتجارة')
  assert.equal(found.shop_phone,'+967777123456')
  assert.equal(found.market,'سوق شملان')
  assert.equal(found.kind,'shop')

  // Reject incomplete or malformed profiles without touching the stored one.
  await shop('saveProfile',{profile:{...profile,shopPhone:'777'}},400)
  await shop('saveProfile',{profile:{...profile,governorate:''}},400)
  await shop('saveProfile',{profile:{...profile,activityType:'other'}},400)
  assert.equal((await shop('me')).shop_name,'محل النور')
  await customer('saveProfile',{profile},403)
  const pushKey=await customer('pushKey')
  assert.equal(typeof pushKey.key,'string'); assert.equal(pushKey.key.length,87)
  console.log('PASS subscriber shop profile save, validation and phone lookup')
} finally {
  server.close()
}
