import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {randomUUID} from 'node:crypto'
import {once} from 'node:events'
import {readFileSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {mkdtempSync,rmSync} from 'node:fs'
const dir=mkdtempSync(tmpdir()+'/oyo-')
const origin='http://127.0.0.1:18787',codes=new Map()
const start=()=>service({path:dir+'/test.sqlite',origin,deliver:async(n,c)=>codes.set(n,c)}).listen(18787,'127.0.0.1')
let server=start()
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(r.headers.has('set-cookie')&&op==='verify'){cookie=r.headers.get('set-cookie').split(';')[0];uid=v.id}
    return v
  }
}
try{
  const a=client(),b=client(),c=client()
  await a('list',{},401)
  for(const [i,call] of [a,b,c].entries()){
    const phone='+96770000000'+i
    await call('start',{phone})
    await call('verify',{phone,code:'wrong'},401)
    const creds={phone,code:codes.get(phone),name:'اختبار '+i,kind:['shop','personal','supplier'][i]}
    await call('verify',creds);await call('verify',creds,401)
  }
  const {id:peer}=await a('lookup',{phone:'+967700000001'})
  const author=(await a('me')).id
  const doc={id:randomUUID(),peer,kind:'pay',method:'jaib',reference:'123456789',amount:25000}
  await a('send',doc);await a('send',doc)
  await a('send',{...doc,id:randomUUID()},409)
  await a('send',{...doc,amount:1},409)
  assert.equal((await b('list')).length,1)
  assert.deepEqual(await c('list'),[])
  await c('proof',{id:doc.id},403)
  await a('issue',{id:doc.id},403)

  await c('history',{id:doc.id},403)
  assert.deepEqual((await a('history',{id:doc.id})).map(x=>x.action),['sent'])
  const decision={id:doc.id,digest:(await b('list'))[0].digest,action:'accepted',confirm:true,amount:25000,reference:doc.reference}
  await a('decide',decision,403);await c('decide',decision,403)
  await b('decide',{...decision,amount:24999},400)
  await b('decide',{...decision,reference:'12345'},400)
  assert.deepEqual(await a('statement',{peer}),[])
  await Promise.all([b('decide',decision),b('decide',decision)])
  await b('decide',{...decision,amount:24999},400)
  assert.deepEqual((await b('history',{id:doc.id})).map(x=>x.action),['sent','accepted'])
  await b('decide',{...decision,action:'edit',reason:'خطأ'},409)
  const redeem=async(code,status)=>{
    const r=await fetch(origin+'/connect/redeem',{method:'POST',headers:{'content-type':'text/plain',connection:'close'},body:code})
    assert.equal(r.status,status)
    return (await r.text()).split('\t')
  }
  await c('issue',{id:doc.id},403)
  const grant=await a('issue',{id:doc.id})
  assert.deepEqual((await redeem(grant.code,200)).slice(7,10),['pay','25000','YER'])
  await redeem(grant.code,403)
  const other=await b('issue',{id:doc.id})
  assert.equal((await redeem(other.code,200))[7],'receive')
  const first=await a('statement',{peer})
  assert.equal(first.length,1);assert.equal(first[0].kind,'pay')
  assert.equal((await b('statement',{peer:author}))[0].kind,'receive')
  const inv={id:randomUUID(),peer,kind:'sale',method:'credit',items:[{name:'صنف',qty:3,price:100}],amount:300}
  await a('send',{...inv,amount:301},400);await a('send',inv)
  const decide=async(id,action)=>b('decide',{id,digest:(await b('list')).find(d=>d.id===id).digest,action,reason:action==='accepted'?'':'مراجعة',confirm:true,amount:300,reference:''})
  await decide(inv.id,'edit')
  const id=randomUUID()
  await a('send',{...inv,id,previous:inv.id});await decide(id,'accepted')
  assert.equal((await b('statement',{peer:author})).find(r=>r.doc===id).kind,'buy')
  for(const action of ['rejected','waiting']){
    const id=randomUUID();await a('send',{...doc,id,reference:id.toUpperCase()});await decide(id,action)
  }
  assert.equal((await a('statement',{peer})).length,2)
  const cancelId=randomUUID()
  await a('send',{...inv,id:cancelId})
  const cancel={id:cancelId,digest:(await a('list')).find(r=>r.id===cancelId).digest,reason:'إلغاء'}
  await b('cancel',cancel,403);await a('cancel',cancel);await a('cancel',cancel)
  assert.deepEqual((await a('history',{id:cancelId})).map(x=>x.action),['sent','cancelled'])
  await b('decide',{...cancel,reason:'',action:'accepted',amount:300,reference:'',confirm:true},409)
  await a('cancel',{id:doc.id,digest:decision.digest,reason:'إلغاء'},409)
  const vault={scope:'business',revision:0,encrypted:'OYO-ENC-1:'+'a'.repeat(32)+':'+'0'.repeat(24)+':'+'b'.repeat(64)}
  await a('upload',vault);await a('upload',vault,409)
  assert.equal((await b('download',vault)).revision,0)
  server.close();await once(server,'close');server=start()
  assert.equal((await a('download',vault)).encrypted,vault.encrypted)
  assert.equal((await a('statement',{peer})).length,2)
  const stale=await a('issue',{id:doc.id})
  await a('logout');await redeem(stale.code,403);await a('me',{},401)
  console.log('PASS sessions, isolation, replay, mismatch, approvals, invoices, revisions, restart and logout')
}finally{server.close();rmSync(dir,{recursive:true,force:true})}
