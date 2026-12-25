import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-PRIV-01/02 + OYO-NOTICE-05: the directory is not browsable by name, lookup returns only what
// the counterpart needs, and a notice carries the sender phone so the receiver books the mirror side.
const dir=mkdtempSync(tmpdir()+'/oyo-stage0-')
const port=18795, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/stage0.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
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
  const seller=client(), buyer=client()
  await seller('login',{phone:'+967700000511',name:'تاجر أ',kind:'shop'})
  await buyer('login',{phone:'+967700000512',name:'مشتري ب',kind:'shop'})

  // 1. Name / partial / city text never enumerates people.
  assert.deepEqual((await buyer('search',{q:'تاجر'})).people,[])
  assert.deepEqual((await buyer('search',{q:'تاج'})).people,[])
  assert.deepEqual((await buyer('search',{q:'700000'})).people,[])
  assert.deepEqual((await buyer('search',{q:'صنعاء'})).people,[])
  // 2. Only a full number answers, and only with recognition fields.
  const found=(await buyer('search',{q:'700000511'})).people
  assert.equal(found.length,1)
  assert.equal(found[0].phone,'+967700000511')
  for(const k of ['district','azla','area','market','owner_name','shop_phone'])assert.equal(found[0][k],undefined,k)

  // 3. lookup keeps name/kind/books/favourite but drops address and owner fields.
  const peer=await buyer('lookup',{phone:'+967700000511'})
  assert.equal(peer.name,'تاجر أ'); assert.equal(peer.phone,'+967700000511'); assert.equal(peer.kind,'shop')
  assert.ok(Array.isArray(peer.books))
  for(const k of ['district','azla','area','market','owner_name','shop_phone'])assert.equal(peer[k],undefined,k)

  // 4. The receiver can see who sent a notice, by phone.
  const payload=JSON.stringify({amount:30000,label:'سند قبض',party:'مشتري ب',receipt:true})
  await seller('noticeSend',{id:'NV-9',toPhone:'+967700000512',payload})
  const mine=(await buyer('noticeInbox',{})).find(n=>n.id==='NV-9')
  assert.equal(mine.fromPhone,'+967700000511')

  console.log('PASS directory is not browsable, lookup is trimmed, notice carries the sender phone')
} finally { server.close() }
