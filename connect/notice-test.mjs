import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-NOTICE-01: an in-app voucher notice travels between two devices by phone number only.
const dir=mkdtempSync(tmpdir()+'/oyo-notice-')
const port=18793, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/notice.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(op==='login'){cookie=r.headers.getSetCookie().map(x=>x.split(';')[0]).join('; ');if(v.id)uid=v.id}
    return v
  }
}
try{
  const sender=client(), receiver=client(), stranger=client()
  await sender('login',{phone:'+967700000501',name:'محمد الأهدل',kind:'shop'})
  await receiver('login',{phone:'+967700000502',name:'عبدالله قايد',kind:'shop'})
  await stranger('login',{phone:'+967700000503',name:'غريب',kind:'personal'})
  const payload=JSON.stringify({kind:'receipt',amount:30000,note:'سداد دفعة',party:'عبدالله قايد',label:'سند قبض'})

  await sender('noticeSend',{id:'NV-1',toPhone:'+967700000502',payload})
  await sender('noticeSend',{id:'NV-1',toPhone:'+967700000502',payload})   // repeated send is idempotent
  await sender('noticeSend',{id:'NV-2',toPhone:'+967700000999',payload},404)
  await sender('noticeSend',{id:'NV-3',toPhone:'+967700000501',payload},404) // sending to self is refused

  const inbox=await receiver('noticeInbox',{})
  const mine=inbox.filter(n=>n.id==='NV-1')
  assert.equal(mine.length,1)
  assert.equal(mine[0].status,'pending'); assert.equal(mine[0].incoming,true)
  assert.equal(mine[0].fromName,'محمد الأهدل'); assert.equal(mine[0].payload.amount,30000)

  await stranger('noticeDecide',{id:'NV-1',accept:true},403)       // only the receiver may decide
  await receiver('noticeDecide',{id:'NV-1',accept:false,reason:''},400) // rejecting needs a reason
  await receiver('noticeDecide',{id:'NV-1',accept:true})
  await receiver('noticeDecide',{id:'NV-1',accept:true},409)       // decided once

  const senderInbox=(await sender('noticeInbox',{})).filter(n=>n.id==='NV-1')
  assert.equal(senderInbox[0].status,'accepted'); assert.equal(senderInbox[0].incoming,false)
  console.log('PASS notices travel by phone, only the receiver decides, once, with a reason on reject')
} finally { server.close() }
