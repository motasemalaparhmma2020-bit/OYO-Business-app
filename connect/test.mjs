import {verifyGoogleIdentity} from './core.mjs'
import {generateKeyPairSync,sign} from 'node:crypto'
import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {randomUUID} from 'node:crypto'
import {once} from 'node:events'
import {readFileSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {mkdtempSync,rmSync} from 'node:fs'
const dir=mkdtempSync(tmpdir()+'/oyo-')
const edge=process.argv.includes('--edge')
const origin=edge?'https://test.invalid':'http://127.0.0.1:18787'
const worker=edge?await (await import('./worker-test.mjs')).createFixture():null
const send=worker?worker.dispatchFetch.bind(worker):fetch
const googleAudience='test.apps.googleusercontent.com'
const start=()=>service({path:dir+'/test.sqlite',origin,legacyEnrollment:true,driveClient:googleAudience,push:()=>{}}).listen(18787,'127.0.0.1')
let server=edge?null:start()
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    if(op==='book-feed-test'){
      const r=await send(origin+'/connect/book-feed',{method:'POST',headers:{cookie,origin,'content-type':'text/plain'},body:data.cursor})
      assert.equal(r.status,expected);return r.text()
    }
    if(op==='socket-test')return send(origin+'/connect/live',{headers:{cookie,origin,Upgrade:'websocket'}})
    const r=await send(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(r.headers.has('set-cookie')&&['login','googleAuthenticate'].includes(op)){cookie=r.headers.getSetCookie().map(v=>v.split(';')[0]).join('; ');if(v.id)uid=v.id}
    if(op==='me'&&r.ok)uid=v.id
    return v
  }
}
try{
  // Verify signed Google identity tokens without sending test credentials to Google.
  const {privateKey,publicKey}=generateKeyPairSync('rsa',{modulusLength:2048})
  const key={...publicKey.export({format:'jwk'}),kid:'test-key',alg:'RS256'}
  const audience='test.apps.googleusercontent.com',nonce='nonce-test'
  const claims={sub:'google-subject',aud:audience,iss:'https://accounts.google.com',exp:Math.floor(Date.now()/1000)+60,nonce}
  const encode=x=>Buffer.from(JSON.stringify(x)).toString('base64url')
  const makeToken=(fields={})=>{
    const msg=encode({alg:'RS256',kid:key.kid})+'.'+encode({...claims,...fields})
    return msg+'.'+sign('RSA-SHA256',Buffer.from(msg),privateKey).toString('base64url')
  }
  const keys=async()=>({ok:true,json:async()=>({keys:[key]})})
  assert.equal(await verifyGoogleIdentity(makeToken(),audience,nonce,keys),'google-subject')
  await assert.rejects(()=>verifyGoogleIdentity(makeToken({aud:'other'}),audience,nonce,keys))
  await assert.rejects(()=>verifyGoogleIdentity(makeToken({nonce:'wrong'}),audience,nonce,keys))
  await assert.rejects(()=>verifyGoogleIdentity(makeToken({exp:1}),audience,nonce,keys))
  await assert.rejects(()=>verifyGoogleIdentity(makeToken({iss:'https://invalid.example'}),audience,nonce,keys))
  const signed=makeToken().split('.');signed[2]=Buffer.alloc(256).toString('base64url')
  await assert.rejects(()=>verifyGoogleIdentity(signed.join('.'),audience,nonce,keys))
  const a=client(),b=client(),c=client()
  await a('list',{},401)
  for(const [i,call] of [a,b,c].entries()){
    const phone='+96770000000'+i
    const creds={phone,name:'اختبار '+i,kind:['shop','personal','supplier'][i]}
    await call('login',creds)
  }
  if(!edge){
    // Mock only Google's public certificates; the service still verifies a real RSA signature.
    const originalFetch=globalThis.fetch
    globalThis.fetch=async(url,options)=>url==='https://www.googleapis.com/oauth2/v3/certs'
      ? new Response(JSON.stringify({keys:[key]}),{status:200}) : originalFetch(url,options)
    try{
      const first=await a('googleChallenge')
      const token=makeToken({nonce:first.nonce})
      await a('googleAuthenticate',{nonce:first.nonce,idToken:token})
      assert.equal((await a('me')).googleLinked,true)
      await a('googleAuthenticate',{nonce:first.nonce,idToken:token},401)
      const other=await b('googleChallenge')
      await b('googleAuthenticate',{nonce:other.nonce,idToken:makeToken({nonce:other.nonce})},409)
      const fresh=client(),challenge=await fresh('googleChallenge')
      await fresh('googleAuthenticate',{nonce:challenge.nonce,idToken:makeToken({nonce:challenge.nonce})})
      assert.equal((await fresh('me')).id,(await a('me')).id)
      const unlinked=client(),bad=await unlinked('googleChallenge')
      await unlinked('googleAuthenticate',{nonce:bad.nonce,idToken:makeToken({nonce:bad.nonce,sub:'unknown'})},403)
    }finally{globalThis.fetch=originalFetch}
  }
  await client()('login',{phone:'+966700000001',name:'خارج اليمن',kind:'personal'},400)
  const found=await a('lookup',{phone:'+967700000001'})
  const {id:peer}=found
  assert.equal(found.phone,'+967700000001')
  assert.equal(found.name,'اختبار 1')
  assert.equal(found.kind,'personal')
  assert.equal(found.hasStore,false)
  assert.equal(found.favourite,false)
  assert.ok(!('balance' in found)&&!('amount' in found)&&!('products' in found))
  await a('lookup',{phone:'+967123'},400)
  await a('lookup',{phone:'+967700000009'},404)
  // OYO-SYNC-01: favourites keep identity only, never financial data.
  assert.deepEqual(await a('favoriteList'),[])
  await a('favoriteAdd',{phone:found.phone,label:'تاجر متكرر'})
  const favourites=await a('favoriteList')
  assert.equal(favourites.length,1)
  assert.equal(favourites[0].phone,found.phone)
  assert.equal(favourites[0].label,'تاجر متكرر')
  assert.ok(!('amount' in favourites[0])&&!('balance' in favourites[0]))
  assert.equal((await a('lookup',{phone:found.phone})).favourite,true)
  await a('favoriteRemove',{phone:found.phone})
  assert.deepEqual(await a('favoriteList'),[])
  const author=(await a('me')).id
  const doc={id:randomUUID(),peer,kind:'pay',method:'jaib',beneficiary:'+967700000001',reference:'123456789',amount:25000}
  await a('send',{...doc,beneficiary:'+967700000002'},400)
  await a('send',{...doc,reading:{amount:24000}},400)
  await a('send',{...doc,reading:{reference:'555555555'}},400)
  let event
  if(edge){
    const socket=(await b('socket-test')).webSocket
    assert.ok(socket)
    socket.accept()
    event=new Promise((resolve,reject)=>{
      const timer=setTimeout(()=>reject(Error('missing notification')),3000)
      socket.addEventListener('message',e=>{clearTimeout(timer);socket.close();resolve(e.data)},{once:true})
    })
  }
  await a('send',doc)
  if(edge)assert.equal(await event,'refresh')
  await a('send',doc)
  await a('send',{...doc,id:randomUUID()},409)
  await a('send',{...doc,amount:1},409)
  assert.equal((await b('list')).length,1)
  assert.deepEqual(await c('list'),[])
  await c('proof',{id:doc.id},403)
  await a('issue',{id:doc.id},403)

  await c('history',{id:doc.id},403)
  assert.deepEqual((await a('history',{id:doc.id})).map(x=>x.action),['sent'])
  const decision={id:doc.id,digest:(await b('list'))[0].digest,action:'accepted',beneficiary:doc.beneficiary,confirm:true,amount:25000,reference:doc.reference}
  await a('decide',decision,403);await c('decide',decision,403)
  await b('decide',{...decision,beneficiary:'+967700000002'},400)
  await b('decide',{...decision,amount:24999},400)
  await b('decide',{...decision,reference:'12345'},400)
  assert.deepEqual(await a('statement',{peer}),[])
  await Promise.all([b('decide',decision),b('decide',decision)])
  await b('decide',{...decision,amount:24999},400)
  assert.deepEqual((await b('history',{id:doc.id})).map(x=>x.action),['sent','accepted'])
  await b('decide',{...decision,action:'edit',reason:'خطأ'},409)
  const redeem=async(code,status)=>{
    const r=await send(origin+'/connect/redeem',{method:'POST',headers:{'content-type':'text/plain',connection:'close'},body:code})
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
  if(server){server.close();await once(server,'close');server=start()}
  assert.equal((await a('download',vault)).encrypted,vault.encrypted)
  assert.equal((await a('statement',{peer})).length,2)
  await b('assign',{phone:'+967700000002',role:'cashier'},403)
  const delegated={...inv,id:randomUUID(),owner:author}
  await c('teamSend',delegated,403)
  const grantRole=role=>a('assign',{phone:'+967700000002',role})
  await grantRole('observer')
  assert.ok((await c('teamList',{owner:author})).length)
  await c('teamSend',delegated,403)
  await grantRole('cashier')
  await c('teamSend',{...delegated,kind:'buy'},403)
  await c('teamSend',delegated)
  assert.equal((await a('history',{id:delegated.id}))[0].actor,(await c('me')).id)
  const access=async(code,cmd,expected=200)=>{
    const r=await send(origin+'/connect/sync',{method:'POST',headers:{'content-type':'text/plain',connection:'close'},body:code+'|access|'+cmd})
    assert.equal(r.status,expected);return (await r.text()).split('|')
  }
  await b('access',{owner:author},403)
  const pass=await c('access',{owner:author})
  await access(pass.code,'status',401)
  const claimed=await access(pass.code,'claim')
  assert.deepEqual(claimed.slice(0,2),['cashier',author])
  await access(pass.code,'claim',401)
  await c('access',{owner:author},403)
  await access(claimed[2],'claim',401)
  assert.deepEqual(await access(claimed[2],'status'),claimed)
  await grantRole('remove')
  await access(claimed[2],'status',401)
  await c('teamList',{owner:author},403)
  await c('teamSend',{...delegated,id:randomUUID()},403)
  const device1=await a('pair',{scope:'business'}),device2=await a('pair',{scope:'business'})
  const sync=async(device,mode,revision,value='',expected=200,scope='business')=>{
    const r=await send(origin+'/connect/sync',{method:'POST',headers:{'content-type':'text/plain',connection:'close'},
      body:[device.key,scope,mode,revision,value].join('|')})
    assert.equal(r.status,expected);return r.text()
  }
  assert.equal(await sync(device1,'get',0),'same|0')
  const large=vault.encrypted+'a'.repeat(2100000)
  assert.equal(await sync(device1,'put',0,large),'saved|1')
  assert.equal(await sync(device2,'get',0),'data|1|'+large)
  assert.equal(await sync(device2,'put',0,vault.encrypted),'conflict|1')
  await sync(device2,'get',0,'',401,'personal')
  assert.equal(await sync(device1,'put',1,vault.encrypted),'saved|2')
  assert.equal(await sync(device2,'previous',2),'data|1|'+large)
  assert.equal(await sync(device2,'previous',1),'conflict|2')
  const personal=await a('pair',{scope:'personal'})
  assert.equal(await sync(personal,'get',0,'',200,'personal'),'same|0')
  await sync(personal,'previous',2,'',401,'business')
  assert.equal((await a('archive',{scope:'business'})).encrypted,vault.encrypted)
  assert.equal((await a('archive',{scope:'business',previous:true})).encrypted,large)
  assert.equal((await b('archive',{scope:'business'})).revision,0)
  assert.equal(await sync(device1,'identity',0),'owner|'+author)
  assert.ok((await sync(device1,'feed',0)).includes(doc.id))
  const catalog='SC1\nP\tp1\tأكياس تسوق\tمقاس 8\tتغليف\t355000\t20'
  assert.equal(await sync(device1,'store-publish',0,catalog),'store|1')
  assert.equal(await sync(device1,'store-publish',0,catalog),'store|1')
  const storeApi=async(body,expected=200)=>{
    const r=await send(origin+'/store/api',{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify(body)})
    assert.equal(r.status,expected);return r.json()
  }
  const publicCatalog=await storeApi({op:'catalog',phone:'+967700000000'})
  assert.equal(publicCatalog.products[0].name,'أكياس تسوق')
  const directory=await storeApi({op:'directory'})
  assert.deepEqual(directory.stores,[{name:'اختبار 0',phone:'700000000',activity:'',governorate:'',market:'',products:1}])
  assert.equal((await storeApi({op:'directory',q:'لا يوجد'})).stores.length,0)
  const order={op:'order',id:randomUUID(),storePhone:'+967700000000',customerPhone:'+967711222333',
    customerName:'عميل المتجر',note:'توصيل',items:[{id:'p1',quantity:2}]}
  assert.equal((await storeApi(order)).status,'pending')
  assert.equal((await storeApi(order)).status,'pending')
  await storeApi({...order,customerName:'اسم مختلف'},409)
  assert.equal((await storeApi({op:'track',id:order.id,customerPhone:order.customerPhone})).status,'pending')
  const storeFeed=await sync(device1,'store-feed',0)
  assert.ok(storeFeed.includes(order.id));assert.ok(storeFeed.includes('p1:2:355000'))
  assert.equal((await sync(device1,'store-feed',1)).split('\n').length,2)
  assert.equal(await sync(device1,'store-status',0,'SS1\n'+order.id+'\taccepted'),'status|')
  assert.equal((await storeApi({op:'track',id:order.id,customerPhone:order.customerPhone})).status,'accepted')
  await storeApi({op:'cancel',id:order.id,customerPhone:order.customerPhone},409)
  assert.equal(await sync(device1,'store-status',0,'SS1\n'+order.id+'\tdelivered'),'status|')
  assert.equal((await storeApi({op:'track',id:order.id,customerPhone:order.customerPhone})).status,'delivered')
  const cancelled={...order,id:randomUUID(),items:[{id:'p1',quantity:1}]}
  await storeApi(cancelled);await storeApi({op:'cancel',id:cancelled.id,customerPhone:cancelled.customerPhone})
  assert.equal((await storeApi({op:'track',id:cancelled.id,customerPhone:cancelled.customerPhone})).status,'cancelled')
  assert.ok((await sync(device1,'store-feed',1)).includes('\tcancelled'))
  const adjusted={...inv,id:randomUUID(),items:[{name:'أكياس',qty:4,price:100,free:1,discount:100}]}
  await a('send',{...adjusted,items:[{...adjusted.items[0],free:-1}]},400)
  await a('send',{...adjusted,items:[{...adjusted.items[0],discount:0}]},400)
  await a('send',adjusted);await decide(adjusted.id,'accepted')
  const line=await redeem((await b('issue',{id:adjusted.id})).code,200)
  assert.equal(line[0],'OYO2');assert.deepEqual(line.slice(-4),['4','100','1','100'])
  const request={id:doc.id,digest:decision.digest,reason:'تسوية اختبار'}
  await b('reverse',request,403)
  const undo=await a('reverse',request)
  assert.equal((await a('reverse',request)).id,undo.id)
  const acceptUndo={id:undo.id,digest:(await b('list')).find(r=>r.id===undo.id).digest,action:'accepted',confirm:true,amount:25000,reference:doc.reference}
  const beforeUndo=await a('statement',{peer})
  assert.ok(!beforeUndo.some(r=>r.doc===undo.id))
  await b('decide',acceptUndo);await b('decide',acceptUndo)
  const afterUndo=await a('statement',{peer})
  assert.equal(afterUndo.length,beforeUndo.length+1)
  assert.equal(afterUndo.find(r=>r.doc===undo.id).kind,'receive')
  assert.equal((await a('history',{id:doc.id})).at(-1).action,'reversed')
  const feed=await sync(device1,'feed',0)
  assert.ok(feed.includes(['RV1',author,doc.id,undo.id,'25000'].join('\t')))
  assert.ok(!feed.includes(['OYO1',author,doc.id].join('\t')))
  await a('issue',{id:doc.id},409)
  if(!edge){
    assert.deepEqual((await a('me')).books,['business'])
    // OYO-SYNC-01: no Google link needed any more.
    assert.deepEqual((await b('enableBook',{scope:'business'})).books.sort(),['business','personal'])
    assert.deepEqual((await a('enableBook',{scope:'personal'})).books,['business','personal'])
    const scoped={id:randomUUID(),peer,kind:'pay',amount:5432,method:'cash',authorScope:'personal',peerScope:'personal'}
    await a('send',scoped)
    assert.ok(!(await a('list',{scope:'business'})).some(r=>r.id===scoped.id))
    assert.ok((await a('list',{scope:'personal'})).some(r=>r.id===scoped.id))
    const scopedRow=(await b('list',{scope:'personal'})).find(r=>r.id===scoped.id)
    await b('decide',{id:scoped.id,digest:scopedRow.digest,action:'accepted',confirm:true,amount:5432,reference:''})
    const personalFeed=await a('book-feed-test',{cursor:'personal|0'})
    const businessFeed=await a('book-feed-test',{cursor:'business|0'})
    assert.ok(personalFeed.includes(scoped.id)&&personalFeed.includes('\tpersonal\t'))
    assert.ok(!businessFeed.includes(scoped.id)&&businessFeed.includes(adjusted.id))
    const encrypted='OYO-ENC-1:'+'1'.repeat(32)+':'+'2'.repeat(24)+':'+'3'.repeat(32)
    const snapshot={scope:'personal',mode:'put',revision:0,encrypted}
    assert.deepEqual(await b('snapshot',snapshot),{state:'saved',revision:1})
    assert.deepEqual(await a('snapshot',snapshot),{state:'saved',revision:1})
    assert.deepEqual(await a('snapshot',snapshot),{state:'conflict',revision:1})
    assert.deepEqual(await a('snapshot',{scope:'business',mode:'get',revision:0}),{state:'same',revision:0})
    assert.equal((await a('snapshot',{scope:'personal',mode:'get',revision:0})).encrypted,encrypted)
    assert.deepEqual(await a('snapshot',{...snapshot,revision:1}),{state:'saved',revision:2})
    assert.equal((await a('snapshot',{scope:'personal',mode:'previous',revision:2})).encrypted,encrypted)
    const invoiceProof='data:image/jpeg;base64,'+Buffer.from([255,216,255,224,0,16,74,70,73,70,0,1,255,217]).toString('base64')
    const withProof={...inv,id:randomUUID(),proof:invoiceProof}
    await a('send',withProof)
    assert.equal((await b('proof',{id:withProof.id})).proof,invoiceProof)
    await c('proof',{id:withProof.id},403)
    await a('send',{...withProof,id:randomUUID()},409)
    console.log('PASS invoice attachment isolation and duplicate prevention')
    const branch='shop_ab12_cd34',otherBranch='shop_111_222'
    await a('snapshot',{...snapshot,scope:branch},403)
    await a('branch-register',{scope:'business',label:'invalid'},400)
    assert.deepEqual(await a('branch-register',{scope:branch,label:'فرع أول'}),[{scope:branch,label:'فرع أول'}])
    await a('branch-register',{scope:otherBranch,label:'فرع ثاني'})
    assert.equal((await a('branch-list')).length,2)
    assert.deepEqual(await a('snapshot',{...snapshot,scope:branch}),{state:'saved',revision:1})
    assert.deepEqual(await a('snapshot',{...snapshot,scope:branch}),{state:'conflict',revision:1})
    assert.deepEqual(await a('snapshot',{scope:otherBranch,mode:'get',revision:0}),{state:'same',revision:0})
    assert.equal((await a('snapshot',{scope:branch,mode:'get',revision:0})).encrypted,encrypted)
    await b('snapshot',{scope:branch,mode:'get',revision:0},403) // b did not register this branch

    await a('list',{scope:branch},403)
    console.log('PASS isolated branch registration, authorization and snapshot CAS')
    await a('pushRegister',{registration:'fixture_'+ 'a'.repeat(60),installation:randomUUID()})
    const diagnostic=await a('pushTest')
    assert.deepEqual(await a('pushTestStatus',{id:diagnostic.id}),{submitted:false,received:false,displayed:false})
    await b('pushTestAck',{id:diagnostic.id,displayed:true},403)
    await a('pushTestAck',{id:diagnostic.id,displayed:false})
    assert.deepEqual(await a('pushTestStatus',{id:diagnostic.id}),{submitted:false,received:true,displayed:false})
    await a('pushTestAck',{id:diagnostic.id,displayed:true})
    assert.equal((await a('pushTestStatus',{id:diagnostic.id})).displayed,true)
    console.log('PASS same identity, separated feeds, snapshot concurrency and simulated push acknowledgement')
  }
  await a('unpair')
  await sync(device2,'get',0,'',401)
  const stale=await a('issue',{id:adjusted.id})
  await a('logout');await redeem(stale.code,403);await a('me',{},401)
  console.log('PASS sessions, isolation, replay, mismatch, approvals, invoices, revisions, restart and logout')
}finally{server?.close();await worker?.dispose();rmSync(dir,{recursive:true,force:true})}


