import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-SYNC-03: end-to-end voucher lifecycle through the single documents path (docs -> journal ->
// statement -> book-feed), with zero Google link, idempotent outbox retries, inverse posting once,
// reject leaving zero journal rows, and push notifications queued on send + decide.
const dir=mkdtempSync(tmpdir()+'/oyo-docs-vch-')
const port=18799, origin='http://127.0.0.1:'+port
const pushed=[]
const server=service({path:dir+'/vch.sqlite',origin,push:()=>pushed.push('tick')}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return {
    get cookie(){return cookie},
    async api(op,data={},expected=200){
      const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
      const v=await r.json()
      assert.equal(r.status,expected,op+' '+JSON.stringify(v))
      if(op==='login'){cookie=r.headers.getSetCookie().map(x=>x.split(';')[0]).join('; ');if(v.id)uid=v.id}
      return v
    },
    async feed(scope='business',cursor=0){
      const r=await fetch(origin+'/connect/book-feed',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'text/plain'},body:`${scope}|${cursor}`})
      assert.equal(r.status,200)
      return await r.text()
    }
  }
}
try{
  const a=client(), b=client()
  const A=await a.api('login',{phone:'+967700000701',name:'تاجر أ',kind:'shop'})
  const B=await b.api('login',{phone:'+967700000702',name:'تاجر ب',kind:'shop'})

  // Lookup works for subscriber and returns 404 for non-subscriber.
  const peer=await a.api('lookup',{phone:'+967700000702'})
  assert.equal(peer.id,B.id)
  await a.api('lookup',{phone:'+967700000999'},404)

  // Send a cash receive voucher via docs (no Google required).
  const id='11111111-1111-4111-8111-111111111111'
  await a.api('send',{id,peer:B.id,kind:'receive',amount:5200,method:'cash',reference:'',note:'سند قبض',authorScope:'business'})
  // Outbox retry with identical UUID + digest is idempotent.
  const dup=await a.api('send',{id,peer:B.id,kind:'receive',amount:5200,method:'cash',reference:'',note:'سند قبض',authorScope:'business'})
  assert.equal(dup.status,'pending')
  // Same UUID with different amount is rejected 409.
  await a.api('send',{id,peer:B.id,kind:'receive',amount:9999,method:'cash',reference:'',note:'سند قبض',authorScope:'business'},409)

  // Receiver sees incoming pending doc; approves once; double accept is idempotent.
  const row=(await b.api('list',{scope:'all'})).find(x=>x.id===id)
  assert.ok(row && row.status==='pending')
  await b.api('decide',{id,digest:row.digest,action:'accepted',amount:5200,reference:'',confirm:true})
  await b.api('decide',{id,digest:row.digest,action:'accepted',amount:5200,reference:'',confirm:true})

  // Rejected voucher leaves zero journal entries.
  const rej='22222222-2222-4222-8222-222222222222'
  await a.api('send',{id:rej,peer:B.id,kind:'pay',amount:1000,method:'cash',reference:'',note:'مرفوض',authorScope:'business'})
  const rejRow=(await b.api('list',{scope:'all'})).find(x=>x.id===rej)
  await b.api('decide',{id:rej,digest:rejRow.digest,action:'rejected',reason:'مبلغ خاطئ'})

  // Statement mirrors exactly (A: receive 5200, B: pay 5200) — only 1 row each.
  const stA=await a.api('statement',{peer:B.id,scope:'business'})
  const stB=await b.api('statement',{peer:A.id,scope:'business'})
  assert.equal(stA.length,1); assert.equal(stA[0].kind,'receive'); assert.equal(stA[0].amount,5200)
  assert.equal(stB.length,1); assert.equal(stB[0].kind,'pay'); assert.equal(stB[0].amount,5200)

  // Book feed delivers both sides with inverse kinds for automatic local posting.
  const feedA=(await a.feed('business',0)).split('\n')
  const feedB=(await b.feed('business',0)).split('\n')
  assert.equal(feedA.length,2); assert.equal(feedA[1].split('\t')[7],'receive')
  assert.equal(feedB.length,2); assert.equal(feedB[1].split('\t')[7],'pay')

  // Retired notices endpoint cannot be used.
  await a.api('noticeSend',{id:'NV-1',toPhone:'+967700000702',payload:'{"amount":100}'},410)

  // Without Google link, snapshot sync works for both accounts.
  const encrypted='OYO-ENC-1:'+'1'.repeat(32)+':'+'2'.repeat(24)+':'+'3'.repeat(32)
  assert.deepEqual(await a.api('snapshot',{scope:'business',mode:'put',revision:0,encrypted}),{state:'saved',revision:1})
  // Push transport was woken up for send + decide.
  assert.ok(pushed.length>=2,'expected push ticks on send and decide, got '+pushed.length)
  console.log('PASS docs voucher flow: idempotent outbox retry, inverse journal/statement/book-feed, reject clean, push ticks '+pushed.length+', no Google sync')
} finally { server.close() }
