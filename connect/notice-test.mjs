import {service} from './server.mjs'
import {DatabaseSync} from 'node:sqlite'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-SYNC-02: the notices track is retired — its ops answer 410, and pre-existing rows are archived, not lost.
const dir=mkdtempSync(tmpdir()+'/oyo-notice-'),file=dir+'/notice.sqlite'
const seed=new DatabaseSync(file)
seed.exec("CREATE TABLE notices(id TEXT PRIMARY KEY,fromUid TEXT,toUid TEXT,fromPhone TEXT,toPhone TEXT,payload TEXT,status TEXT,reason TEXT,created INTEGER,changed INTEGER);INSERT INTO notices VALUES('N-OLD','a','b','+967700000001','+967700000002','{\"amount\":100}','accepted','',1,1);")
seed.close()

const port=18793, origin='http://127.0.0.1:'+port
const server=service({path:file,origin,push:()=>{}}).listen(port,'127.0.0.1')
let uid=''
const call=async(cookie,body)=>{const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,...body})});return {status:r.status,v:await r.json()}}
try{
  const reg=await fetch(origin+'/connect/api',{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify({op:'login',phone:'+967700000011',name:'أ',kind:'shop'})})
  const cookie=reg.headers.getSetCookie().map(x=>x.split(';')[0]).join('; ')
  uid=(await reg.json()).id
  assert.equal((await call(cookie,{op:'noticeSend',id:'NV-1',toPhone:'+967700000012',payload:'{"amount":1}'})).status,410)
  assert.equal((await call(cookie,{op:'noticeInbox'})).status,410)
  assert.equal((await call(cookie,{op:'noticeDecide',id:'NV-1',accept:true})).status,410)
  assert.equal((await call(cookie,{op:'me'})).status,200)
} finally { server.close() }

const db=new DatabaseSync(file,{readOnly:true})
try{
  assert.equal(db.prepare("SELECT COUNT(*) n FROM sqlite_master WHERE name='notices'").get().n,0)
  const archived=db.prepare('SELECT * FROM notices_archive').all()
  assert.equal(archived.length,1); assert.equal(archived[0].id,'N-OLD'); assert.equal(archived[0].status,'accepted')
  console.log('PASS notices ops answer 410 and old rows live on in notices_archive')
} finally { db.close() }
