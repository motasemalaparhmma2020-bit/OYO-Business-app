import {Buffer} from 'node:buffer'
import {firebaseCerts, verifyFirebaseIdToken} from './firebase-auth.mjs'
import {getVapid} from './webpush.mjs'
import {randomBytes,createHash,randomUUID} from 'node:crypto'
import {initSubscriptionTables, seedPlans, subPlans, subSubmit, subStatus, adminLogin, adminRequests, adminDecide, adminSubscriptions, adminPlans, adminDiscounts, adminPayments, adminReports, adminProof, adminPlanUpsert, adminPlanDelete, adminDiscountUpsert, adminDiscountDelete, adminSubscriptionEdit, adminRequestDelete} from './subscriptions.mjs'
import {initSupportTables, supportTickets, supportOpen, supportMessages, supportSend, adminTickets, adminSupportMessages, adminSupportReply, adminSupportClose} from './support.mjs'
import {initAdminTables, adminOs, requireAdmin} from './admin-os.mjs'
const hash=x=>createHash('sha256').update(x).digest('hex')
export function check(ok,message='بيانات غير صالحة',status=400){
  if(!ok) throw Object.assign(new Error(message),{status})
}
// Prototype identity: Yemen country code plus exactly nine digits. Phone ownership
// is intentionally not verified until the product concept is validated.
const phone=x=>typeof x==='string' && /^\+9677\d{8}$/.test(x)
const clean=(s,max)=>typeof s==='string'&&s.trim()&&s.length<=max&&!/[\u0000-\u001f\u202a-\u202e\u2066-\u2069]/.test(s)
const money=x=>Number.isSafeInteger(x)&&x>0&&x<=1e12
export function image(data){
  check(typeof data==='string'&&data.length<=2800000&&/^data:image\/jpeg;base64,[a-zA-Z0-9+/]+=*$/.test(data))
  const b=Buffer.from(data.split(',')[1],'base64')
  check(b.length>10&&b.readUInt16BE()===65496)
  return b
}
// Google identity is independent of Drive permissions. Only an authenticated,
 // previously trusted OYO session can attach a Google subject to an existing user.
