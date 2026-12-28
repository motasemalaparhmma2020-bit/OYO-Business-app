import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-PENDING-01: a document sent to a number with no OYO account is parked by phone,
// then claimed automatically the moment that person signs up — idempotently.
const dir=mkdtempSync(tmpdir()+'/oyo-docs-pending-')
const port=18801, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/pending.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return {
    async api(op,data={},expected=200){
      const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
      const v=await r.json()
      assert.equal(r.status,expected,op+' '+JSON.stringify(v))
      if(op==='login'){cookie=r.headers.getSetCookie().map(x=>x.split(';')[0]).join('; ');if(v.id)uid=v.id}
      return v
    }
  }
}
try{
  const a=client()
  const A=await a.api('login',{phone:'+967700000801',name:'تاجر أ',kind:'shop'})

  // Recipient is not registered yet.
  await a.api('lookup',{phone:'+967700000802'},404)

  const id='44444444-4444-4444-8444-444444444444'
  const sale={id,toPhone:'+967700000802',kind:'sale',amount:9000,method:'credit',reference:'',note:'فاتورة آجل',
    authorScope:'business',items:[{name:'سكر',qty:3,price:3000}]}
  const parked=await a.api('sendPending',sale)
  assert.equal(parked.status,'awaiting')
  // Same UUID twice = idempotent; same UUID with another amount = conflict.
  assert.equal((await a.api('sendPending',sale)).status,'awaiting')
  await a.api('sendPending',{...sale,amount:8000,items:[{name:'سكر',qty:4,price:2000}]},409)

  // B signs up with that exact number and claims the pending document.
  const b=client()
  const B=await b.api('login',{phone:'+967700000802',name:'تاجر ب',kind:'shop'})
  const inbox=await b.api('list',{scope:'all'})
  assert.equal(inbox.length,1)
  assert.equal(inbox[0].id,id)
  assert.equal(inbox[0].status,'pending')
  assert.equal(inbox[0].body.kind,'sale')
  assert.equal(inbox[0].author,A.id)

  // Author now sees the same document in their list (peer was resolved on claim).
  const sent=(await a.api('list',{scope:'all'})).find(x=>x.id===id)
  assert.ok(sent && sent.peer===B.id)

  // Receiver accepts → inverse posting for them (sale becomes buy).
  const row=inbox[0]
  await b.api('decide',{id,digest:row.digest,action:'accepted',amount:9000,reference:'',confirm:true})
  const stB=await b.api('statement',{peer:A.id,scope:'business'})
  assert.equal(stB.length,1)
  assert.equal(stB[0].kind,'buy')
  assert.equal(stB[0].amount,9000)

  // A second sign-up cannot claim an already-claimed document.
  const c=client()
  await c.api('login',{phone:'+967700000802',name:'مكرر',kind:'shop'},403)

  console.log('PASS docs pending: parked by phone, idempotent, claimed at sign-up, inverse journal on accept')
} finally { server.close() }
