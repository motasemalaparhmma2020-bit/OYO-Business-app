import {service} from './server.mjs'
import {randomUUID} from 'node:crypto'
import assert from 'node:assert/strict'
import {once} from 'node:events'
const origin='http://127.0.0.1:18788'
let wake=0
const server=service({origin,path:':memory:',push:()=>wake++}).listen(18788,'127.0.0.1')
await once(server,'listening')
function client(){
  const jar=new Map();let uid
  return async(op,data={},status=200)=>{
    if(op==='book-feed'){
      const response=await fetch(origin+'/connect/book-feed',{method:'POST',headers:{Origin:data.origin||origin,'Content-Type':'text/plain',Cookie:[...jar].map(([k,v])=>k+'='+v).join('; ')},body:String(data.cursor??0)})
      assert.equal(response.status,status)
      return response.text()
    }
    if(op==='listen')return fetch(origin+'/connect/events',{headers:{Cookie:[...jar].map(([k,v])=>k+'='+v).join('; ')},signal:data.signal})
    const response=await fetch(origin+'/connect/api',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json',Cookie:[...jar].map(([k,v])=>k+'='+v).join('; ')},body:JSON.stringify({uid,op,...data})})
    const result=await response.json();assert.equal(response.status,status,op+' '+JSON.stringify(result))
    for(const h of response.headers.getSetCookie()){const [k,v]=h.split(';')[0].split('=');jar.set(k,v)}
    if(op==='login'&&status===200)uid=result.id
    return result
  }
}
try{
 const a=client(),b=client(),c=client(),intruder=client()
 const pa={phone:'+967700000008',name:'تاجر تجريبي',kind:'shop'},pb={phone:'+967700000009',name:'مشتري تجريبي',kind:'personal'}
 const {id:author}=await a('login',pa),{id:peer}=await b('login',pb)
 await c('login',{phone:'+967700000007',name:'حساب آخر',kind:'personal'})
 await intruder('login',pb,403);await intruder('list',{},401)
 await intruder('login',{phone:'+967100000001',name:'خطأ',kind:'personal'},400)
 assert.equal((await a('lookup',{phone:pb.phone})).name,pb.name)
 await a('pair',{scope:'business'},410);await a('access',{},410)
 assert.equal((await b('pushStatus')).registered,false)
 await b('pushRegister',{registration:'fake-test-only-'+ 'a'.repeat(60),installation:randomUUID()})
 assert.equal((await b('pushStatus')).registered,true);assert.equal((await c('pushStatus')).registered,false)
 const doc={id:randomUUID(),peer,kind:'pay',amount:30,method:'cash',note:'تجريبي'}
 const abort=new AbortController()
 const stream=await b('listen',{signal:abort.signal}),reader=stream.body.getReader()
 const first=await reader.read();assert.match(new TextDecoder().decode(first.value),/refresh/)
 await a('send',doc);assert.equal(wake,1)
 const live=await reader.read();assert.match(new TextDecoder().decode(live.value),/refresh/)
 abort.abort();await reader.cancel().catch(()=>{})
 await a('send',doc);assert.equal(wake,1)
 assert.equal((await b('list')).length,1);assert.deepEqual(await c('list'),[])
 assert.deepEqual(await b('approvedFeed'),[])
 assert.equal((await b('book-feed')).split('\n').length,1)
 await intruder('book-feed',{},401)
 await b('book-feed',{origin:'https://untrusted.example'},403)
 const digest=(await b('list'))[0].digest,decision={id:doc.id,digest,action:'accepted',confirm:true,amount:30,reference:''}
 await c('decide',decision,403);await b('decide',{...decision,amount:31},400)
 await b('decide',decision);await b('decide',decision)
 assert.equal(wake,2)
 assert.equal((await a('statement',{peer}))[0].kind,'pay');assert.equal((await b('statement',{peer:author}))[0].kind,'receive')
 assert.equal((await b('approvedFeed')).length,1);assert.equal((await a('approvedFeed')).length,1)
 const feed=(await b('book-feed')).split('\n')
 assert.equal(feed.length,2);assert.equal(feed[0].split('\t')[1],peer)
 assert.equal(feed[0].split('\t')[2],pb.phone)
 assert.equal(feed[1].split('\t')[2],doc.id);assert.equal(feed[1].split('\t')[7],'receive')
 assert.equal((await c('book-feed')).split('\n').length,1)
 assert.equal((await b('book-feed',{cursor:feed[0].split('\t')[4]})).split('\n').length,1)
 assert.equal((await a('book-feed')).split('\n')[1].split('\t')[7],'pay')
 await a('issue',{id:doc.id},410)
 const invoice={id:randomUUID(),peer,kind:'sale',method:'credit',amount:300,items:[{name:'صنف',qty:3,price:100}]}
 await a('send',invoice)
 await b('decide',{id:invoice.id,digest:(await b('list')).find(r=>r.id===invoice.id).digest,action:'accepted',confirm:true,amount:300,reference:''})
 assert.equal((await b('statement',{peer:author})).filter(r=>r.kind==='buy').length,1)
 await b('logout');await b('book-feed',{},401);await b('me',{},401);await intruder('login',pb,403)
 assert.equal((await b('login',pb)).id,peer);assert.equal((await b('list')).length,2)
 console.log('PASS pilot: device-bound identity, phone lookup, no manual pairing, notification trigger, mirrored voucher/invoice and deduplication, private accounting feed, same-device login')
}finally{server.close();await once(server,'close')}
