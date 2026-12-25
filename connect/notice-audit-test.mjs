import {service} from './server.mjs'
import {auditNotices, senderSide} from './notice-audit.mjs'
import {DatabaseSync} from 'node:sqlite'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-NOTICE-07: the damage audit must find every accepted notice — receipts and payments —
// whichever way the boolean was stored (JSON true/false, "true"/"false", or missing).
const dir=mkdtempSync(tmpdir()+'/oyo-audit-')
const file=dir+'/audit.sqlite'
const port=18797, origin='http://127.0.0.1:'+port
const server=service({path:file,origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return async(op,data={})=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    if(op==='login'){cookie=r.headers.getSetCookie().map(x=>x.split(';')[0]).join('; ');if(v.id)uid=v.id}
    return {status:r.status,v}
  }
}
try{
  const a=client(), b=client()
  await a('login',{phone:'+967700000601',name:'تاجر أ',kind:'shop'})
  await b('login',{phone:'+967700000602',name:'مشتري ب',kind:'shop'})
  const cases=[
    ['N-1',{amount:1000,receipt:true,label:'سند قبض'}],
    ['N-2',{amount:2000,receipt:false,label:'سند صرف'}],
    ['N-3',{amount:3000,receipt:'true',label:'سند قبض'}],
    ['N-4',{amount:4000,receipt:'false',label:'سند صرف'}],
    ['N-5',{amount:5000,label:'سند قبض بلا علم'}],
    ['N-6',{amount:6000,receipt:true,label:'سند مرفوض'}],
  ]
  for(const [id,payload] of cases) await a('noticeSend',{id,toPhone:'+967700000602',payload:JSON.stringify(payload)})
  for(const [id] of cases.slice(0,5)) await b('noticeDecide',{id,accept:true})
  await b('noticeDecide',{id:'N-6',accept:false,reason:'مبلغ خاطئ'})
} finally { server.close() }

const db=new DatabaseSync(file,{readOnly:true})
try{
  // The naive query only sees the string form: JSON booleans and a missing flag are missed,
  // which is why the first report under-counted (1 of 3 receipts, 0 of 2 payments).
  const naive=db.prepare("SELECT COUNT(*) AS n FROM notices WHERE status='accepted' AND json_extract(payload,'$.receipt')='true'").get().n
  assert.equal(naive,1,'naive = true query must only catch the string form')
  const audit=auditNotices(db)
  assert.equal(audit.total,5,'rejected notice must be excluded')
  assert.deepEqual(audit.items.map(i=>i.id).sort(),['N-1','N-2','N-3','N-4','N-5'])
  assert.deepEqual(audit.items.filter(i=>i.senderSide==='receipt').map(i=>i.id).sort(),['N-1','N-3','N-5'])
  assert.deepEqual(audit.items.filter(i=>i.senderSide==='payment').map(i=>i.id).sort(),['N-2','N-4'])
  for(const item of audit.items){
    assert.equal(item.receiverBooked,item.senderSide==='receipt'?'RECEIPT':'PAYMENT')
    assert.equal(item.receiverShouldBook,item.senderSide==='receipt'?'PAYMENT':'RECEIPT')
    assert.equal(item.localVoucherId,'NV-'+item.id)
  }
  assert.equal(audit.items.find(i=>i.id==='N-2').amount,2000)
  // Old client rule: missing flag counted as a receipt.
  assert.equal(senderSide({}),'receipt')
  assert.equal(senderSide({receipt:false}),'payment')
  assert.equal(senderSide({receipt:'false'}),'payment')
  console.log('PASS audit finds both sides and all payload shapes; naive query misses booleans')
} finally { db.close() }
