// Private same-origin API. One process per durable SQLite volume.
import {DatabaseSync} from 'node:sqlite'
import {createServer} from 'node:http'
import {randomBytes,randomInt,createHash,randomUUID} from 'node:crypto'
import {spawn} from 'node:child_process'
import {readFileSync} from 'node:fs'
const hash=x=>createHash('sha256').update(x).digest('hex')
function check(ok,message='بيانات غير صالحة',status=400){
  if(!ok) throw Object.assign(new Error(message),{status})
}
const phone=x=>typeof x==='string' && /^\+[1-9]\d{7,14}$/.test(x)
const clean=(s,max)=>typeof s==='string'&&s.trim()&&s.length<=max&&!/[\u0000-\u001f\u202a-\u202e\u2066-\u2069]/.test(s)
const money=x=>Number.isSafeInteger(x)&&x>0&&x<=1e12
function image(data){
  check(typeof data==='string'&&data.length<=2800000&&/^data:image\/jpeg;base64,[a-zA-Z0-9+/]+=*$/.test(data))
  const b=Buffer.from(data.split(',')[1],'base64')
  check(b.length>10&&b.readUInt16BE()===65496)
  return b
}
let busy=false
async function scan(data,crop=false){
  const bytes=image(data)
  check(!busy,'أعد المحاولة بعد قليل',429)
  busy=true
  try{
    const text=await new Promise((resolve,reject)=>{
      const p=spawn('tesseract',['stdin','stdout','--psm',crop?'8':'6'],{timeout:12000,stdio:['pipe','pipe','ignore']})
      let result=''
      p.stdin.on('error',()=>{})
      p.on('error',reject)
      p.stdout.on('data',chunk=>{result+=chunk;if(result.length>20000)p.kill()})
      p.on('close',code=>code?reject(Error()):resolve(result))
      p.stdin.end(bytes)
    })
    const reference=text.match(/\b\d{11,24}\b/)?.[0]
    const amount=text.match(/\b\d{1,3}(?:,\d{3})+\b/)?.[0]
    return {reference,amount:amount?Number(amount.replaceAll(',','')):undefined}
  }catch{check(false,'تعذرت قراءة الصورة، أدخل المرجع يدويًا',422)}
  finally{busy=false}
}