export async function verifyGoogleIdentity(idToken,audience,nonce,fetchKeys=fetch){
  check(typeof idToken==='string'&&idToken.length<=10000&&typeof audience==='string'&&audience.endsWith('.apps.googleusercontent.com'),'Google غير مهيأ',503)
  const parts=idToken.split('.')
  check(parts.length===3&&parts.every(p=>/^[A-Za-z0-9_-]+$/.test(p)),'رمز Google غير صالح',401)
  let header,claims
  try{header=JSON.parse(Buffer.from(parts[0],'base64url').toString());claims=JSON.parse(Buffer.from(parts[1],'base64url').toString())}catch{check(false,'رمز Google غير صالح',401)}
  check(header?.alg==='RS256'&&typeof header.kid==='string'&&claims?.aud===audience&&['accounts.google.com','https://accounts.google.com'].includes(claims.iss)&&typeof claims.sub==='string'&&claims.sub.length>0&&claims.sub.length<=255&&Number.isSafeInteger(claims.exp)&&claims.exp>Date.now()/1000&&claims.nonce===nonce,'رمز Google غير صالح أو منتهي',401)
  let result
  try{ result=await fetchKeys('https://www.googleapis.com/oauth2/v3/certs',{redirect:'error'}) }
  catch{ check(false,'تعذر الاتصال بخدمة Google. تحقق من الشبكة ثم أعد المحاولة',503) }
  check(result.ok,'تعذر الاتصال بخدمة Google',503)
  let jwks
  try{ jwks=await result.json() }catch{ check(false,'تعذر قراءة مفاتيح Google. أعد المحاولة بعد قليل',503) }
  const jwk=jwks.keys?.find(k=>k.kid===header.kid&&k.kty==='RSA'&&k.alg==='RS256')
  check(jwk,'مفتاح Google غير معروف',401)
  const key=await crypto.subtle.importKey('jwk',jwk,{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['verify'])
  check(await crypto.subtle.verify('RSASSA-PKCS1-v1_5',key,Buffer.from(parts[2],'base64url'),Buffer.from(parts[0]+'.'+parts[1])),'توقيع Google غير صالح',401)
  return claims.sub
}
export function handler({db,origin,scan,asset,edge=false,wake,listen,driveClient='',push,legacyEnrollment=false,ai=null,firebaseProject='',firebaseCertsMap=null}){
  const dev=/^http:\/\/127\.0\.0\.1(:\d+)?$/.test(origin)
  check(dev||new URL(origin).protocol==='https:')

  db.exec(`


    CREATE TABLE IF NOT EXISTS parts(k TEXT,n INTEGER,v TEXT,PRIMARY KEY(k,n));
    -- OYO-SYNC-01: favourite counterparties keyed by phone, no financial data stored
    CREATE TABLE IF NOT EXISTS favourites(uid TEXT REFERENCES users,phone TEXT,label TEXT,name TEXT,kind TEXT,created INTEGER,PRIMARY KEY(uid,phone));
    -- OYO-NOTICE-01: in-app voucher notices relayed between two devices by phone, decided by the receiver
    CREATE TABLE IF NOT EXISTS otp(k TEXT PRIMARY KEY,digest TEXT,untilms INTEGER,tries INTEGER);
    CREATE TABLE IF NOT EXISTS throttle(k TEXT PRIMARY KEY,n INTEGER,untilms INTEGER);
    CREATE TABLE IF NOT EXISTS grants(k TEXT PRIMARY KEY,doc TEXT,uid TEXT,session TEXT,untilms INTEGER);
    CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY,phone TEXT UNIQUE,name TEXT,kind TEXT);
    CREATE TABLE IF NOT EXISTS account_books(uid TEXT NOT NULL REFERENCES users,scope TEXT NOT NULL CHECK(scope IN ('personal','business')),PRIMARY KEY(uid,scope));
    CREATE TABLE IF NOT EXISTS account_branches(uid TEXT NOT NULL REFERENCES users,scope TEXT NOT NULL,label TEXT NOT NULL,PRIMARY KEY(uid,scope));
    INSERT OR IGNORE INTO account_books SELECT id,CASE WHEN kind='personal' THEN 'personal' ELSE 'business' END FROM users;
    CREATE TABLE IF NOT EXISTS members(owner TEXT REFERENCES users,staff TEXT REFERENCES users,role TEXT,PRIMARY KEY(owner,staff));
    CREATE TABLE IF NOT EXISTS staff_logins(username TEXT PRIMARY KEY,staff TEXT NOT NULL,owner TEXT NOT NULL,phone TEXT NOT NULL,salt TEXT NOT NULL,hash TEXT NOT NULL,created INTEGER,changed INTEGER);
    CREATE TABLE IF NOT EXISTS staff_sales(id TEXT PRIMARY KEY,owner TEXT,staff TEXT,amount INTEGER,items TEXT,at INTEGER,
      status TEXT DEFAULT 'pending',invoice TEXT,decided INTEGER);
    CREATE TABLE IF NOT EXISTS teamlog(seq INTEGER PRIMARY KEY,owner TEXT,actor TEXT,target TEXT,operation TEXT,at INTEGER);
    CREATE TABLE IF NOT EXISTS used_passes(session TEXT PRIMARY KEY,expires INTEGER);
    CREATE TABLE IF NOT EXISTS passes(k TEXT PRIMARY KEY,owner TEXT,actor TEXT,session TEXT,expires INTEGER,active INTEGER);
    CREATE TABLE IF NOT EXISTS devices(k TEXT PRIMARY KEY,uid TEXT,session TEXT,scope TEXT,expires INTEGER);
    CREATE TABLE IF NOT EXISTS ledgers(uid TEXT,scope TEXT,rev INTEGER,PRIMARY KEY(uid,scope));
    CREATE TABLE IF NOT EXISTS secrets(uid TEXT PRIMARY KEY REFERENCES users,k TEXT);
    CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY,uid TEXT REFERENCES users,expires INTEGER);
    CREATE TABLE IF NOT EXISTS otp_codes(phone TEXT PRIMARY KEY,code TEXT,expires INTEGER,created INTEGER);
    CREATE TABLE IF NOT EXISTS google_identities(sub TEXT PRIMARY KEY,uid TEXT UNIQUE NOT NULL REFERENCES users);
    CREATE TABLE IF NOT EXISTS google_challenges(k TEXT PRIMARY KEY,session TEXT NOT NULL,uid TEXT NOT NULL,expires INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS phone_devices(k TEXT PRIMARY KEY,uid TEXT REFERENCES users,created INTEGER);
    CREATE TABLE IF NOT EXISTS push_devices(registration TEXT PRIMARY KEY,uid TEXT REFERENCES users,session TEXT,installation TEXT,changed INTEGER);
    CREATE UNIQUE INDEX IF NOT EXISTS push_installation ON push_devices(installation);
    CREATE TABLE IF NOT EXISTS push_outbox(event TEXT,registration TEXT,uid TEXT,attempts INTEGER DEFAULT 0,created INTEGER,PRIMARY KEY(event,registration));
    CREATE TABLE IF NOT EXISTS push_diagnostics(id TEXT PRIMARY KEY,uid TEXT NOT NULL,session TEXT NOT NULL,created INTEGER NOT NULL,submitted INTEGER DEFAULT 0,received INTEGER DEFAULT 0,displayed INTEGER DEFAULT 0);
    CREATE TABLE IF NOT EXISTS push_events(event TEXT,uid TEXT,created INTEGER,PRIMARY KEY(event,uid));
    CREATE TABLE IF NOT EXISTS webpush_keys(id INTEGER PRIMARY KEY CHECK(id=1),pub TEXT NOT NULL,priv TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS docs(id TEXT PRIMARY KEY,author TEXT REFERENCES users,peer TEXT REFERENCES users,
      body TEXT,digest TEXT,proof TEXT,ref TEXT,status TEXT,reason TEXT,created INTEGER,changed INTEGER);
    CREATE UNIQUE INDEX IF NOT EXISTS live_ref ON docs(ref) WHERE status IN ('pending','accepted');
    CREATE UNIQUE INDEX IF NOT EXISTS live_proof ON docs(json_extract(body,'$.proofHash')) WHERE status IN ('pending','accepted');
    CREATE UNIQUE INDEX IF NOT EXISTS one_reversal ON docs(json_extract(body,'$.reversal')) WHERE status IN ('pending','accepted');
    CREATE INDEX IF NOT EXISTS by_author ON docs(author,changed);
    CREATE INDEX IF NOT EXISTS by_peer ON docs(peer,changed);
    -- OYO-PENDING-01: a document addressed to a phone with no OYO account yet.
    -- Held by phone until that person signs up, then claimed into docs for them.
    CREATE TABLE IF NOT EXISTS pending_docs(id TEXT PRIMARY KEY,author TEXT REFERENCES users,to_phone TEXT,
      body TEXT,digest TEXT,ref TEXT,created INTEGER,changed INTEGER,status TEXT DEFAULT 'held');
    CREATE INDEX IF NOT EXISTS pending_by_phone ON pending_docs(to_phone,status);
    CREATE TABLE IF NOT EXISTS events(seq INTEGER PRIMARY KEY,doc TEXT REFERENCES docs,actor TEXT REFERENCES users,
      action TEXT,at INTEGER,digest TEXT,reason TEXT);
    CREATE TABLE IF NOT EXISTS journal(doc TEXT REFERENCES docs,uid TEXT REFERENCES users,other TEXT REFERENCES users,
      kind TEXT,amount INTEGER,at INTEGER,PRIMARY KEY(doc,uid));
    CREATE TABLE IF NOT EXISTS snapshot_heads(uid TEXT NOT NULL REFERENCES users,scope TEXT NOT NULL,rev INTEGER NOT NULL,PRIMARY KEY(uid,scope));
    CREATE TABLE IF NOT EXISTS vault(uid TEXT REFERENCES users,scope TEXT,revision INTEGER,encrypted TEXT,PRIMARY KEY(uid,scope));
    CREATE TABLE IF NOT EXISTS store_catalogs(owner TEXT PRIMARY KEY REFERENCES users,revision INTEGER,body TEXT,changed INTEGER);
    CREATE TABLE IF NOT EXISTS store_orders(seq INTEGER PRIMARY KEY,id TEXT UNIQUE,owner TEXT REFERENCES users,
      customer_phone TEXT,customer_name TEXT,note TEXT,items TEXT,created INTEGER);
    CREATE INDEX IF NOT EXISTS store_orders_owner ON store_orders(owner,seq);
    CREATE TABLE IF NOT EXISTS store_order_status(id TEXT PRIMARY KEY REFERENCES store_orders(id),status TEXT,changed INTEGER);
    CREATE TABLE IF NOT EXISTS store_order_events(seq INTEGER PRIMARY KEY,order_id TEXT REFERENCES store_orders(id),status TEXT,changed INTEGER);
    CREATE UNIQUE INDEX IF NOT EXISTS store_event_once ON store_order_events(order_id,status);
    INSERT OR IGNORE INTO store_order_events(order_id,status,changed)
      SELECT o.id,COALESCE(s.status,'pending'),COALESCE(s.changed,o.created) FROM store_orders o
      LEFT JOIN store_order_status s ON s.id=o.id;
  `)
  // OYO-SYNC-02: notices are retired. Existing rows are archived first (nothing is lost); the table is never recreated.
  try{
    if(db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='notices'").get()){
      db.exec("CREATE TABLE IF NOT EXISTS notices_archive AS SELECT * FROM notices; DROP TABLE notices;")
    }
  }catch{}
  initSubscriptionTables(db)
  seedPlans(db)
  initSupportTables(db)
  initAdminTables(db)
  // ADM-00: no shared default secret. OYO_ADMIN_SECRET must be configured as a Worker secret.
  const adminSecret=process.env.OYO_ADMIN_SECRET||''
  const q=sql=>db.prepare(sql)
  const tx=fn=>db.atomic(fn)
  const defaultScope=u=>u.kind==='personal'?'personal':'business'
  // OYO-ONBOARD-01: subscriber shop profile (public directory data), idempotent migration.
  {const have=new Set(q('PRAGMA table_info(users)').all().map(c=>c.name))
   for(const c of ['activity','activity_type','shop_name','owner_name','shop_phone','country','governorate','district','azla','area','market','phone_verified','address'])
     if(!have.has(c))q('ALTER TABLE users ADD COLUMN '+c+' TEXT').run()}
  // OYO-STAFF-02: owner approval state for cashier sales (additive, idempotent).
  {const have=new Set(q('PRAGMA table_info(staff_sales)').all().map(r=>r.name))
   if(!have.has('status'))q("ALTER TABLE staff_sales ADD COLUMN status TEXT DEFAULT 'pending'").run()
   if(!have.has('invoice'))q('ALTER TABLE staff_sales ADD COLUMN invoice TEXT').run()
   if(!have.has('decided'))q('ALTER TABLE staff_sales ADD COLUMN decided INTEGER').run()}
  const scopes=uid=>q('SELECT scope FROM account_books WHERE uid=? ORDER BY scope').all(uid).map(r=>r.scope)
  const hasBook=(uid,scope)=>['personal','business'].includes(scope)&&!!q('SELECT 1 FROM account_books WHERE uid=? AND scope=?').get(uid,scope)
  const ownScope=(u,scope)=>{const selected=scope||defaultScope(u);check(hasBook(u.id,selected),'الدفتر غير مفعّل لهذا الحساب',403);return selected}
  // Subscriber shop profile: the public data every other subscriber sees when searching this phone.
  async function hashSecret(password,salt){
    const key=await crypto.subtle.importKey('raw',new TextEncoder().encode(password),'PBKDF2',false,['deriveBits'])
    const bits=new Uint8Array(await crypto.subtle.deriveBits({name:'PBKDF2',salt,iterations:120000,hash:'SHA-256'},key,256))
    return Buffer.from(bits).toString('base64')
  }
  function saveProfile(uid,raw){
    const p=raw&&typeof raw==='object'?raw:{}
    const text=(k,msg,max)=>{const v=p[k];check(clean(v,max),msg);return v.trim()}
    const activity=text('activity','أدخل اسم النشاط التجاري',80)
    const activityType=['wholesale','retail','both'].includes(p.activityType)?p.activityType:''
    check(activityType,'اختر نوع النشاط (جملة أو تجزئة أو كلاهما)')
    const shopName=text('shopName','أدخل اسم المحل',80)
    const ownerName=text('ownerName','أدخل اسم المالك',70)
    const shopPhone=typeof p.shopPhone==='string'?p.shopPhone.trim():''
    check(phone(shopPhone),'أدخل رقم المحل بصيغة +9677XXXXXXXX')
    const governorate=text('governorate','اختر المحافظة',40)
    const district=text('district','اختر المديرية',60)
    const azla=text('azla','اختر العزلة',60)
    const area=text('area','أدخل المنطقة',80)
    const market=text('market','أدخل السوق',80)
    q('UPDATE users SET activity=?,activity_type=?,shop_name=?,owner_name=?,shop_phone=?,country=?,governorate=?,district=?,azla=?,area=?,market=? WHERE id=?')
      .run(activity,activityType,shopName,ownerName,shopPhone,'YE',governorate,district,azla,area,market,uid)
    return {activity,activityType,shopName,ownerName,shopPhone,country:'YE',governorate,district,azla,area,market}
  }

  // Legacy documents keep their original account type. New documents pin both sides.
  const docScopeSQL="CASE WHEN d.author=j.uid THEN COALESCE(json_extract(d.body,'$.authorScope'),CASE WHEN o.kind='personal' THEN 'personal' ELSE 'business' END) ELSE COALESCE(json_extract(d.body,'$.peerScope'),CASE WHEN o.kind='personal' THEN 'personal' ELSE 'business' END) END"
  const listScopeSQL="CASE WHEN d.author=? THEN COALESCE(json_extract(d.body,'$.authorScope'),?) ELSE COALESCE(json_extract(d.body,'$.peerScope'),?) END"
  // Split ASCII envelopes below the SQLite row limit of the edge runtime.
  function put(k,value){
    q('DELETE FROM parts WHERE k=?').run(k)
    for(let i=0;i<value.length;i+=400000)q('INSERT INTO parts VALUES(?,?,?)').run(k,i,value.slice(i,i+400000))
  }
  const read=k=>q('SELECT v FROM parts WHERE k=? ORDER BY n').all(k).map(x=>x.v).join('')
  const streams=new Map()
  function limit(key,max,period){
    const now=Date.now(),k=hash(key)
    q('DELETE FROM throttle WHERE untilms<=?').run(now)
    const {n}=q('INSERT INTO throttle VALUES(?,1,?) ON CONFLICT(k) DO UPDATE SET n=n+1 RETURNING n').get(k,now+period)
    check(n<=max,'محاولات كثيرة، انتظر قليلًا',429)
  }
  function pushEvent(event,uid){
    if(!push)return
    if(!q('INSERT OR IGNORE INTO push_events VALUES(?,?,?) RETURNING event').get(event,uid,Date.now()))return
    q('INSERT OR IGNORE INTO push_outbox(event,registration,uid,created) SELECT ?,p.registration,p.uid,? FROM push_devices p JOIN sessions s ON p.session=s.token WHERE p.uid=? AND s.uid=p.uid AND s.expires>?').run(event,Date.now(),uid,Date.now())
    push()
  }
  function notify(...ids){
    wake?.(ids,who)
    for(const [r,s] of streams)if(ids.includes(s.id)&&s.expires>Date.now())r.write('data: refresh\n\n')
  }
  const cookie=dev?'oyo':'__Host-oyo'
  const deviceCookie=dev?'oyo-device':'__Host-oyo-device'
  const who=(token)=>q('SELECT u.*,s.expires FROM sessions s JOIN users u ON u.id=s.uid WHERE token=? AND expires>?').get(token,Date.now())
  function catalog(body){
    check(typeof body==='string'&&body.length<=500000)
    const lines=body.split('\n')
    check(lines.shift()==='SC1'&&lines.length<=500)
    const products=[],ids=new Set()
    for(const line of lines){
      if(!line)continue
      const f=line.split('\t')
      check((f.length===7||f.length===8)&&f[0]==='P'&&/^[A-Za-z0-9._-]{1,100}$/.test(f[1])&&!ids.has(f[1]))
      check(clean(f[2],160)&&(f[3]===''||clean(f[3],1000))&&clean(f[4],100))
      const price=Number(f[5]),stock=Number(f[6])
      check(money(price)&&Number.isSafeInteger(stock)&&stock>=0&&stock<=1e9)
      const image=f[7]||''
      check(image===''||(image.length<=1000&&/^https:\/\//.test(image)))
      ids.add(f[1]);products.push({id:f[1],name:f[2],description:f[3],category:f[4],price,stock,image})
    }
    return products
  }
  function publicStore(b,ip){
    check(b&&typeof b.op==='string')
    if(edge)limit('store-ip:'+ip,80,60000)
    if(b.op==='directory'){
      // OYO-SHOP-DIR-01: public list of published shops so a buyer can find a shop without knowing its phone.
      check(b.q===undefined||(typeof b.q==='string'&&b.q.length<=60))
      if(edge)limit('store-dir:'+ip,30,60000)
      const term=(b.q||'').trim(),like='%'+term.replace(/[%_\\]/g,'')+'%'
      const rows=q(`SELECT u.name,u.phone,u.shop_name,u.activity,u.governorate,u.market,c.body
        FROM store_catalogs c JOIN users u ON u.id=c.owner
        WHERE (?='' OR u.shop_name LIKE ? OR u.name LIKE ? OR u.activity LIKE ? OR u.governorate LIKE ? OR u.market LIKE ?)
        ORDER BY c.changed DESC LIMIT 60`).all(term,like,like,like,like,like)
      const stores=[]
      for(const r of rows){
        const products=catalog(r.body).length
        if(!products)continue
        stores.push({name:r.shop_name||r.name,phone:r.phone.slice(-9),activity:r.activity||'',governorate:r.governorate||'',
          market:r.market||'',products})
      }
      return {stores}
    }
    if(b.op==='catalog'){
      check(phone(b.phone))
      const row=q('SELECT c.revision,c.body,u.name,u.phone FROM store_catalogs c JOIN users u ON u.id=c.owner WHERE u.phone=?').get(b.phone)
      check(row,'المتجر غير متاح',404)
      return {name:row.name,phone:row.phone,revision:row.revision,products:catalog(row.body)}
    }
    if(b.op==='track'){
      check(typeof b.id==='string'&&phone(b.customerPhone))
      const row=q(`SELECT o.id,o.created,COALESCE(t.changed,o.created) AS changed,s.name,COALESCE(t.status,'pending') AS status
        FROM store_orders o JOIN users s ON s.id=o.owner LEFT JOIN store_order_status t ON t.id=o.id
        WHERE o.id=? AND o.customer_phone=?`).get(b.id,b.customerPhone)
      check(row,'الطلب غير موجود',404);return row
    }
    if(b.op==='cancel'){
      check(typeof b.id==='string'&&phone(b.customerPhone))
      const row=q(`SELECT o.owner,COALESCE(t.status,'pending') AS status FROM store_orders o
        LEFT JOIN store_order_status t ON t.id=o.id WHERE o.id=? AND o.customer_phone=?`).get(b.id,b.customerPhone)
      check(row,'الطلب غير موجود',404)
      if(row.status==='cancelled')return {id:b.id,status:'cancelled'}
      check(row.status==='pending','بدأ المتجر معالجة الطلب؛ تواصل معه للإلغاء',409)
      q("INSERT OR REPLACE INTO store_order_status VALUES(?,'cancelled',?)").run(b.id,Date.now())
      q("INSERT OR IGNORE INTO store_order_events(order_id,status,changed) VALUES(?,'cancelled',?)").run(b.id,Date.now())
      notify(row.owner);return {id:b.id,status:'cancelled'}
    }
    check(b.op==='order'&&phone(b.storePhone)&&phone(b.customerPhone)&&clean(b.customerName,160))
    check(typeof b.id==='string'&&/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(b.id))
    check(b.note===''||clean(b.note,500))
    check(Array.isArray(b.items)&&b.items.length>0&&b.items.length<=100)
    const row=q('SELECT c.owner,c.body FROM store_catalogs c JOIN users u ON u.id=c.owner WHERE u.phone=?').get(b.storePhone)
    check(row,'المتجر غير متاح',404)
    const byId=new Map(catalog(row.body).map(p=>[p.id,p]))
    const seen=new Set(),items=[]
    for(const item of b.items){
      check(item&&Object.keys(item).every(k=>['id','quantity'].includes(k))&&
        /^[A-Za-z0-9._-]{1,100}$/.test(item.id)&&!seen.has(item.id))
      const product=byId.get(item.id),quantity=item.quantity
      check(product&&Number.isSafeInteger(quantity)&&quantity>0&&quantity<=999&&quantity<=product.stock)
      seen.add(item.id);items.push([item.id,quantity,product.price].join(':'))
    }
    const packed=items.join(','),existing=q('SELECT owner,customer_phone,customer_name,note,items FROM store_orders WHERE id=?').get(b.id)
    if(existing){
      check(existing.owner===row.owner&&existing.customer_phone===b.customerPhone&&
        existing.customer_name===b.customerName.trim()&&existing.note===(b.note||'').trim()&&existing.items===packed,
        'تعارض مع طلب سابق',409)
      return {id:b.id,status:'pending'}
    }
    limit('store-order:'+b.customerPhone,8,60000)
    q('INSERT INTO store_orders(id,owner,customer_phone,customer_name,note,items,created) VALUES(?,?,?,?,?,?,?)')
      .run(b.id,row.owner,b.customerPhone,b.customerName.trim(),(b.note||'').trim(),packed,Date.now())
    q("INSERT INTO store_order_status VALUES(?,'pending',?)").run(b.id,Date.now())
    q("INSERT INTO store_order_events(order_id,status,changed) VALUES(?,'pending',?)").run(b.id,Date.now())
    notify(row.owner)
    return {id:b.id,status:'pending'}
  }
  function submit(u,b){
    const {id,peer,kind,amount,method,reference='',note='',items=[],proof='',previous=''}=b
    check(typeof id==='string'&&/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(id)&&typeof peer==='string'&&peer!==u.id&&q('SELECT id FROM users WHERE id=?').get(peer))
    check(['pay','receive','sale','buy'].includes(kind)&&money(amount)&&Array.isArray(items))
    check(note===''||clean(note,300))
    const sender=q('SELECT kind FROM users WHERE id=?').get(u.id)
    const receiver=q('SELECT kind FROM users WHERE id=?').get(peer)
    const authorScope=ownScope({id:u.id,kind:sender.kind},b.authorScope)
    const peerScope=ownScope({id:peer,kind:receiver.kind},b.peerScope)
    const invoice=['sale','buy'].includes(kind)
    if(invoice){
      check(method==='credit'&&items.length>0&&items.length<=100&&reference==='')
      let total=0
      for(const row of items){
        check(row&&Object.keys(row).every(k=>['name','qty','price','free','discount'].includes(k))&&clean(row.name,100)&&money(row.qty)&&money(row.price)&&money(row.qty*row.price))
        const {free=0,discount=0}=row
        check((free===0||money(free))&&(discount===0||money(discount))&&discount<row.price*row.qty&&row.qty+free<=1e9,'راجع الخصم والكمية المجانية')
        total+=row.qty*row.price-discount
      }
      check(total===amount,'إجمالي الأصناف لا يطابق الفاتورة')
    }else{
      check(!items.length&&['cash','jaib','bank','remittance'].includes(method))
      check(typeof reference==='string'&&(method==='cash'?reference==='':/^[A-Z0-9-]{5,60}$/.test(reference)),'راجع رقم الحوالة')
    }
    check(typeof proof==='string')
    const proofHash=proof?hash(image(proof)):null
    check(typeof previous==='string')
    const beneficiary=method==='jaib'?q('SELECT phone FROM users WHERE id=?').get(kind==='pay'?peer:u.id).phone:null
    if(beneficiary){
      check(b.beneficiary===beneficiary,'رقم المستفيد لا يطابق الحساب المسجل')
      if(b.reading){
        const r=b.reading
        check((!r.amount||r.amount===amount)&&(!r.reference||r.reference===reference)&&
          (!r.beneficiary||r.beneficiary===beneficiary),'بيانات الإشعار لا تطابق السند')
      }
    }
    const body=JSON.stringify({kind,amount,method,reference,note,items,proofHash,previous,currency:'YER',...(beneficiary?{beneficiary}:{}),...((b.authorScope||b.peerScope)?{authorScope,peerScope}:{})})
    check(body.length<=30000)
    const digest=hash(JSON.stringify([id,u.id,peer,body]))
    const existing=q('SELECT * FROM docs WHERE id=?').get(id)
    if(existing){check(existing.digest===digest,'تعارض مع عملية سابقة',409);return {id,status:existing.status}}
    if(previous){
      check(!q("SELECT id FROM docs WHERE id=? AND json_extract(body,'$.reversal') IS NOT NULL").get(previous),'أصدر طلب عكس مستقلًا')
      const old=q("SELECT body FROM docs WHERE id=? AND author=? AND peer=? AND status IN ('edit','rejected','waiting')").get(previous,u.id,peer)
      check(old,'لا يمكن استبدال السند')
      const prior=JSON.parse(old.body)
      check((prior.authorScope||defaultScope(sender))===authorScope&&(prior.peerScope||defaultScope(receiver))===peerScope,'لا يمكن نقل التصحيح إلى دفتر مختلف',409)
      check(!q("SELECT id FROM docs WHERE json_extract(body,'$.previous')=?").get(previous),'سبق إرسال التصحيح',409)
    }
    const ref=reference?method+':'+reference.replaceAll('-',''):null
    check(!ref||ref.length>method.length+5)
    if(ref)check(!q("SELECT id FROM docs WHERE ref=? AND status IN ('pending','accepted')").get(ref),'مرجع مستخدم',409)
    if(proofHash)check(!q("SELECT id FROM docs WHERE json_extract(body,'$.proofHash')=? AND status IN ('pending','accepted')").get(proofHash),'سبق استخدام هذا الإثبات',409)
    const now=Date.now()
    q("INSERT INTO docs VALUES(?,?,?,?,?,?,?,'pending','',?,?)").run(id,u.id,peer,body,digest,'',ref,now,now)
    if(proof)put('proof:'+id,proof)
    q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'sent',?,?,'')").run(id,u.actor||u.id,now,digest)
    return {id,status:'pending'}
  }
  // OYO-PENDING-01: park a document on its way to a phone that has no account yet.
  function submitPending(u,b){
    const {id,toPhone,kind,amount,method,reference='',note='',items=[],proof=''}=b
    check(typeof id==='string'&&/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(id),'معرّف المستند غير صالح')
    check(phone(toPhone)&&toPhone!==u.phone,'رقم المستلم غير صالح')
    check(['pay','receive','sale','buy'].includes(kind)&&money(amount)&&Array.isArray(items))
    check(note===''||clean(note,300))
    const sender=q('SELECT kind FROM users WHERE id=?').get(u.id)
    const authorScope=ownScope({id:u.id,kind:sender.kind},b.authorScope)
    const invoice=['sale','buy'].includes(kind)
    if(invoice){
      check(method==='credit'&&items.length>0&&items.length<=100&&reference==='')
      let total=0
      for(const row of items){
        check(row&&Object.keys(row).every(k=>['name','qty','price','free','discount'].includes(k))&&clean(row.name,100)&&money(row.qty)&&money(row.price)&&money(row.qty*row.price))
        const {free=0,discount=0}=row
        check((free===0||money(free))&&(discount===0||money(discount))&&discount<row.price*row.qty&&row.qty+free<=1e9,'راجع الخصم والكمية المجانية')
        total+=row.qty*row.price-discount
      }
      check(total===amount,'إجمالي الأصناف لا يطابق الفاتورة')
    }else{
      check(!items.length&&['cash','jaib','bank','remittance'].includes(method))
      check(typeof reference==='string'&&(method==='cash'?reference==='':/^[A-Z0-9-]{5,60}$/.test(reference)),'راجع رقم الحوالة')
    }
    check(typeof proof==='string')
    const proofHash=proof?hash(image(proof)):null
    const body=JSON.stringify({kind,amount,method,reference,note,items,proofHash,previous:'',currency:'YER',authorScope,toPhone})
    check(body.length<=30000)
    const digest=hash(JSON.stringify([id,u.id,null,body]))
    const existing=q('SELECT digest,status FROM pending_docs WHERE id=?').get(id)
    if(existing){check(existing.digest===digest,'تعارض مع عملية سابقة',409);return {id,status:existing.status==='claimed'?'delivered':'awaiting'}}
    const ref=reference?method+':'+reference.replaceAll('-',''):null
    if(ref){
      check(!q("SELECT id FROM docs WHERE ref=? AND status IN ('pending','accepted')").get(ref),'مرجع مستخدم',409)
      check(!q("SELECT id FROM pending_docs WHERE ref=? AND status='held'").get(ref),'مرجع مستخدم',409)
    }
    if(proofHash)check(!q("SELECT id FROM docs WHERE json_extract(body,'$.proofHash')=? AND status IN ('pending','accepted')").get(proofHash),'سبق استخدام هذا الإثبات',409)
    const now=Date.now()
    q("INSERT INTO pending_docs VALUES(?,?,?,?,?,?,?,?,'held')").run(id,u.id,toPhone,body,digest,ref,now,now)
    return {id,status:'awaiting'}
  }
  // OYO-PENDING-01: a new account claims what was already sent to its number.
  function claimPending(user,toPhone){
    const rows=q("SELECT * FROM pending_docs WHERE to_phone=? AND status='held' ORDER BY created,id").all(toPhone)
    const claimed=[]
    for(const p of rows){
      q("UPDATE pending_docs SET status='claimed',changed=? WHERE id=?").run(Date.now(),p.id)
      if(q('SELECT 1 FROM docs WHERE id=?').get(p.id))continue
      const now=Date.now()
      q("INSERT INTO docs(id,author,peer,body,digest,proof,ref,status,reason,created,changed) VALUES(?,?,?,?,?,?,?,'pending','',?,?)")
        .run(p.id,p.author,user.id,p.body,p.digest,'',p.ref||null,p.created,now)
      q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'delivered',?,?,'')").run(p.id,p.author,now,p.digest)
      claimed.push(p.id)
    }
    return claimed
  }
  function reverse(u,b){
    check(typeof b.id==='string'&&clean(b.reason,200),'اذكر سبب العكس')
    const r=q("SELECT * FROM docs WHERE id=? AND author=? AND status='accepted'").get(b.id,u.id)
    check(r&&r.digest===b.digest,'يجب أن يطلب المصدر عكس النسخة المعتمدة',403)
    const old=JSON.parse(r.body)
    check(!old.reversal&&['pay','receive'].includes(old.kind),'العكس متاح لسندات القبض والصرف فقط')
    const found=q("SELECT id FROM docs WHERE json_extract(body,'$.reversal')=? AND status IN ('pending','accepted')").get(r.id)
    if(found)return {id:found.id,peer:r.peer}
    const id=randomUUID(),now=Date.now()
    const body=JSON.stringify({kind:old.kind==='pay'?'receive':'pay',amount:old.amount,method:'reversal',
      reference:old.reference,items:[],currency:'YER',note:b.reason.trim(),reversal:r.id,...(old.authorScope?{authorScope:old.authorScope,peerScope:old.peerScope}:{})})
    const digest=hash(JSON.stringify([id,u.id,r.peer,body]))
    q("INSERT INTO docs VALUES(?,?,?,?,?,'',NULL,'pending','',?,?)").run(id,u.id,r.peer,body,digest,now,now)
    q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'sent',?,?,?)").run(id,u.id,now,digest,b.reason)
    q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'reversal_requested',?,?,?)").run(r.id,u.id,now,r.digest,id)
    return {id,peer:r.peer}
  }
  function decide(u,b){
    const d=q('SELECT * FROM docs WHERE id=? AND peer=?').get(b.id,u.id)
    check(d,'غير مصرح',403)
    const {action,reason=''}=b
    check(['accepted','rejected','edit','waiting'].includes(action)&&b.digest===d.digest)
    check(action==='accepted'?reason==='':clean(reason,200),'أدخل السبب')
    const doc=JSON.parse(d.body),now=Date.now()
    if(action==='accepted'&&doc.beneficiary)check(b.beneficiary===doc.beneficiary,'طابق رقم المستفيد في حسابك')
    if(action==='accepted')check(b.confirm===true&&b.amount===doc.amount&&b.reference===doc.reference,'المبلغ أو المرجع لا يطابق المستند')
    if(d.status===action&&d.reason===reason)return d.author
    check(d.status==='pending','تمت مراجعة هذه النسخة',409)
    if(action==='accepted'){
      if(doc.reversal)q("INSERT INTO events(doc,actor,action,at,digest,reason) VALUES(?,?,'reversed',?,?,?)").run(doc.reversal,u.id,now,d.digest,d.id)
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

  function issue(u,id,session){
    check(typeof id==='string')
    limit('grant'+u.id,30,60000)
    check(!q("SELECT id FROM docs WHERE (id=? AND json_extract(body,'$.reversal') IS NOT NULL) OR (status='accepted' AND json_extract(body,'$.reversal')=?)").get(id,id),'راجع تسوية العكس محليًا',409)
    check(q('SELECT doc FROM journal WHERE doc=? AND uid=?').get(id,u.id),'لا يوجد مستند معتمد لهذا الحساب',403)
    const code=randomBytes(16).toString('hex'),now=Date.now()
    q('DELETE FROM grants WHERE untilms<=? OR (doc=? AND uid=?)').run(now,id,u.id)
    q('INSERT INTO grants VALUES(?,?,?,?,?)').run(hash(code),id,u.id,session,now+180000)
    return {code}
  }
  function redeem(code,session){
    check(typeof code==='string'&&/^[a-f0-9]{32}$/.test(code))
    const key=hash(code),g=q('SELECT doc AS id,uid,session,untilms FROM grants WHERE k=?').get(key)
    check(g&&g.untilms>Date.now()&&who(g.session)?.id===g.uid,'رمز منتهي أو غير صالح',403)
    if(session)check(session.id===g.uid,'تغيّر الحساب',403)
    q('DELETE FROM grants WHERE k=?').run(key)
    return posting(g)
  }
  function posting(g){
    const r=q(`SELECT j.kind,j.amount,j.at,o.phone AS owner,CASE WHEN ${docScopeSQL}='personal' THEN 'personal' WHEN o.kind='supplier' THEN 'supplier' ELSE 'shop' END AS scope,p.phone AS peer,p.name,d.body
      FROM journal j JOIN docs d ON d.id=j.doc JOIN users o ON j.uid=o.id JOIN users p ON j.other=p.id
      WHERE j.doc=? AND j.uid=? AND d.status='accepted'`).get(g.id,g.uid)
    check(r,'غير معتمد',403)
    const b=JSON.parse(r.body)
    check(b.amount===r.amount&&b.currency==='YER')
    check(!b.reversal&&!q("SELECT id FROM docs WHERE status='accepted' AND json_extract(body,'$.reversal')=?").get(g.id),'المستند معكوس',409)
    const extended=b.items.some(i=>i.free||i.discount)
    const fields=[extended?'OYO2':'OYO1',g.uid,g.id,r.owner,r.scope,r.peer,r.name,r.kind,r.amount,b.currency,r.at,b.method,b.reference,b.items.length]
    for(const item of b.items){fields.push(item.name,item.qty,item.price);if(extended)fields.push(item.free||0,item.discount||0)}
    return fields.join('\t')
  }
  function sync(text,caller){
    const [key,scope,mode,version,envelope,...extra]=text.split('|')
    if(scope==='access'){
      check(/^[a-f0-9]{64}$/.test(key)&&!version&&['claim','status'].includes(mode))
      const pass=q('SELECT * FROM passes WHERE k=? AND expires>?').get(hash(key),Date.now())
      check(pass&&who(pass.session)?.id===pass.actor&&(!caller||caller.id===pass.actor),'انتهى الإذن',401)
      const role=pass.owner===pass.actor?'owner':q('SELECT role FROM members WHERE owner=? AND staff=?').get(pass.owner,pass.actor)?.role
      check(role,'تم إلغاء الصلاحية',401)
      if(mode==='claim'){
        check(!pass.active,'رمز مستخدم',401)
        check(!q('SELECT session FROM used_passes WHERE session=?').get(pass.session),'أعد تسجيل الدخول',401)
        q('INSERT INTO used_passes VALUES(?,?)').run(pass.session,who(pass.session).expires)
        const ticket=randomBytes(32).toString('hex')
        q('DELETE FROM passes WHERE k=?').run(pass.k)
        q('INSERT INTO passes VALUES(?,?,?,?,?,1)').run(hash(ticket),pass.owner,pass.actor,pass.session,Date.now()+3600000)
        return [role,pass.owner,ticket].join('|')
      }
      check(pass.active,'يلزم تفعيل الإذن',401)
      return [role,pass.owner,key].join('|')
    }
    check(/^[0-9a-f]{64}$/.test(key)&&['personal','business'].includes(scope)&&!extra.length)
    const device=q('SELECT * FROM devices WHERE k=? AND scope=? AND expires>?').get(hash(key),scope,Date.now())
    check(device&&who(device.session)?.id===device.uid&&(!caller||caller.id===device.uid),'انتهى الربط',401)
    const uid=device.uid, prefix='sync:'+uid+':'+scope+':'
    const rev=q('SELECT rev FROM ledgers WHERE uid=? AND scope=?').get(uid,scope)?.rev||0
    check(/^([0-9]{1,14})$/.test(version))
    if(mode==='identity')return 'owner|'+uid
    if(mode==='store-publish'){
      check(scope==='business')
      catalog(envelope)
      const current=q('SELECT revision,body FROM store_catalogs WHERE owner=?').get(uid)
      if(current?.body===envelope)return 'store|'+current.revision
      const next=(current?.revision||0)+1
      q('INSERT OR REPLACE INTO store_catalogs VALUES(?,?,?,?)').run(uid,next,envelope,Date.now())
      return 'store|'+next
    }
    if(mode==='store-feed'){
      check(scope==='business')
      const rows=q(`SELECT e.seq,o.id,o.customer_phone,o.customer_name,o.note,o.items,e.status
        FROM store_order_events e JOIN store_orders o ON o.id=e.order_id
        WHERE o.owner=? AND e.seq>? ORDER BY e.seq LIMIT 40`)
        .all(uid,Number(version))
      return ['store',rows.at(-1)?.seq||version,...rows.map(r=>
        ['SO2',r.seq,r.id,r.customer_name,r.customer_phone.slice(4),r.note,r.items,r.status].join('\t'))].join('\n')
    }
    if(mode==='store-status'){
      check(scope==='business'&&(envelope==='SS1'||envelope.startsWith('SS1\n')))
      const conflicts=[]
      for(const line of envelope.split('\n').slice(1)){
        if(!line)continue
        const [id,status,...rest]=line.split('\t')
        check(!rest.length&&/^[0-9a-f-]{36}$/.test(id)&&['accepted','rejected','delivered'].includes(status))
        const row=q(`SELECT o.owner,COALESCE(s.status,'pending') AS current FROM store_orders o
          LEFT JOIN store_order_status s ON s.id=o.id WHERE o.id=?`).get(id)
        check(row&&row.owner===uid,'طلب غير مصرح',403)
        if(row.current==='cancelled'){conflicts.push(id);continue}
        const allowed=(row.current==='pending'&&['accepted','rejected'].includes(status))||
          (row.current==='accepted'&&status==='delivered')||row.current===status
        check(allowed,'انتقال حالة غير صالح',409)
        if(row.current!==status){
          const now=Date.now()
          q('INSERT OR REPLACE INTO store_order_status VALUES(?,?,?)').run(id,status,now)
          q('INSERT OR IGNORE INTO store_order_events(order_id,status,changed) VALUES(?,?,?)').run(id,status,now)
        }
      }
      return 'status|'+conflicts.join(',')
    }
    if(mode==='feed'){
      if(!hasBook(uid,scope))return 'disabled'
      const rows=q(`SELECT j.rowid AS cursor,j.doc AS id,j.amount,json_extract(d.body,'$.reversal') AS original FROM journal j
        JOIN docs d ON d.id=j.doc JOIN users o ON o.id=j.uid WHERE j.uid=? AND j.rowid>? AND (${docScopeSQL})=?
        AND NOT EXISTS(SELECT 1 FROM docs r WHERE json_extract(r.body,'$.reversal')=j.doc AND r.status='accepted')
        ORDER BY j.rowid LIMIT 10`).all(uid,Number(version),scope)
      return ['feed',rows.at(-1)?.cursor||version,...rows.map(r=>r.original?['RV1',uid,r.original,r.id,r.amount].join('\t'):posting({uid,id:r.id}))].join('\n')
    }
    if(mode==='previous'){
      if(rev<2||rev!==Number(version))return 'conflict|'+rev
      return 'data|'+(rev-1)+'|'+read(prefix+(rev-1))
    }
    if(mode==='get'){
      if(rev===Number(version))return 'same|'+rev
      return 'data|'+rev+'|'+read(prefix+rev)
    }
    check(mode==='put'&&typeof envelope==='string'&&envelope.length<=16800000&&
      /^OYO-ENC-1:[0-9a-f]{32}:[0-9a-f]{24}:[0-9a-f]{32,}$/.test(envelope))
    if(rev!==Number(version))return 'conflict|'+rev
    put(prefix+(rev+1),envelope)
    if(rev>1)q('DELETE FROM parts WHERE k=?').run(prefix+(rev-1))
    q('INSERT OR REPLACE INTO ledgers VALUES(?,?,?)').run(uid,scope,rev+1)
    return 'saved|'+(rev+1)
  }
  return async(req,res)=>{
    res.setHeader('Cache-Control','no-store')
    res.setHeader('X-Content-Type-Options','nosniff')
    res.setHeader('X-Frame-Options','DENY')
    res.setHeader('Content-Type','application/json; charset=utf-8')
    try{
      const route=req.url
      if(req.method==='GET'&&route==='/connect/ready'){res.setHeader('X-Oyo-Connect','1');return res.end(JSON.stringify({bookFeed:true,pushConfigured:!!push}))}
      if(req.method==='GET'&&['/connect/','/connect/connect.js','/connect/statement.mjs'].includes(route)){
        const js=route.endsWith('.js')||route.endsWith('.mjs')
        res.setHeader('Content-Type',js?'text/javascript':'text/html; charset=utf-8')
        res.setHeader('Content-Security-Policy',"default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
        return res.end(asset(js?route.slice('/connect/'.length):'index.html'))
      }
      if(req.method==='GET'&&route==='/admin/'){
        res.setHeader('Content-Type','text/html; charset=utf-8')
        res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
        return res.end(asset('admin.html'))
      }
      if(route==='/store/api'){
        check(req.method==='POST'&&req.headers.origin===origin&&req.headers['content-type']==='application/json','طلب غير مصرح',403)
        const chunks=[];let size=0
        for await(const c of req){size+=c.length;check(size<=64000);chunks.push(c)}
        let body
        try{body=JSON.parse(Buffer.concat(chunks).toString())}catch{check(false)}
        return res.end(JSON.stringify(tx(()=>publicStore(body,req.headers['cf-connecting-ip']||'local'))))
      }
      const token=hash((req.headers.cookie||'').split('; ').find(v=>v.startsWith(cookie+'='))?.slice(cookie.length+1)||'')
      const u=who(token)
      if(route==='/connect/live'&&listen){
        check(req.method==='GET'&&req.headers.origin===origin&&req.headers.upgrade==='websocket'&&u,'غير متاح',403)
        limit('ws:'+u.id,24,60000)
        return listen(u.id,token)
      }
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
      // Cookie-authenticated accounting feed. No pairing key or redemption code.
      if(route==='/connect/book-feed'&&req.method==='POST'){
        check(req.headers.origin===origin&&req.headers['content-type']==='text/plain','غير مصرح',403)
        check(u,'سجّل الدخول',401)
        limit('book-feed:'+u.id,120,60000)
        let input=''
        for await(const chunk of req){input+=chunk.toString();check(input.length<=25)}
        const [first,second,...extra]=input.split('|')
        check(!extra.length)
        const scope=ownScope(u,second===undefined?undefined:first),cursor=second??first
        check(/^[0-9]{1,14}$/.test(cursor))
        const rows=q(`SELECT j.rowid AS cursor,j.doc AS id,j.amount,json_extract(d.body,'$.reversal') AS original FROM journal j
          JOIN docs d ON d.id=j.doc JOIN users o ON o.id=j.uid WHERE j.uid=? AND j.rowid>? AND (${docScopeSQL})=?
          AND NOT EXISTS(SELECT 1 FROM docs r WHERE json_extract(r.body,'$.reversal')=j.doc AND r.status='accepted')
          ORDER BY j.rowid LIMIT 21`).all(u.id,Number(cursor),scope)
        const page=rows.slice(0,20)
        const header=['OYOBOOK1',u.id,u.phone,scope==='personal'?'personal':u.kind==='supplier'?'supplier':'shop',page.at(-1)?.cursor||cursor,rows.length>20?'1':'0'].join('\t')
        res.setHeader('Content-Type','text/plain; charset=utf-8')
        return res.end([header,...page.map(r=>r.original?['RV1',u.id,r.original,r.id,r.amount].join('\t'):posting({uid:u.id,id:r.id}))].join('\n'))
      }
      if(route==='/connect/sync'&&req.method==='POST'){
        check(req.headers['content-type']==='text/plain'&&(!req.headers.origin||req.headers.origin===origin),'غير مصرح',403)
        let text=''
        for await(const chunk of req){text+=chunk.toString();check(text.length<=17000000)}
        const access=/^[a-f0-9]{64}\|access\|(claim|status)$/.test(text)
        if(req.headers.origin&&!access)check(u&&who(token),'سجّل الدخول',401)
        const reply=tx(()=>sync(text,access?null:u))
        res.setHeader('Content-Type','text/plain; charset=utf-8')
        return res.end(reply)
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
      for await(const c of req){size+=c.length;check(size<=(u?17000000:12000), u?'الطلب كبير جدًا':'سجّل الدخول أولًا لإرسال طلب بحجم أكبر', u?413:401);chunks.push(c)}
      let b
      try{b=JSON.parse(Buffer.concat(chunks).toString())}catch{check(false)}
      check(b&&typeof b.op==='string')
      const ok=v=>res.end(JSON.stringify(v))
      if(b.op==='pushKey')return ok({key:(await getVapid(db)).pub})
      if(b.op==='subscriptionPlans')return ok(subPlans(q))
      if(b.op==='subscriptionSubmit')return ok(subSubmit(q,tx,check,u,b))
      if(b.op==='subscriptionStatus')return ok(subStatus(q,check,u))
      // OYO Admin OS V1.0 — server-side RBAC, collections, employees and audit
      if(typeof b.op==='string'&&b.op.startsWith('adm.')){
        if(b.op==='adm.login')limit('admLogin:'+(req.headers['cf-connecting-ip']||'local'),12,60000)
        return ok(await adminOs(q,tx,check,b,{push:pushEvent}))
      }
      if(b.op==='adminLogin'){
        limit('adminLogin:'+(req.headers['cf-connecting-ip']||'local'),12,60000)
        return ok(adminLogin(q,tx,check,adminSecret,b))
      }
      if(b.op==='adminRequests'){requireAdmin(q,check,b,'view.requests');return ok(adminRequests(q,check,b))}
      if(b.op==='adminProof'){requireAdmin(q,check,b,'view.proof');return ok(adminProof(q,check,b))}
      if(b.op==='adminDecide'){const s=requireAdmin(q,check,b,'decide.request');b.actor=s.actor;return ok(adminDecide(q,tx,check,b,notify,pushEvent))}
      if(b.op==='adminSubscriptions'){requireAdmin(q,check,b,'view.subscribers');return ok(adminSubscriptions(q,check,b))}
      if(b.op==='adminPlans'){requireAdmin(q,check,b,'view.packages');return ok(adminPlans(q,check,b))}
      if(b.op==='adminDiscounts'){requireAdmin(q,check,b,'edit.discounts');return ok(adminDiscounts(q,check,b))}
      if(b.op==='adminPayments'){requireAdmin(q,check,b,'view.collections');return ok(adminPayments(q,check,b))}
      if(b.op==='adminReports'){requireAdmin(q,check,b,'view.reports');return ok(adminReports(q,check,b))}
      if(b.op==='adminPlanUpsert'){requireAdmin(q,check,b,'edit.packages');return ok(adminPlanUpsert(q,tx,check,b))}
      if(b.op==='adminPlanDelete'){requireAdmin(q,check,b,'edit.packages');return ok(adminPlanDelete(q,tx,check,b))}
      if(b.op==='adminDiscountUpsert'){requireAdmin(q,check,b,'edit.discounts');return ok(adminDiscountUpsert(q,tx,check,b))}
      if(b.op==='adminDiscountDelete'){requireAdmin(q,check,b,'edit.discounts');return ok(adminDiscountDelete(q,tx,check,b))}
      if(b.op==='adminSubscriptionEdit'){requireAdmin(q,check,b,'edit.subscribers');return ok(adminSubscriptionEdit(q,tx,check,b))}
      if(b.op==='adminRequestDelete'){requireAdmin(q,check,b,'decide.request');return ok(adminRequestDelete(q,tx,check,b))}
if(b.op==='supportTickets')return ok(supportTickets(q,check,u))
      if(b.op==='supportOpen')return ok(supportOpen(q,tx,check,u,b))
      if(b.op==='supportMessages')return ok(supportMessages(q,check,u,b))
      if(b.op==='supportSend')return ok(supportSend(q,tx,check,u,b))
      if(b.op==='adminTickets'){requireAdmin(q,check,b,'view.support');return ok(adminTickets(q,check,b))}
      if(b.op==='adminSupportMessages'){requireAdmin(q,check,b,'view.support');return ok(adminSupportMessages(q,check,b))}
      if(b.op==='adminSupportReply'){const s=requireAdmin(q,check,b,'reply.support');return ok(adminSupportReply(q,tx,check,b,notify,pushEvent,s.actor))}
      if(b.op==='adminSupportClose'){requireAdmin(q,check,b,'close.support');return ok(adminSupportClose(q,tx,check,b))}
      if(b.op==='assistantChat'){
        // OYO-AI-01: optional cloud wording help. The offline assistant stays the primary path.
        check(u,'سجّل الدخول',401)
        limit('assistantChat:'+(u.id||u.id),30,60000)
        const question=String(b.q||'').trim().slice(0,500)
        check(question.length>1,'اكتب سؤالك أولًا',400)
        if(!ai)check(false,'المساعد الذكي السحابي غير مهيأ على هذا الخادم',503)
        let out
        try{
          out=await ai.run('@cf/meta/llama-3.1-8b-instruct',{messages:[
            {role:'system',content:'أنت مساعد محاسبي عربي مختصر اسمه مساعد أويو. أجب بجملتين على الأكثر، ولا تخترع أرقاماً ولا تعطِ أرقام حسابات. إن سئلت عن بيانات المحل فقل إن الأرقام تظهر من الشاشة المختصة.'},
            {role:'user',content:question}],max_tokens:220})
        }catch{check(false,'تعذر الوصول إلى المساعد الذكي. حاول مجددًا',503)}
        const answer=typeof out==='string'?out.trim():String(out&&out.response||'').trim()
        check(answer,'لم أفهم سؤالك. حاول بصيغة أخرى',422)
        return ok({text:answer.slice(0,1200)})
      }
      if(b.op==='googleChallenge'){
        check(driveClient.endsWith('.apps.googleusercontent.com'),'مصادقة Google غير مهيأة',503)
        limit('googleChallenge',120,60000)
        if(edge)limit('googleChallenge-ip:'+req.headers['cf-connecting-ip'],20,60000)
        const nonce=randomBytes(32).toString('hex'),now=Date.now()
        q('DELETE FROM google_challenges WHERE expires<=?').run(now)
        q('INSERT INTO google_challenges VALUES(?,?,?,?)').run(hash(nonce),token,u?.id||'',now+300000)
        return ok({nonce,clientId:driveClient})
      }
      if(b.op==='googleAuthenticate'){
        check(typeof b.nonce==='string'&&/^[a-f0-9]{64}$/.test(b.nonce),'طلب Google غير صالح',401)
        limit('googleAuthenticate',120,60000)
        if(edge)limit('googleAuthenticate-ip:'+req.headers['cf-connecting-ip'],20,60000)
        const challenge=q('SELECT * FROM google_challenges WHERE k=?').get(hash(b.nonce))
        check(challenge&&challenge.expires>Date.now()&&challenge.session===token&&challenge.uid===(u?.id||''),'انتهى طلب Google. أعد المحاولة',401)
        const sub=await verifyGoogleIdentity(b.idToken,driveClient,b.nonce)
        const now=Date.now()
        let sessionKey='',deviceKey=''
        // Recheck and consume after asynchronous signature verification.
        tx(()=>{
          const active=q('SELECT * FROM google_challenges WHERE k=?').get(hash(b.nonce))
          check(active&&active.expires>now&&active.session===token&&active.uid===(u?.id||''),'انتهى طلب Google',401)
          q('DELETE FROM google_challenges WHERE k=?').run(hash(b.nonce))
          const linked=q('SELECT uid FROM google_identities WHERE sub=?').get(sub)
          if(u){
            check(who(token)?.id===u.id,'انتهت الجلسة',401)
            const current=q('SELECT sub FROM google_identities WHERE uid=?').get(u.id)
            check((!linked||linked.uid===u.id)&&(!current||current.sub===sub),'حساب Google مرتبط بهوية أخرى',409)
            q('INSERT OR IGNORE INTO google_identities VALUES(?,?)').run(sub,u.id)
          }else{
            check(linked,'حساب Google غير مرتبط بأويو. اربطه من جهازك الموثوق أولًا.',403)
            sessionKey=randomBytes(32).toString('hex');deviceKey=randomBytes(32).toString('hex')
            q('INSERT INTO sessions VALUES(?,?,?)').run(hash(sessionKey),linked.uid,now+2592000000)
            q('INSERT INTO phone_devices VALUES(?,?,?)').run(hash(deviceKey),linked.uid,now)
          }
        })
        if(sessionKey){
          const flags='; Path=/; HttpOnly; SameSite=Strict'+(dev?'':'; Secure')
          res.setHeader('Set-Cookie',[cookie+'='+sessionKey+flags+'; Max-Age=2592000',deviceCookie+'='+deviceKey+flags+'; Max-Age=31536000'])
        }
        return ok({linked:true})
      }
      if(b.op==='phoneVerify'){
        // OYO-AUTH-01: Firebase Phone Auth ID token verified here; opens a new device or restores the account by phone.
        check(firebaseProject,'تحقق الرقم غير مهيأ على الخادم',503)
        limit('phoneVerify',120,60000)
        let ident
        try{ident=verifyFirebaseIdToken(b.firebaseToken,{projectId:firebaseProject,certs:firebaseCertsMap||await firebaseCerts()})}
        catch(e){check(false,e.message||'رمز التحقق غير صالح',401)}
        const raw=String(ident.phone||'').replace(/[^0-9+]/g,'')
        let n=raw
        if(/^9677[0-9]{8}$/.test(raw))n='+'+raw
        if(/^07[0-9]{8}$/.test(raw))n='+9677'+raw.slice(2)
        if(/^7[0-9]{8}$/.test(raw))n='+967'+raw
        check(phone(n),'رمز التحقق لا يحمل رقمًا يمنيًا صالحًا',400)
        const now=Date.now()
        if(edge)limit('phoneverify-ip:'+req.headers['cf-connecting-ip'],60,60000)
        const existing=q('SELECT id FROM users WHERE phone=?').get(n)
        let user,deviceKey=''
        tx(()=>{
          if(existing)user=existing
          else{
            check(clean(b.name,70)&&['personal','shop','supplier'].includes(b.kind),'أكمل بيانات الحساب',400)
            user={id:randomUUID()}
            q('INSERT INTO users(id,phone,name,kind) VALUES(?,?,?,?)').run(user.id,n,b.name.trim(),b.kind)
            q('INSERT INTO account_books VALUES(?,?)').run(user.id,defaultScope(b))
            for(const doc of claimPending(user,n))pushEvent('sent:'+doc,user.id)
          }
          deviceKey=randomBytes(32).toString('hex')
          q('INSERT INTO phone_devices VALUES(?,?,?)').run(hash(deviceKey),user.id,now)
        })
        const key=randomBytes(32).toString('hex')
        q('DELETE FROM push_devices WHERE session=?').run(token)
        q('DELETE FROM sessions WHERE expires<=? OR token=?').run(now,token)
        q('INSERT INTO sessions VALUES(?,?,?)').run(hash(key),user.id,now+2592000000)
        const flags='; Path=/; HttpOnly; SameSite=Strict'+(dev?'':'; Secure')
        res.setHeader('Set-Cookie',[cookie+'='+key+flags+'; Max-Age=2592000',deviceCookie+'='+deviceKey+flags+'; Max-Age=31536000'])
        return ok({id:user.id,created:!existing})
      }
      if(b.op==='login'){
        check(phone(b.phone),'أدخل رقمًا يمنيًا من ٩ أرقام')
        const n=b.phone,now=Date.now()
        limit('login',120,60000)
        if(edge)limit('login-ip:'+req.headers['cf-connecting-ip'],40,60000)
        const deviceRaw=(req.headers.cookie||'').split(/;\s*/).find(v=>v.startsWith(deviceCookie+'='))?.slice(deviceCookie.length+1)||''
        const device=/^[0-9a-f]{64}$/.test(deviceRaw)?q('SELECT uid FROM phone_devices WHERE k=?').get(hash(deviceRaw)):null
        const existing=q('SELECT id FROM users WHERE phone=?').get(n)
        let user, deviceKey=deviceRaw
        tx(()=>{
          if(existing){
            // A number is a directory key, never a way to enter another account.
            check(device?.uid===existing.id || u?.id===existing.id,'هذا الرقم مسجل. افتح الحساب من جهاز التسجيل؛ التحقق لأجهزة جديدة سيضاف لاحقًا.',403)
            user=existing
          }else{
            check(clean(b.name,70)&&['personal','shop','supplier'].includes(b.kind))
            user={id:randomUUID()}
            q('INSERT INTO users(id,phone,name,kind) VALUES(?,?,?,?)').run(user.id,n,b.name.trim(),b.kind)
            q('INSERT INTO account_books VALUES(?,?)').run(user.id,defaultScope(b))
            for(const doc of claimPending(user,n))pushEvent('sent:'+doc,user.id)
          }
          if(device?.uid!==user.id){
            deviceKey=randomBytes(32).toString('hex')
            q('INSERT INTO phone_devices VALUES(?,?,?)').run(hash(deviceKey),user.id,now)
          }
        })
        const key=randomBytes(32).toString('hex')
        q('DELETE FROM push_devices WHERE session=?').run(token)
        q('DELETE FROM sessions WHERE expires<=? OR token=?').run(now,token)
        q('INSERT INTO sessions VALUES(?,?,?)').run(hash(key),user.id,now+2592000000)
        const flags='; Path=/; HttpOnly; SameSite=Strict'+(dev?'':'; Secure')
        res.setHeader('Set-Cookie',[cookie+'='+key+flags+'; Max-Age=2592000',deviceCookie+'='+deviceKey+flags+'; Max-Age=31536000'])
        return ok({id:user.id})
      }
      if(b.op==='profileGet'){
        check(u,'سجّل الدخول أولًا',401)
        return ok({phone:u.phone,name:u.name,kind:u.kind,shopName:u.shop_name||'',ownerName:u.owner_name||'',
          shopPhone:u.shop_phone||'',activity:u.activity||'',activityType:u.activity_type||'',governorate:u.governorate||'',
          district:u.district||'',azla:u.azla||'',area:u.area||'',market:u.market||'',phoneVerified:u.phone_verified==='1',
          address:u.address||''})
      }
      if(b.op==='profileUpdate'){
        check(u,'سجّل الدخول أولًا',401)
        const pick=(v,max)=>typeof v==='string'?v.trim().slice(0,max):''
        q('UPDATE users SET name=?,owner_name=?,shop_name=?,shop_phone=?,activity=?,governorate=?,district=?,area=?,market=?,address=? WHERE id=?')
          .run(pick(b.name,60)||u.name,pick(b.ownerName,60)||u.owner_name,pick(b.shopName,60)||u.shop_name,
               pick(b.shopPhone,30)||u.shop_phone,pick(b.activity,60)||u.activity,pick(b.governorate,40)||u.governorate,
               pick(b.district,40)||u.district,pick(b.area,40)||u.area,pick(b.market,40)||u.market,pick(b.address,120)||u.address,u.id)
        return ok({ok:true})
      }
      if(b.op==='otpRequest'){
        check(u,'سجّل الدخول أولًا',401)
        limit('otp:'+u.phone,3,300000)
        const code=String(Math.floor(100000+Math.random()*900000)),now=Date.now()
        q('DELETE FROM otp_codes WHERE phone=?').run(u.phone)
        q('INSERT INTO otp_codes(phone,code,expires,created) VALUES(?,?,?,?)').run(u.phone,code,now+300000,now)
        // Dev/trial: no SMS gateway yet — the code is returned so the subscriber can enter it.
        return ok({devCode:code,expiresIn:300})
      }
      if(b.op==='otpVerify'){
        check(u,'سجّل الدخول أولًا',401)
        check(/^\d{6}$/.test(String(b.code||'')),'أدخل رمز التحقق المكوّن من ٦ أرقام')
        const row=q('SELECT * FROM otp_codes WHERE phone=?').get(u.phone)
        check(row,'أرسل رمز التحقق أولًا')
        check(row.expires>Date.now(),'انتهت صلاحية الرمز، أعد الإرسال')
        check(row.code===String(b.code),'رمز التحقق غير صحيح')
        q('UPDATE users SET phone_verified=1 WHERE id=?').run(u.id)
        q('DELETE FROM otp_codes WHERE phone=?').run(u.phone)
        return ok({verified:true})
      }
      if(b.op==='staffLogin'){
        limit('stafflogin'+String(b.username||'').slice(0,40),30,60000)
        const username=String(b.username||'').trim().toLowerCase()
        const row=q('SELECT * FROM staff_logins WHERE username=?').get(username)
        check(row,'اسم المستخدم أو كلمة المرور غير صحيحة',401)
        check(typeof b.phone==='string'&&phone(b.phone),'أدخل رقم هاتفك')
        check(row.phone===b.phone,'اسم المستخدم أو كلمة المرور غير صحيحة',401)
        const hash=await hashSecret(String(b.password||''),new Uint8Array(Buffer.from(row.salt,'base64')))
        check(hash===row.hash,'اسم المستخدم أو كلمة المرور غير صحيحة',401)
        const member=q('SELECT role FROM members WHERE owner=? AND staff=?').get(row.owner,row.staff)
        check(member,'تم إلغاء تفويض هذا الموظف لدى المحل',403)
        const owner=q('SELECT id,name,phone,shop_name,activity,governorate,market FROM users WHERE id=?').get(row.owner)
        return ok({role:member.role,owner:{id:owner.id,name:owner.name,phone:owner.phone,
          shop:owner.shop_name||owner.name,activity:owner.activity||'',governorate:owner.governorate||'',market:owner.market||''}})
      }
      check(u&&who(token),'سجّل الدخول',401)
      if(b.op==='staffDesk'){
        const rows=q("SELECT m.owner AS ownerId,m.role AS role,u.name AS name,u.shop_name AS shop,u.activity AS activity,u.governorate AS governorate,u.market AS market,u.phone AS phone FROM members m JOIN users u ON u.id=m.owner WHERE m.staff=? AND m.role<>'remove'").all(u.id)
        return ok({desks:rows})
      }
      if(b.op==='staffCatalog'){
        const member=q("SELECT owner,role FROM members WHERE staff=? AND owner=? AND role<>'remove'").get(u.id,b.owner)
        check(member,'لست مفوّضًا لدى هذا المحل',403)
        const row=q('SELECT revision,body FROM store_catalogs WHERE owner=?').get(b.owner)
        if(!row)return ok({revision:0,products:[]})
        let products=[]
        try{products=catalog(row.body)}catch(_){products=[]}
        return ok({revision:row.revision,products})
      }
      if(b.op==='staffSale'){
        limit('staffsale'+u.id,60,60000)
        const member=q("SELECT owner,role FROM members WHERE staff=? AND owner=? AND role<>'remove'").get(u.id,b.owner)
        check(member&&['cashier','purchaser','observer'].includes(member.role),'لست مفوّضًا لدى هذا المحل',403)
        check(member.role!=='observer','صلاحية المراجع للقراءة فقط',403)
        const amount=Math.round(Number(b.amount)||0)
        check(amount>0&&amount<1e12,'مبلغ البيع غير صحيح')
        const sid=String(b.id||crypto.randomUUID()).slice(0,80)
        const seen=q('SELECT amount,status FROM staff_sales WHERE id=? AND owner=?').get(sid,b.owner)
        if(seen)return ok({saved:true,amount:seen.amount,status:seen.status,repeat:true})
        const at=Date.now()
        tx(()=>{
          q('INSERT INTO staff_sales(id,owner,staff,amount,items,at) VALUES(?,?,?,?,?,?)').run(sid,b.owner,u.id,amount,String(b.items||'').slice(0,2000),at)
          q('INSERT INTO teamlog(owner,actor,target,operation,at) VALUES(?,?,?,?,?)').run(b.owner,u.id,u.id,'sale:'+amount,at)
        })
        pushEvent('staffsale:'+b.owner+':'+at,b.owner)
        return ok({saved:true,amount})
      }
      if(b.op==='staffSales'){
        const rows=q("SELECT s.id AS id,s.amount AS amount,s.items AS items,s.at AS at,s.status AS status,s.invoice AS invoice,s.decided AS decided,u.name AS name,u.phone AS phone FROM staff_sales s JOIN users u ON u.id=s.staff WHERE s.owner=? ORDER BY s.at DESC LIMIT 40").all(u.id)
        return ok({sales:rows})
      }
      if(b.op==='staffDecide'){
        const id=String(b.id||'').slice(0,80)
        const row=q('SELECT id,owner,staff,status FROM staff_sales WHERE id=?').get(id)
        check(row&&row.owner===u.id,'عملية البيع غير موجودة',404)
        check(row.status!=='approved','تم اعتماد العملية مسبقًا',409)
        const approve=b.approve===true
        const invoice=approve?String(b.invoice||'').slice(0,80):''
        if(approve)check(/^INV-/.test(invoice),'رقم الفاتورة غير صحيح',400)
        const at=Date.now()
        tx(()=>{
          q('UPDATE staff_sales SET status=?,invoice=?,decided=? WHERE id=?').run(approve?'approved':'rejected',approve?invoice:null,at,id)
          q('INSERT INTO teamlog(owner,actor,target,operation,at) VALUES(?,?,?,?,?)').run(u.id,u.id,row.staff,(approve?'approvesale:':'rejectsale:')+id,at)
        })
        pushEvent('staffdecide:'+row.staff+':'+at,row.staff)
        return ok({status:approve?'approved':'rejected',invoice:approve?invoice:''})
      }
      if(b.op==='myStaffSales'){
        const rows=q("SELECT id,amount,items,at,status,invoice,decided,owner FROM staff_sales WHERE staff=? ORDER BY at DESC LIMIT 30").all(u.id)
        return ok({sales:rows})
      }
      if(b.op==='search'){
        const raw=String(b.q||'').trim().slice(0,60)
        check(raw.length>=2,'أدخل حرفين على الأقل للبحث في الدليل')
        limit('search'+u.id,60,60000)
        const like='%'+raw.replace(/[%_]/g,' ')+'%'
        const people=q("SELECT id,name,phone,kind,shop_name,activity,activity_type,governorate,district,azla,area,market FROM users WHERE id<>? AND (name LIKE ? OR shop_name LIKE ? OR activity LIKE ? OR governorate LIKE ? OR market LIKE ?) ORDER BY name LIMIT 12").all(u.id,like,like,like,like,like)
        return ok({people})
      }
      if(b.op==='logout'){
        q('DELETE FROM push_devices WHERE session=?').run(token)
        q('DELETE FROM sessions WHERE token=?').run(token)
        for(const [client,session] of streams)if(session.token===token)client.end('event: expired\ndata: logout\n\n')
        res.setHeader('Set-Cookie',cookie+'=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0'+(dev?'':'; Secure'))
        return ok({})
      }
      check(b.uid===u.id||b.op==='me','تغير الحساب، أعد فتح الصفحة',403)
      if(b.op==='me'){
        q('INSERT OR IGNORE INTO secrets VALUES(?,?)').run(u.id,randomBytes(32).toString('base64'))
        return ok({...u,edge,driveClient,books:scopes(u.id),googleLinked:!!q('SELECT 1 FROM google_identities WHERE uid=?').get(u.id),key:q('SELECT k FROM secrets WHERE uid=?').get(u.id).k})
      }
      if(b.op==='saveProfile'){
        check(u.kind!=='personal','حساب الأفراد لا يملك ملف محل تجاري',403)
        return ok({profile:saveProfile(u.id,b.profile)})
      }
      if(b.op==='enableBook'){
        check(['personal','business'].includes(b.scope))
        q('INSERT OR IGNORE INTO account_books VALUES(?,?)').run(u.id,b.scope)
        return ok({books:scopes(u.id)})
      }
      if(b.op==='pushRegister'){
        check(typeof b.registration==='string'&&/^[A-Za-z0-9:_-]{40,4096}$/.test(b.registration)&&typeof b.installation==='string'&&/^[a-f0-9-]{36}$/.test(b.installation),'معرّف إشعار غير صالح')
        limit('push-register:'+u.id,20,60000)
        // Bound to the authenticated cookie session; no public FCM topics.
        tx(()=>{
          q('DELETE FROM push_devices WHERE installation=? OR registration=?').run(b.installation,b.registration)
          q('INSERT INTO push_devices VALUES(?,?,?,?,?)').run(b.registration,u.id,token,b.installation,Date.now())
        })
        return ok({registered:true,pushConfigured:!!push})
      }
      if(b.op==='pushTest'){
        check(push,'خدمة Firebase غير مهيأة على الخادم',503)
        limit('push-test:'+u.id,3,60000)
        const device=q('SELECT registration FROM push_devices WHERE uid=? AND session=? ORDER BY changed DESC LIMIT 1').get(u.id,token)
        check(device,'لم يُسجّل هذا الجهاز للإشعارات بعد',409)
        const id=randomUUID(),now=Date.now()
        q('DELETE FROM push_diagnostics WHERE created<?').run(now-86400000)
        q('INSERT INTO push_diagnostics(id,uid,session,created) VALUES(?,?,?,?)').run(id,u.id,token,now)
        q('INSERT INTO push_outbox(event,registration,uid,created) VALUES(?,?,?,?)').run('test:'+id,device.registration,u.id,now)
        push();return ok({id})
      }
      if(b.op==='pushTestAck'){
        check(typeof b.id==='string'&&typeof b.displayed==='boolean')
        check(q('SELECT 1 FROM push_diagnostics WHERE id=? AND uid=? AND session=?').get(b.id,u.id,token),'اختبار غير مطابق',403)
        q('UPDATE push_diagnostics SET received=?,displayed=MAX(displayed,?) WHERE id=?').run(Date.now(),b.displayed?1:0,b.id)
        return ok({})
      }
      if(b.op==='pushTestStatus'){
        const row=q('SELECT submitted,received,displayed FROM push_diagnostics WHERE id=? AND uid=? AND session=?').get(b.id,u.id,token)
        check(row,'اختبار غير مطابق',404)
        return ok({submitted:!!row.submitted,received:!!row.received,displayed:!!row.displayed})
      }
      if(b.op==='pushStatus')return ok({pushConfigured:!!push,registered:!!q('SELECT 1 FROM push_devices WHERE uid=? AND session=?').get(u.id,token)})
      if(b.op==='access'){
        check(legacyEnrollment,'رموز الربط الجديدة متوقفة',410)
        limit('access'+u.id,10,60000)
        q('DELETE FROM used_passes WHERE expires<=?').run(Date.now())
        check(!q('SELECT session FROM used_passes WHERE session=?').get(token),'تم استخدام دخول هذه الجلسة. سجل الدخول برمز هاتف جديد.',403)
        const owner=b.owner||u.id
        check(typeof owner==='string'&&(owner===u.id?hasBook(u.id,'business'):q('SELECT role FROM members WHERE owner=? AND staff=?').get(owner,u.id)),'لا توجد عضوية',403)
        const code=randomBytes(32).toString('hex')
        q('DELETE FROM passes WHERE expires<=? OR session=?').run(Date.now(),token)
        q('INSERT INTO passes VALUES(?,?,?,?,?,0)').run(hash(code),owner,u.id,token,Date.now()+180000)
        return ok({code})
      }
      if(b.op==='pair'){
        check(legacyEnrollment,'رموز الربط الجديدة متوقفة',410)
        check(['business','personal'].includes(b.scope))
        limit('pair'+u.id,12,60000)
        const key=randomBytes(32).toString('hex')
        q('DELETE FROM devices WHERE expires<=?').run(Date.now())
        q('INSERT INTO devices VALUES(?,?,?,?,?)').run(hash(key),u.id,token,b.scope,u.expires)
        return ok({key,expires:u.expires})
      }
      if(b.op==='unpair'){
        q('DELETE FROM passes WHERE owner=? OR actor=?').run(u.id,u.id)
        q('DELETE FROM devices WHERE uid=?').run(u.id)
        return ok({})
      }
      if(b.op==='team'){
        const members=q('SELECT u.name,u.phone,m.role FROM members m JOIN users u ON m.staff=u.id WHERE owner=?').all(u.id)
        const owners=q('SELECT u.id,u.name,u.phone,m.role FROM members m JOIN users u ON m.owner=u.id WHERE staff=?').all(u.id)
        return ok({members,owners})
      }
      if(b.op==='assign'){
        check(hasBook(u.id,'business'),'الحساب التجاري مطلوب',403)
        check(phone(b.phone)&&['cashier','purchaser','observer','remove'].includes(b.role))
        limit('assign'+u.id,20,60000)
        const staff=q('SELECT id FROM users WHERE phone=? AND id<>?').get(b.phone,u.id)
        check(staff,'اختر حساب موظف مسجلًا')
        tx(()=>{
          q('DELETE FROM passes WHERE owner=? AND actor=?').run(u.id,staff.id)
          if(b.role==='remove')q('DELETE FROM members WHERE owner=? AND staff=?').run(u.id,staff.id)
          else q('INSERT OR REPLACE INTO members VALUES(?,?,?)').run(u.id,staff.id,b.role)
          q('INSERT INTO teamlog(owner,actor,target,operation,at) VALUES(?,?,?,?,?)').run(u.id,u.id,staff.id,b.role,Date.now())
        })
        notify(staff.id,u.id);return ok({})
      }
      if(b.op==='staffCredential'){
        check(hasBook(u.id,'business'),'الحساب التجاري مطلوب',403)
        check(phone(b.phone)&&['cashier','purchaser','observer'].includes(b.role),'اختر موظفًا ودورًا صحيحًا')
        const staff=q('SELECT id FROM users WHERE phone=? AND id<>?').get(b.phone,u.id)
        check(staff,'اختر حساب موظف مسجلًا',404)
        const username=String(b.username||'').trim().toLowerCase()
        check(/^[a-z0-9._]{3,32}$/.test(username),'اسم المستخدم: 3-32 حرفًا إنجليزيًا صغيرًا أو أرقامًا أو . _ فقط')
        const password=String(b.password||'')
        check(password.length>=6&&password.length<=64,'كلمة المرور من 6 أحرف على الأقل')
        limit('staffcred'+u.id,20,60000)
        const owned=q('SELECT owner FROM staff_logins WHERE username=?').get(username)
        check(!owned||owned.owner===u.id,'اسم المستخدم مستخدم سابقًا لدى محل آخر',409)
        const salt=crypto.getRandomValues(new Uint8Array(16))
        const hash=await hashSecret(password,salt)
        tx(()=>{
          q('DELETE FROM passes WHERE owner=? AND actor=?').run(u.id,staff.id)
          q('INSERT OR REPLACE INTO members VALUES(?,?,?)').run(u.id,staff.id,b.role)
          q('INSERT OR REPLACE INTO staff_logins(username,staff,owner,phone,salt,hash,created,changed) VALUES(?,?,?,?,?,?,?,?)')
            .run(username,staff.id,u.id,b.phone,Buffer.from(salt).toString('base64'),hash,Date.now(),Date.now())
          q('INSERT INTO teamlog(owner,actor,target,operation,at) VALUES(?,?,?,?,?)').run(u.id,u.id,staff.id,'credential:'+username,Date.now())
        })
        pushEvent('staff:'+u.id+':'+Date.now(),staff.id)
        return ok({username,phone:b.phone,role:b.role})
      }
      if(b.op==='teamLog'){
        check(hasBook(u.id,'business'),'غير مصرح',403)
        return ok(q('SELECT l.*,u.name FROM teamlog l JOIN users u ON u.id=l.actor WHERE owner=? ORDER BY seq DESC LIMIT 100').all(u.id))
      }
      if(b.op==='teamList'||b.op==='teamSend'){
        check(typeof b.owner==='string')
        const member=q('SELECT role FROM members WHERE owner=? AND staff=?').get(b.owner,u.id)
        check(member,'لا توجد صلاحية لهذا النشاط',403)
        const rights={cashier:['sale','receive'],purchaser:['buy'],observer:[]}
        if(b.op==='teamList'){
          return ok(q(`SELECT d.id,d.status,d.created,json_extract(d.body,'$.kind') AS kind,
            json_extract(d.body,'$.amount') AS amount FROM docs d JOIN users o ON o.id=d.author WHERE d.author=? AND COALESCE(json_extract(d.body,'$.authorScope'),CASE WHEN o.kind='personal' THEN 'personal' ELSE 'business' END)='business' ORDER BY d.created DESC LIMIT 100`).all(b.owner)
            .filter(v=>member.role==='observer'||rights[member.role].includes(v.kind)))
        }
        check(rights[member.role].includes(b.kind)&&b.peer!==u.id&&!b.previous,'لا تملك صلاحية هذه العملية',403)
        limit('staffsend'+u.id,30,60000)
        const v=tx(()=>{
          const retry=q('SELECT actor FROM events WHERE doc=? AND action=?').get(b.id,'sent')
          check(!retry||retry.actor===u.id,'عملية مستخدمة',409)
          const result=submit({id:b.owner,actor:u.id},{...b,authorScope:'business'})
          if(!retry)q('INSERT INTO teamlog(owner,actor,target,operation,at) VALUES(?,?,?,?,?)').run(b.owner,u.id,b.id,b.kind,Date.now())
          return result
        })
        notify(u.id,b.owner,b.peer);pushEvent('sent:'+v.id,b.peer);return ok(v)
      }
      if(b.op==='lookup'){
        // OYO-SYNC-01: phone is the single search identity for personal and business
        // accounts. Only identity fields are returned; balances, vouchers and catalog
        // pricing never leave this endpoint.
        limit('find'+u.id,20,60000);check(phone(b.phone),'أدخل رقمًا يمنيًا من ٩ أرقام مع +967')
        const peer=q('SELECT id,name,kind,activity,activity_type,shop_name,owner_name,shop_phone,governorate,district,azla,area,market FROM users WHERE phone=? AND id<>?').get(b.phone,u.id)
        check(peer,'لا يوجد حساب مطابق',404)
        const store=q('SELECT revision FROM store_catalogs WHERE owner=?').get(peer.id)
        const favourite=!!q('SELECT 1 FROM favourites WHERE uid=? AND phone=?').get(u.id,b.phone)
        // The store label is the owner's public name. No prices, stock, balances or documents are returned.
        return ok({...peer,books:scopes(peer.id),phone:b.phone,hasStore:!!store,storeName:store?peer.name:'',favourite})
      }
      if(b.op==='favoriteList'){
        return ok(q('SELECT phone,label,name,kind,created FROM favourites WHERE uid=? ORDER BY created DESC').all(u.id))
      }
      if(b.op==='favoriteAdd'){
        check(phone(b.phone),'أدخل رقمًا يمنيًا من ٩ أرقام')
        const peer=q('SELECT name,kind FROM users WHERE phone=? AND id<>?').get(b.phone,u.id)
        check(peer,'لا يوجد حساب مطابق',404)
        const label=b.label||b.name||peer.name
        check(clean(label,70),'الاسم طويل جدًا')
        q('INSERT OR REPLACE INTO favourites VALUES(?,?,?,?,?,?)').run(u.id,b.phone,label.trim(),peer.name,peer.kind,Date.now())
        return ok({phone:b.phone})
      }
      if(b.op==='favoriteRemove'){
        check(phone(b.phone))
        q('DELETE FROM favourites WHERE uid=? AND phone=?').run(u.id,b.phone)
        return ok({})
      }
      if(b.op==='noticeSend'){ check(false,'أُوقف مسار الإشعارات؛ السندات تُرسل الآن عبر مسار المستندات',410)
        limit('noticeSend'+u.id,40,60000)
        check(phone(b.toPhone),'رقم المستلم غير صالح')
        const target=q('SELECT id,phone FROM users WHERE phone=? AND id<>?').get(b.toPhone,u.id)
        check(target,'لا يوجد حساب أويو بهذا الرقم',404)
        check(typeof b.id==='string'&&/^[A-Za-z0-9._-]{3,60}$/.test(b.id),'معرّف السند غير صالح')
        check(typeof b.payload==='string'&&b.payload.length<=4000,'بيانات السند غير صالحة')
        let body
        try{ body=JSON.parse(b.payload) }catch{ check(false,'بيانات السند غير صالحة') }
        check(body&&typeof body==='object'&&Number(body.amount)>0,'بيانات السند غير صالحة')
        const fresh=tx(()=>{ if(q('SELECT id FROM notices WHERE id=?').get(b.id))return false
          q('INSERT INTO notices VALUES(?,?,?,?,?,?,?,?,?,?)').run(b.id,u.id,target.id,u.phone,target.phone,b.payload,'pending','',Date.now(),Date.now());return true })
        if(fresh){notify(target.id);pushEvent('notice:'+b.id,target.id)}
        return ok({id:b.id})
      }
      if(b.op==='noticeInbox'){ check(false,'أُوقف مسار الإشعارات؛ استخدم الوارد في مسار المستندات',410)
        limit('noticeInbox'+u.id,120,60000)
        const rows=q('SELECT n.id,n.fromUid,n.toUid,n.toPhone,n.payload,n.status,n.reason,n.created,n.changed,f.name AS fromName FROM notices n LEFT JOIN users f ON f.id=n.fromUid WHERE n.toUid=? OR n.fromUid=? ORDER BY n.changed DESC LIMIT 50').all(u.id,u.id)
        return ok(rows.map(r=>({id:r.id,fromName:r.fromName||'',toPhone:r.toPhone,status:r.status,reason:r.reason,created:r.created,changed:r.changed,incoming:r.toUid===u.id,payload:JSON.parse(r.payload)})))
      }
      if(b.op==='noticeDecide'){ check(false,'أُوقف مسار الإشعارات؛ استخدم قرار المستند',410)
        const row=tx(()=>{
          const n=q('SELECT * FROM notices WHERE id=? AND toUid=?').get(b.id,u.id)
          check(n,'غير مصرح',403)
          check(n.status==='pending','تمت معالجة الإشعار',409)
          const status=b.accept?'accepted':'rejected'
          const reason=status==='rejected'?String(b.reason||'').trim().slice(0,200):''
          check(status!=='rejected'||reason.length>0,'اكتب سبب الرفض')
          q('UPDATE notices SET status=?,reason=?,changed=? WHERE id=?').run(status,reason,Date.now(),b.id);return n
        })
        notify(row.fromUid);pushEvent('notice:'+b.id,row.fromUid)
        return ok({status:b.accept?'accepted':'rejected'})
      }
      if(b.op==='issue'){check(legacyEnrollment,'رموز الترحيل اليدوية متوقفة',410);return ok(issue(u,b.id,token))}
      if(b.op==='scan'){limit('ocr'+u.id,6,60000);const v=await scan(b.proof);if(b.crop)v.amount=(await scan(b.crop,true)).amount||v.amount;return ok(v)}
      if(b.op==='sendPending'){
        limit('sendPending'+u.id,50,60000)
        const v=tx(()=>submitPending(u,b))
        return ok(v)
      }
      if(b.op==='send'){
        limit('sendDoc'+u.id,50,60000)
        let fresh=false
        const v=tx(()=>{fresh=!q('SELECT id FROM docs WHERE id=?').get(b.id);return submit(u,b)})
        notify(u.id,b.peer);if(fresh)pushEvent('sent:'+v.id,b.peer);return ok(v)
      }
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
      if(b.op==='reverse'){const reverseDoc=tx(()=>reverse(u,b));notify(u.id,reverseDoc.peer);pushEvent('sent:'+reverseDoc.id,reverseDoc.peer);return ok({id:reverseDoc.id})}
      if(b.op==='decide'){
        let fresh=false
        const author=tx(()=>{fresh=q('SELECT status FROM docs WHERE id=? AND peer=?').get(b.id,u.id)?.status==='pending';return decide(u,b)})
        notify(author,u.id);if(fresh)pushEvent('decision:'+b.id,author);return ok({})
      }
      if(b.op==='approvedFeed'){
        const rows=q('SELECT doc FROM journal WHERE uid=? ORDER BY at,doc').all(u.id)
        return ok(rows.flatMap(r=>{try{return [posting({id:r.doc,uid:u.id})]}catch(e){if(e.status===409)return [];throw e}}))
      }
      if(b.op==='list'){
        const all=b.scope==='all',scope=all?defaultScope(u):ownScope(u,b.scope)
        const rows=q(`SELECT d.id,author,peer,body,digest,status,reason,created,changed,u.name,u.phone FROM docs d JOIN users u ON u.id=CASE WHEN author=? THEN peer ELSE author END WHERE (author=? OR peer=?) AND (?=1 OR (${listScopeSQL})=?) ORDER BY changed DESC,d.id`).all(u.id,u.id,u.id,all?1:0,u.id,defaultScope(u),defaultScope(u),scope)
        return ok(rows.map(r=>({...r,body:JSON.parse(r.body)})))
      }
      if(b.op==='proof'){
        const row=q('SELECT proof FROM docs WHERE id=? AND (peer=? OR author=?)').get(b.id,u.id,u.id)
        check(row,'غير مصرح',403);return ok({proof:row.proof||read('proof:'+b.id)})
      }
      if(b.op==='history'){
        const row=q('SELECT id FROM docs WHERE id=? AND (peer=? OR author=?)').get(b.id,u.id,u.id)
        check(row,'غير مصرح',403)
        return ok(q('SELECT actor,action,at,digest,reason FROM events WHERE doc=? ORDER BY seq').all(row.id))
      }
      if(b.op==='statement'){const scope=ownScope(u,b.scope);return ok(q(`SELECT j.* FROM journal j JOIN docs d ON d.id=j.doc JOIN users o ON o.id=j.uid WHERE j.uid=? AND j.other=? AND (${docScopeSQL})=? ORDER BY at,doc`).all(u.id,b.peer,scope))}
      if(['branch-list','branch-register'].includes(b.op)){
        check(hasBook(u.id,'business'),'يلزم دفتر تجاري',403)
        if(b.op==='branch-register'){
          check(typeof b.scope==='string'&&/^shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}$/.test(b.scope),'معرف الفرع غير صالح')
          const label=typeof b.label==='string'?b.label.trim():''
          check(label.length>=1&&label.length<=48&&!/[\u0000-\u001f\u007f]/.test(label),'اسم الفرع غير صالح')
          tx(()=>{
            const existing=q('SELECT label FROM account_branches WHERE uid=? AND scope=?').get(u.id,b.scope)
            if(!existing){
              check(q('SELECT COUNT(*) AS n FROM account_branches WHERE uid=?').get(u.id).n<32,'بلغت الحد المتاح للفروع',409)
              q('INSERT INTO account_branches VALUES(?,?,?)').run(u.id,b.scope,label)
            }
          })
        }
        return ok(q('SELECT scope,label FROM account_branches WHERE uid=? ORDER BY scope').all(u.id))
      }
      if(b.op==='snapshot'){
        // OYO-SYNC-01: مزامنة الجهاز تعمل لأي حساب موثّق برقمه، دون اشتراط ربط Google.
        const scope=typeof b.scope==='string'&&/^shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}$/.test(b.scope)?b.scope:ownScope(u,b.scope)
        if(scope.startsWith('shop_'))check(hasBook(u.id,'business')&&q('SELECT 1 FROM account_branches WHERE uid=? AND scope=?').get(u.id,scope),'الفرع غير مرتبط بهذا الحساب',403)
        check(Number.isSafeInteger(b.revision)&&b.revision>=0&&['get','previous','put'].includes(b.mode))
        const head=()=>q('SELECT rev FROM snapshot_heads WHERE uid=? AND scope=?').get(u.id,scope)?.rev||0
        const prefix='snapshot:'+u.id+':'+scope+':'
        if(b.mode==='get'){
          const revision=head()
          return ok(revision===b.revision?{state:'same',revision}:{state:'data',revision,encrypted:read(prefix+revision)})
        }
        if(b.mode==='previous'){
          const rev=head()
          check(rev===b.revision&&rev>=2,'تغير الإصدار',409)
          return ok({state:'data',revision:rev-1,encrypted:read(prefix+(rev-1))})
        }
        check(typeof b.encrypted==='string'&&b.encrypted.length<=8000000&&/^OYO-ENC-1:[a-f0-9]{32}:[a-f0-9]{24}:[a-f0-9]{32,}$/.test(b.encrypted),'النسخة غير صالحة أو كبيرة')
        const revision=tx(()=>{
          const rev=head()
          if(rev!==b.revision)return -rev-1
          put(prefix+(rev+1),b.encrypted)
          if(rev>1)q('DELETE FROM parts WHERE k=?').run(prefix+(rev-1))
          q('INSERT OR REPLACE INTO snapshot_heads VALUES(?,?,?)').run(u.id,scope,rev+1)
          return rev+1
        })
        return ok(revision<0?{state:'conflict',revision:-revision-1}:{state:'saved',revision})
      }
      if(b.op==='archive'){
        check(['personal','business'].includes(b.scope))
        const latest=q('SELECT rev FROM ledgers WHERE uid=? AND scope=?').get(u.id,b.scope)?.rev||0
        const revision=Math.max(0,latest-(b.previous===true?1:0))
        if(!revision||b.known===revision)return ok({revision})
        return ok({revision,encrypted:read('sync:'+u.id+':'+b.scope+':'+revision)})
      }
      if(['download','upload'].includes(b.op)){
        check(['personal','business'].includes(b.scope))
        const get=()=>q('SELECT revision,encrypted FROM vault WHERE uid=? AND scope=?').get(u.id,b.scope)||{revision:0}
        if(b.op==='download'){
          const current=get()
          if(current.revision&&!current.encrypted)current.encrypted=read('vault:'+u.id+':'+b.scope)
          return ok(current)
        }
        check(typeof b.encrypted==='string'&&/^OYO-ENC-1:[a-f0-9]{32}:[a-f0-9]{24}:[a-f0-9]{32,}$/.test(b.encrypted))
        const revision=tx(()=>{
          const current=get()
          check(current.revision===b.revision,'توجد نسخة أحدث، نزّلها أولاً',409)
          q('INSERT OR REPLACE INTO vault VALUES(?,?,?,?)').run(u.id,b.scope,b.revision+1,'')
          put('vault:'+u.id+':'+b.scope,b.encrypted)
          return b.revision+1
        })
        return ok({revision})
      }
      check(false)
    }catch(e){if(!e.status)console.error('OYO op failed',e);res.statusCode=e.status||500;res.end(JSON.stringify({error:e.status?e.message:'تعذر إكمال الطلب'}))}
  }
}


