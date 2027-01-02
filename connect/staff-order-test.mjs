import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-STAFF-02: a cashier sale is queued for the owner, approved once, and never duplicated.
const dir=mkdtempSync(tmpdir()+'/oyo-stafforder-')
const port=18791, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/stafforder.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(op==='login'){cookie=r.headers.getSetCookie().map(v=>v.split(';')[0]).join('; ');if(v.id)uid=v.id}
    return v
  }
}
try{
  const owner=client(),staff=client(),other=client()
  await owner('login',{phone:'+967700000211',name:'صاحب المحل',kind:'shop'})
  await owner('saveProfile',{profile:{activity:'بقالة',activityType:'retail',shopName:'بقالة النور',ownerName:'صاحب المحل',shopPhone:'+967777000111',governorate:'صنعاء',district:'همدان',azla:'ربع',area:'شارع',market:'سوق'}})
  await staff('login',{phone:'+967700000212',name:'كاشير',kind:'personal'})
  await other('login',{phone:'+967700000213',name:'محل آخر',kind:'shop'})
  const ownerId=(await owner('me')).id
  await owner('assign',{phone:'+967700000212',role:'cashier'})
  await owner('staffCredential',{phone:'+967700000212',role:'cashier',username:'staff.order',password:'secret12'},200)

  // The cashier submits a sale with item detail; a retry with the same id is stored once.
  const sale={owner:ownerId,id:'sale-1',amount:120000,items:JSON.stringify([{id:'p1',name:'سكر',qty:2,price:60000}])}
  const first=await staff('staffSale',sale)
  assert.equal(first.saved,true)
  const again=await staff('staffSale',sale)
  assert.equal(again.repeat,true)
  let list=await owner('staffSales',{})
  assert.equal(list.sales.length,1)
  assert.equal(list.sales[0].status,'pending')
  assert.match(list.sales[0].items,/سكر/)

  // The cashier only reads the catalog of a shop they are delegated to.
  const catalog=(await staff('staffCatalog',{owner:ownerId}))
  assert.equal(catalog.products.length,0)
  await other('staffCatalog',{owner:ownerId},403)
  await staff('staffCatalog',{owner:(await other('me')).id},403)

  // Another owner can neither decide nor see the queue.
  await other('staffDecide',{id:'sale-1',approve:true,invoice:'INV-STAFF-sale-1'},404)
  assert.equal((await other('staffSales',{})).sales.length,0)

  // Rejecting a different sale closes it without an invoice.
  await staff('staffSale',{owner:ownerId,id:'sale-2',amount:5000,items:'[]'})
  assert.equal((await owner('staffDecide',{id:'sale-2',approve:false})).status,'rejected')
  assert.equal((await owner('staffDecide',{id:'sale-2',approve:false})).status,'rejected')

  // Approval requires a real invoice number and happens only once.
  await owner('staffDecide',{id:'sale-1',approve:true,invoice:'BAD'},400)
  const approved=await owner('staffDecide',{id:'sale-1',approve:true,invoice:'INV-STAFF-sale-1'})
  assert.equal(approved.status,'approved')
  assert.equal(approved.invoice,'INV-STAFF-sale-1')
  await owner('staffDecide',{id:'sale-1',approve:true,invoice:'INV-STAFF-sale-1'},409)

  // The cashier sees the decision on their own history.
  const mine=await staff('myStaffSales',{})
  assert.equal(mine.sales.length,2)
  const decided=mine.sales.find(s=>s.id==='sale-1')
  assert.equal(decided.status,'approved')
  assert.equal(decided.invoice,'INV-STAFF-sale-1')
  assert.equal((await staff('myStaffSales',{})).sales.find(s=>s.id==='sale-2').status,'rejected')

  // The owner queue now carries the decision and stays one row per sale.
  list=await owner('staffSales',{})
  assert.equal(list.sales.length,2)
  assert.equal(list.sales.find(s=>s.id==='sale-1').status,'approved')
  console.log('PASS staff sale queue, idempotent retry, owner decision and cashier history')
} finally {
  server.close()
}