export function service({path,origin,deliver}){
  const dev=/^http:\/\/127\.0\.0\.1(:\d+)?$/.test(origin)
  check(dev||new URL(origin).protocol==='https:')
  const db=new DatabaseSync(path)
  db.exec(`
    PRAGMA journal_mode=WAL;
    PRAGMA foreign_keys=ON;
    CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY,phone TEXT UNIQUE,name TEXT,kind TEXT);
    CREATE TABLE IF NOT EXISTS secrets(uid TEXT PRIMARY KEY REFERENCES users,k TEXT);
    CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY,uid TEXT REFERENCES users,expires INTEGER);
    CREATE TABLE IF NOT EXISTS docs(id TEXT PRIMARY KEY,author TEXT REFERENCES users,peer TEXT REFERENCES users,
      body TEXT,digest TEXT,proof TEXT,ref TEXT,status TEXT,reason TEXT,created INTEGER,changed INTEGER);
    CREATE UNIQUE INDEX IF NOT EXISTS live_ref ON docs(ref) WHERE status IN ('pending','accepted');
    CREATE UNIQUE INDEX IF NOT EXISTS live_proof ON docs(json_extract(body,'$.proofHash')) WHERE status IN ('pending','accepted');
    CREATE INDEX IF NOT EXISTS by_author ON docs(author,changed);
    CREATE INDEX IF NOT EXISTS by_peer ON docs(peer,changed);
    CREATE TABLE IF NOT EXISTS events(seq INTEGER PRIMARY KEY,doc TEXT REFERENCES docs,actor TEXT REFERENCES users,
      action TEXT,at INTEGER,digest TEXT,reason TEXT);
    CREATE TABLE IF NOT EXISTS journal(doc TEXT REFERENCES docs,uid TEXT REFERENCES users,other TEXT REFERENCES users,
      kind TEXT,amount INTEGER,at INTEGER,PRIMARY KEY(doc,uid));
    CREATE TABLE IF NOT EXISTS vault(uid TEXT REFERENCES users,scope TEXT,revision INTEGER,encrypted TEXT,PRIMARY KEY(uid,scope));
  `)
  const q=sql=>db.prepare(sql)
  function tx(fn){
    db.exec('BEGIN IMMEDIATE')
    try{const a=fn();db.exec('COMMIT');return a}catch(e){db.exec('ROLLBACK');throw e}
  }
  const pending=new Map(),rates=new Map(),streams=new Map()
  function limit(key,max,period){
    const now=Date.now()
    for(const [k,v] of rates)if(v.until<=now)rates.delete(k)
    const rate=rates.get(key)||{n:0,until:now+period}
    rates.set(key,rate);check(++rate.n<=max,'محاولات كثيرة، انتظر قليلًا',429)
  }
  function notify(...ids){
    for(const [r,s] of streams)if(ids.includes(s.id)&&s.expires>Date.now())r.write('data: refresh\n\n')
  }
  const cookie=dev?'oyo':'__Host-oyo'
  const who=(token)=>q('SELECT u.*,s.expires FROM sessions s JOIN users u ON u.id=s.uid WHERE token=? AND expires>?').get(token,Date.now())
  function submit(u,b){
    const {id,peer,kind,amount,method,reference='',note='',items=[],proof='',previous=''}=b
    check(typeof id==='string'&&/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(id)&&typeof peer==='string'&&peer!==u.id&&q('SELECT id FROM users WHERE id=?').get(peer))
    check(['pay','receive','sale','buy'].includes(kind)&&money(amount)&&Array.isArray(items))
    check(note===''||clean(note,300))
    const invoice=['sale','buy'].includes(kind)
    if(invoice){
      check(method==='credit'&&items.length>0&&items.length<=100&&reference===''&&!proof)
      let total=0
      for(const row of items){
        check(row&&Object.keys(row).length===3&&clean(row.name,100)&&money(row.qty)&&money(row.price)&&money(row.qty*row.price))
        total+=row.qty*row.price
      }
      check(total===amount,'إجمالي الأصناف لا يطابق الفاتورة')
    }else{
      check(!items.length&&['cash','jaib','bank','remittance'].includes(method))
      check(typeof reference==='string'&&(method==='cash'?reference==='':/^[A-Z0-9-]{5,60}$/.test(reference)),'راجع رقم الحوالة')
    }
    check(typeof proof==='string')
    const proofHash=proof?hash(image(proof)):null
    check(typeof previous==='string')
    const body=JSON.stringify({kind,amount,method,reference,note,items,proofHash,previous,currency:'YER'})
    check(body.length<=30000)
    const digest=hash(JSON.stringify([id,u.id,peer,body]))
    const existing=q('SELECT * FROM docs WHERE id=?').get(id)
    if(existing){check(existing.digest===digest,'تعارض مع عملية سابقة',409);return {id,status:existing.status}}
    if(previous){
      check(q("SELECT id FROM docs WHERE id=? AND author=? AND peer=? AND status IN ('edit','rejected','waiting')").get(previous,u.id,peer),'لا يمكن استبدال السند')
      check(!q("SELECT id FROM docs WHERE json_extract(body,'$.previous')=?").get(previous),'سبق إرسال التصحيح',409)
    }
    const ref=reference?method+':'+reference.replaceAll('-',''):null
    check(!ref||ref.length>method.length+5)
    if(ref)check(!q("SELECT id FROM docs WHERE ref=? AND status IN ('pending','accepted')").get(ref),'مرجع مستخدم',409)
    if(proofHash)check(!q("SELECT id FROM docs WHERE json_extract(body,'$.proofHash')=? AND status IN ('pending','accepted')").get(proofHash),'سبق استخدام هذا الإثبات',409)
    const now=Date.now()
    q("INSERT INTO docs VALUES(?,?,?,?,?,?,?,'pending','',?,?)").run(id,u.id,peer,body,digest,proof,ref,now,now)
    q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'sent',?,?,'')").run(id,u.id,now,digest)
    return {id,status:'pending'}
  }
  function decide(u,b){
    const d=q('SELECT * FROM docs WHERE id=? AND peer=?').get(b.id,u.id)
    check(d,'غير مصرح',403)
    const {action,reason=''}=b
    check(['accepted','rejected','edit','waiting'].includes(action)&&b.digest===d.digest)
    check(action==='accepted'?reason==='':clean(reason,200),'أدخل السبب')
    const doc=JSON.parse(d.body),now=Date.now()
    if(action==='accepted')check(b.confirm===true&&b.amount===doc.amount&&b.reference===doc.reference,'المبلغ أو المرجع لا يطابق المستند')
    if(d.status===action&&d.reason===reason)return d.author
    check(d.status==='pending','تمت مراجعة هذه النسخة',409)
    if(action==='accepted'){
      const inverse={pay:'receive',receive:'pay',sale:'buy',buy:'sale'}
      const add=q('INSERT INTO journal VALUES(?,?,?,?,?,?)')
      add.run(d.id,d.author,u.id,doc.kind,doc.amount,now)
      add.run(d.id,u.id,d.author,inverse[doc.kind],doc.amount,now)
    }
    q('UPDATE docs SET status=?,reason=?,changed=? WHERE id=?').run(action,reason,now,d.id)
    q('INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,?,?,?,?)').run(d.id,u.id,action,now,d.digest,reason)
    return d.author
  }
  // A short-lived, single-use capability for a single side of an approved document.
  // Never include it in URLs, logs, localStorage or the permanent journal.
  const grants=new Map()
  function issue(u,id,session){
    check(typeof id==='string')
    limit('grant'+u.id,30,60000)
    check(q('SELECT doc FROM journal WHERE doc=? AND uid=?').get(id,u.id),'لا يوجد مستند معتمد لهذا الحساب',403)
    const code=randomBytes(16).toString('hex'),now=Date.now()
    for(const [k,v] of grants)if(v.until<=now||(v.id===id&&v.uid===u.id))grants.delete(k)
    grants.set(hash(code),{id,uid:u.id,session,until:now+180000})
    return {code}
  }
  function redeem(code,session){
    check(typeof code==='string'&&/^[a-f0-9]{32}$/.test(code))
    const key=hash(code),g=grants.get(key)
    check(g&&g.until>Date.now()&&who(g.session)?.id===g.uid,'رمز منتهي أو غير صالح',403)
    if(session)check(session.id===g.uid,'تغيّر الحساب',403)
    grants.delete(key)
    const r=q(`SELECT j.kind,j.amount,j.at,o.phone AS owner,o.kind AS scope,p.phone AS peer,p.name,d.body
      FROM journal j JOIN docs d ON d.id=j.doc JOIN users o ON j.uid=o.id JOIN users p ON j.other=p.id
      WHERE j.doc=? AND j.uid=? AND d.status='accepted'`).get(g.id,g.uid)
    check(r,'غير معتمد',403)
    const b=JSON.parse(r.body)
    check(b.amount===r.amount&&b.currency==='YER')
    const fields=['OYO1',g.uid,g.id,r.owner,r.scope,r.peer,r.name,r.kind,r.amount,b.currency,r.at,b.method,b.reference,b.items.length]
    for(const item of b.items)fields.push(item.name,item.qty,item.price)
    return fields.join('\t')
  }
  const server=createServer(async(req,res)=>{
    res.setHeader('Cache-Control','no-store')
    res.setHeader('X-Content-Type-Options','nosniff')
    res.setHeader('X-Frame-Options','DENY')
    res.setHeader('Content-Type','application/json; charset=utf-8')
    try{
      const route=req.url
      if(req.method==='GET'&&route==='/connect/ready'){res.setHeader('X-Oyo-Connect','1');return res.end('{}')}
      if(req.method==='GET'&&['/connect/','/connect/connect.js','/connect/statement.mjs'].includes(route)){
        const js=route.endsWith('.js')||route.endsWith('.mjs')
        res.setHeader('Content-Type',js?'text/javascript':'text/html; charset=utf-8')
        res.setHeader('Content-Security-Policy',"default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
        return res.end(readFileSync(new URL(js?route.slice('/connect/'.length):'index.html',import.meta.url)))
      }
      const token=hash((req.headers.cookie||'').split('; ').find(v=>v.startsWith(cookie+'='))?.slice(cookie.length+1)||'')
      const u=who(token)
      if(route==='/connect/events'&&req.method==='GET'){
        check(u,'سجّل الدخول',401)
        check([...streams.values()].filter(s=>s.id===u.id).length<10,'اتصالات كثيرة',429)
        res.writeHead(200,{'Content-Type':'text/event-stream','X-Accel-Buffering':'no'})
        streams.set(res,{...u,token});res.write('data: refresh\n\n')
        const timer=setInterval(()=>{
          if(who(token))res.write(': ping\n\n')
          else res.end('event: expired\ndata: logout\n\n')
        },15000)
        res.on('close',()=>{clearInterval(timer);streams.delete(res)})
        return
      }
      if(route==='/connect/redeem'&&req.method==='POST'){
        check(req.headers['content-type']==='text/plain'&&(!req.headers.origin||req.headers.origin===origin),'غير مصرح',403)
        let code=''
        for await(const chunk of req){code+=chunk.toString();check(code.length<=32)}
        if(req.headers.origin)check(u&&who(token),'سجّل الدخول',401)
        const record=redeem(code,u)
        res.setHeader('Content-Type','text/plain; charset=utf-8')
        return res.end(record)
      }
      check(route==='/connect/api'&&req.method==='POST'&&req.headers.origin===origin&&req.headers['content-type']==='application/json','طلب غير مصرح',403)
      const chunks=[];let size=0
      for await(const c of req){size+=c.length;check(size<=(u?17000000:2048));chunks.push(c)}
      let b
      try{b=JSON.parse(Buffer.concat(chunks).toString())}catch{check(false)}
      check(b&&typeof b.op==='string')
      const ok=v=>res.end(JSON.stringify(v))
      if(b.op==='start'||b.op==='verify'){
        check(phone(b.phone),'أدخل الرقم بمفتاح الدولة')
        const n=b.phone,now=Date.now()
        limit('auth',100,60000)
        if(b.op==='start'){
          limit('send'+n,1,60000);limit('day'+n,6,86400000)
          for(const [key,x] of pending)if(x.until<=now)pending.delete(key)
          const code=String(randomInt(100000,1000000))
          await deliver(n,code)
          pending.set(n,{code,until:Date.now()+300000,tries:0})
          return ok({sent:true})
        }
        const x=pending.get(n)
        check(x&&x.until>now&&++x.tries<=5&&x.code===b.code,'رمز غير صحيح أو منتهي',401)
        pending.delete(n)
        let user=q('SELECT id FROM users WHERE phone=?').get(n)
        if(!user){
          check(clean(b.name,70)&&['personal','shop','supplier'].includes(b.kind))
          user={id:randomUUID()}
          q('INSERT INTO users VALUES(?,?,?,?)').run(user.id,n,b.name.trim(),b.kind)
        }
        const key=randomBytes(32).toString('hex')
        q('DELETE FROM sessions WHERE expires<=? OR token=?').run(now,token)
        q('INSERT INTO sessions VALUES(?,?,?)').run(hash(key),user.id,now+43200000)
        res.setHeader('Set-Cookie',cookie+'='+key+'; Path=/; HttpOnly; SameSite=Strict; Max-Age=43200'+(dev?'':'; Secure'))
        return ok({id:user.id})
      }
      check(u&&who(token),'سجّل الدخول',401)
      if(b.op==='logout'){
        q('DELETE FROM sessions WHERE token=?').run(token)
        for(const [client,session] of streams)if(session.token===token)client.end('event: expired\ndata: logout\n\n')
        res.setHeader('Set-Cookie',cookie+'=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0'+(dev?'':'; Secure'))
        return ok({})
      }
      check(b.uid===u.id||b.op==='me','تغير الحساب، أعد فتح الصفحة',403)
      if(b.op==='me'){
        q('INSERT OR IGNORE INTO secrets VALUES(?,?)').run(u.id,randomBytes(32).toString('base64'))
        return ok({...u,key:q('SELECT k FROM secrets WHERE uid=?').get(u.id).k})
      }
      if(b.op==='lookup'){
        limit('find'+u.id,20,60000);check(phone(b.phone))
        const peer=q('SELECT id,name,kind FROM users WHERE phone=? AND id<>?').get(b.phone,u.id)
        check(peer,'لا يوجد حساب مطابق',404);return ok(peer)
      }
      if(b.op==='issue')return ok(issue(u,b.id,token))
      if(b.op==='scan'){limit('ocr'+u.id,6,60000);const v=await scan(b.proof);if(b.crop)v.amount=(await scan(b.crop,true)).amount||v.amount;return ok(v)}
      if(b.op==='send'){limit('sendDoc'+u.id,50,60000);const v=tx(()=>submit(u,b));notify(u.id,b.peer);return ok(v)}
      if(b.op==='cancel'){
        const peer=tx(()=>{
          const d=q('SELECT * FROM docs WHERE id=? AND author=?').get(b.id,u.id)
          check(d,'غير مصرح',403)
          check(d.digest===b.digest,'النسخة غير مطابقة',409)
          check(clean(b.reason,200),'أدخل سبب الإلغاء')
          if(d.status==='cancelled'&&d.reason===b.reason)return d.peer
          check(d.status==='pending','لم يعد السند قيد الانتظار',409)
          const now=Date.now()
          q("UPDATE docs SET status='cancelled',reason=?,changed=? WHERE id=?").run(b.reason,now,d.id)
          q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'cancelled',?,?,?)").run(d.id,u.id,now,d.digest,b.reason)
          return d.peer
        })
        notify(u.id,peer);return ok({})
      }
      if(b.op==='decide'){const author=tx(()=>decide(u,b));notify(author,u.id);return ok({})}
      if(b.op==='list'){
        const rows=q('SELECT d.id,author,peer,body,digest,status,reason,created,changed,u.name,u.phone FROM docs d JOIN users u ON u.id=CASE WHEN author=? THEN peer ELSE author END WHERE author=? OR peer=? ORDER BY changed DESC,d.id').all(u.id,u.id,u.id)
        return ok(rows.map(r=>({...r,body:JSON.parse(r.body)})))
      }
      if(b.op==='proof'){
        const row=q('SELECT proof FROM docs WHERE id=? AND (peer=? OR author=?)').get(b.id,u.id,u.id)
        check(row,'غير مصرح',403);return ok(row)
      }
      if(b.op==='history'){
        const row=q('SELECT id FROM docs WHERE id=? AND (peer=? OR author=?)').get(b.id,u.id,u.id)
        check(row,'غير مصرح',403)
        return ok(q('SELECT actor,action,at,digest,reason FROM events WHERE doc=? ORDER BY seq').all(row.id))
      }
      if(b.op==='statement')return ok(q('SELECT * FROM journal WHERE uid=? AND other=? ORDER BY at,doc').all(u.id,b.peer))
      if(['download','upload'].includes(b.op)){
        check(['personal','business'].includes(b.scope))
        const get=()=>q('SELECT revision,encrypted FROM vault WHERE uid=? AND scope=?').get(u.id,b.scope)||{revision:0}
        if(b.op==='download')return ok(get())
        check(typeof b.encrypted==='string'&&/^OYO-ENC-1:[a-f0-9]{32}:[a-f0-9]{24}:[a-f0-9]{32,}$/.test(b.encrypted))
        const revision=tx(()=>{
          const current=get()
          check(current.revision===b.revision,'توجد نسخة أحدث، نزّلها أولاً',409)
          q('INSERT OR REPLACE INTO vault VALUES(?,?,?,?)').run(u.id,b.scope,b.revision+1,b.encrypted)
          return b.revision+1
        })
        return ok({revision})
      }
      check(false)
    }catch(e){res.statusCode=e.status||500;res.end(JSON.stringify({error:e.status?e.message:'تعذر إكمال الطلب'}))}
  })
  server.on('close',()=>db.close())
  return server
}

if(import.meta.main){
  process.umask(0o077)
  const {OYO_DB:path,OYO_ORIGIN:origin,OYO_SMS_URL:url,OYO_SMS_TOKEN:key,PORT}=process.env
  if(!path||!key||new URL(url).protocol!=='https:'||new URL(origin).protocol!=='https:')throw Error('Configure HTTPS, private DB and SMS gateway')
  service({path,origin,deliver:async(phone,code)=>{
    const response=await fetch(url,{method:'POST',headers:{Authorization:'Bearer '+key,'Content-Type':'application/json'},
      body:JSON.stringify({phone,code}),redirect:'error',signal:AbortSignal.timeout(10000)})
    check(response.ok,'تعذر إرسال رمز الهاتف',503)
  }}).listen(Number(PORT||8787),'127.0.0.1')
}
