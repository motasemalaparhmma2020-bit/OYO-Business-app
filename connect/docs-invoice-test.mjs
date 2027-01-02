import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-SYNC-04: a credit invoice from A to B through the same documents path (docs -> journal ->
// statement -> book-feed). The sender posts nothing until B accepts; then both sides get one
// mirror journal row, the feed carries the invoice with its lines and the inverse kind for the
// buyer, re-accepting never duplicates, and a rejected invoice leaves zero journal rows.
const dir=mkdtempSync(tmpdir()+'/oyo-docs-inv-')
const port=18798, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/inv.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return {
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
  const A=await a.api('login',{phone:'+967700000811',name:'محل أ',kind:'shop'})
  const B=await b.api('login',{phone:'+967700000812',name:'محل ب',kind:'shop'})
  const peer=await a.api('lookup',{phone:'+967700000812'})
  assert.equal(peer.id,B.id)

  // Sale invoice: two lines, one with a line discount. 3×1200 + 2×2500 − 100 = 8500.
  const id='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'
  const items=[{name:'أكياس',qty:3,price:1200},{name:'كيس كبير',qty:2,price:2500,discount:100}]
  const doc={id,peer:B.id,kind:'sale',amount:8500,method:'credit',reference:'',note:'فاتورة بيع',items,authorScope:'business'}
  await a.api('send',doc)
  // Same UUID + digest is idempotent; the same UUID with different lines is a conflict.
  assert.equal((await a.api('send',doc)).status,'pending')
  await a.api('send',{...doc,items:[{name:'أكياس',qty:3,price:1200},{name:'كيس كبير',qty:2,price:2550,discount:200}]},409)
  // A cash invoice or a mismatched total never becomes a document.
  await a.api('send',{...doc,id:'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',method:'cash',items:[]},400)
  await a.api('send',{...doc,id:'cccccccc-cccc-4ccc-8ccc-cccccccccccc',amount:9999},400)

  // Nothing reaches either book before the buyer decides.
  assert.equal((await a.api('statement',{peer:B.id,scope:'business'})).length,0)
  assert.equal((await b.api('statement',{peer:A.id,scope:'business'})).length,0)

  // B accepts (twice: the second call is a no-op) and a second invoice is rejected.
  const row=(await b.api('list',{scope:'all'})).find(x=>x.id===id)
  assert.equal(row.status,'pending')
  const accept={id,digest:row.digest,action:'accepted',amount:8500,reference:'',confirm:true}
  await b.api('decide',accept)
  await b.api('decide',accept)
  const rej='dddddddd-dddd-4ddd-8ddd-dddddddddddd'
  await a.api('send',{id:rej,peer:B.id,kind:'sale',amount:5000,method:'credit',reference:'',items:[{name:'أكياس',qty:1,price:5000}],authorScope:'business'})
  const rejRow=(await b.api('list',{scope:'all'})).find(x=>x.id===rej)
  await b.api('decide',{id:rej,digest:rejRow.digest,action:'rejected',reason:'السعر غير صحيح'})

  // One journal row per side with mirrored kinds — the seller 'sale', the buyer 'buy'.
  const stA=await a.api('statement',{peer:B.id,scope:'business'})
  const stB=await b.api('statement',{peer:A.id,scope:'business'})
  assert.equal(stA.length,1);assert.equal(stA[0].kind,'sale');assert.equal(stA[0].amount,8500)
  assert.equal(stB.length,1);assert.equal(stB[0].kind,'buy');assert.equal(stB[0].amount,8500)

  // book-feed carries the invoice itself: kind, credit, two lines with their net prices.
  const feedA=(await a.feed('business',0)).split('\n')
  const feedB=(await b.feed('business',0)).split('\n')
  assert.equal(feedA.length,2);assert.equal(feedB.length,2)
  const seller=feedA[1].split('\t'), buyer=feedB[1].split('\t')
  assert.equal(seller[0],'OYO2');assert.equal(seller[7],'sale');assert.equal(buyer[7],'buy')
  assert.equal(seller[8],'8500');assert.equal(buyer[8],'8500')
  assert.equal(seller[11],'credit');assert.equal(buyer[11],'credit')
  assert.equal(seller[12],'');assert.equal(seller[13],'2');assert.equal(buyer[13],'2')
  assert.deepEqual(seller.slice(14,17),['أكياس','3','1200'])
  assert.deepEqual(seller.slice(19,24),['كيس كبير','2','2500','0','100'])
  assert.deepEqual(buyer.slice(14),seller.slice(14))
  console.log('PASS docs invoice flow: 2-line credit sale, mirrored journal, inverse book-feed with lines, idempotent accept, reject clean')
} finally { server.close() }
