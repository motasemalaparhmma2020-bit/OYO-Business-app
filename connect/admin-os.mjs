// OYO Admin OS V1.0 — server-side administration, RBAC, collections and audit.
// Additive module: runs on the same Durable Object SQLite as core.mjs and subscriptions.mjs.
// Never drops, deletes or migrates existing subscriber books, vouchers or proofs.
import {randomBytes,createHash,randomUUID,timingSafeEqual} from 'node:crypto'
import {Buffer} from 'node:buffer'
import {admin as adminSession} from './subscriptions.mjs'

const hash=s=>createHash('sha256').update(String(s)).digest('hex')
const now=()=>Date.now()
const text=(v,max)=>typeof v==='string'&&v.trim()&&v.trim().length<=max?v.trim():null
const amount=v=>Number.isSafeInteger(v)&&v>0&&v<=1e12

export const ROLE_DEFAULTS={
  owner:['*'],
  operations:['view.subscribers','view.requests','view.collections','record.collection','view.support','reply.support','view.audit.limited'],
  collector:['view.subscribers','view.requests','view.collections','record.collection','view.proof','match.collection','view.audit.limited'],
  support:['view.subscribers.limited','view.support','reply.support','close.support'],
  accountant:['view.subscribers','view.collections','view.requests','view.proof','record.collection','view.finance','record.expense','view.audit.limited']
}
export const PERMISSION_KEYS=[
  'view.subscribers','view.subscribers.limited','edit.subscribers','create.subscriber','view.requests',
  'view.proof','decide.request','record.collection','match.collection','approve.collection',
  'view.packages','edit.packages','edit.discounts','view.finance','record.expense',
  'view.reports','view.support','reply.support','close.support','manage.employees',
  'manage.permissions','manage.backup','view.audit','view.audit.limited'
]

export function initAdminTables(db){
  db.exec(`
    CREATE TABLE IF NOT EXISTS admin_roles(role TEXT PRIMARY KEY,permissions TEXT NOT NULL,active INTEGER NOT NULL DEFAULT 1,changed INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS admin_employees(
      id TEXT PRIMARY KEY,username TEXT UNIQUE NOT NULL,name TEXT NOT NULL,phone TEXT,
      role TEXT NOT NULL,active INTEGER NOT NULL DEFAULT 1,salt TEXT NOT NULL,pass TEXT NOT NULL,
      created_by TEXT,created INTEGER NOT NULL,changed INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS admin_employee_sessions(
      token TEXT PRIMARY KEY,employee_id TEXT NOT NULL REFERENCES admin_employees(id),
      role TEXT NOT NULL,expires INTEGER NOT NULL,created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS admin_audit(
      seq INTEGER PRIMARY KEY AUTOINCREMENT,actor TEXT NOT NULL,actor_role TEXT NOT NULL,
      action TEXT NOT NULL,entity TEXT NOT NULL,entity_id TEXT,before TEXT,after TEXT,
      reason TEXT,created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS admin_collections(
      id TEXT PRIMARY KEY,request_id TEXT,uid TEXT,plan TEXT,months INTEGER,
      amount INTEGER NOT NULL,reference TEXT NOT NULL,method TEXT NOT NULL DEFAULT 'bank',
      status TEXT NOT NULL DEFAULT 'recorded',recorded_by TEXT NOT NULL,matched_by TEXT,
      approved_by TEXT,note TEXT,created INTEGER NOT NULL,changed INTEGER NOT NULL,
      UNIQUE(reference)
    );
    CREATE TABLE IF NOT EXISTS admin_expenses(
      id TEXT PRIMARY KEY,kind TEXT NOT NULL,amount INTEGER NOT NULL,fund TEXT NOT NULL,
      note TEXT NOT NULL DEFAULT '',proof TEXT,created_by TEXT NOT NULL,created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS admin_funds(name TEXT PRIMARY KEY,balance INTEGER NOT NULL DEFAULT 0,changed INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS admin_settings(k TEXT PRIMARY KEY,v TEXT NOT NULL,changed INTEGER NOT NULL);
  `)
  const t=now()
  const ins=db.prepare('INSERT OR IGNORE INTO admin_roles(role,permissions,active,changed) VALUES(?,?,1,?)')
  for(const [role,perms] of Object.entries(ROLE_DEFAULTS))ins.run(role,JSON.stringify(perms),t)
  const fund=db.prepare('INSERT OR IGNORE INTO admin_funds(name,balance,changed) VALUES(?,0,?)')
  for(const f of ['الصندوق الرئيسي','الحساب البنكي','جيب','محفظة'])fund.run(f,t)
}

async function hashPass(password,salt){
  const key=await crypto.subtle.importKey('raw',new TextEncoder().encode(password),'PBKDF2',false,['deriveBits'])
  const bits=new Uint8Array(await crypto.subtle.deriveBits({name:'PBKDF2',salt:Buffer.from(salt,'hex'),iterations:120000,hash:'SHA-256'},key,256))
  return Buffer.from(bits).toString('base64')
}
function safeEq(a,b){
  const x=Buffer.from(String(a)),y=Buffer.from(String(b))
  return x.length===y.length&&timingSafeEqual(x,y)
}
function audit(q,actor,role,action,entity,entityId,before,after,reason=''){
  q('INSERT INTO admin_audit(actor,actor_role,action,entity,entity_id,before,after,reason,created) VALUES(?,?,?,?,?,?,?,?,?)')
    .run(actor,role,action,entity,entityId||'',before?JSON.stringify(before):'',after?JSON.stringify(after):'',String(reason||'').slice(0,300),now())
}
function auth(q,check,b){
  const token=typeof b.adminToken==='string'?b.adminToken:''
  check(token,'جلسة الإدارة غير صالحة',401)
  const owner=q('SELECT * FROM admin_sessions WHERE token=? AND expires>?').get(hash(token),now())
  if(owner)return {actor:'owner',role:'owner',isOwner:true,token}
  const emp=q(`SELECT e.id,e.name,e.role,e.active,s.expires FROM admin_employee_sessions s
    JOIN admin_employees e ON e.id=s.employee_id WHERE s.token=? AND s.expires>?`).get(hash(token),now())
  check(emp&&emp.active,'جلسة الإدارة غير صالحة',401)
  return {actor:emp.id,role:emp.role,name:emp.name,isOwner:false,token}
}
function perms(q,role){
  const row=q('SELECT permissions FROM admin_roles WHERE role=? AND active=1').get(role)
  if(!row)return []
  return JSON.parse(row.permissions)
}
function can(q,session,key){
  if(session.role==='owner')return true
  const p=perms(q,session.role)
  return p.includes('*')||p.includes(key)
}
function requireAuth(q,check,b,key){
  const s=auth(q,check,b)
  if(key)check(can(q,s,key),'لا تملك صلاحية هذه العملية',403)
  return s
}
export const requireAdmin=requireAuth
function actorLabel(q,s){
  if(s.isOwner)return 'المالك'
  return q('SELECT name FROM admin_employees WHERE id=?').get(s.actor)?.name||s.actor
}

export async function adminOs(q,tx,check,b,ctx={}){
  const op=b.op
  // ---- Authentication (owner secret or employee credentials) ----
  if(op==='adm.login'){
    const secret=process.env.OYO_ADMIN_SECRET||''
    const username=text(b.username,60)
    check(secret,'لوحة الإدارة غير مهيأة؛ اضبط OYO_ADMIN_SECRET',503)
    const key=typeof b.secret==='string'?b.secret:(typeof b.password==='string'?b.password:'')
    // Owner may sign in with an empty username or with the owner alias (MOTASEM / owner / admin).
    const ownerAlias=!username||['motasem','owner','admin'].includes(username.toLowerCase())
    if(ownerAlias&&safeEq(key,secret)){
      const token=randomBytes(32).toString('hex')
      tx(()=>{
        q('DELETE FROM admin_sessions WHERE expires<=?').run(now())
        q('INSERT INTO admin_sessions VALUES(?,?)').run(hash(token),now()+12*3600000)
      })
      audit(q,'owner','owner','login','session','owner')
      return {token,role:'owner',name:'معتصم الأهدل'}
    }
    if(username){
      const e=q('SELECT * FROM admin_employees WHERE username=? AND active=1').get(username.toLowerCase())
      check(e&&typeof b.password==='string'&&safeEq(await hashPass(b.password,e.salt),e.pass),'بيانات دخول غير صحيحة',401)
      const token=randomBytes(32).toString('hex')
      tx(()=>{
        q('DELETE FROM admin_employee_sessions WHERE expires<=?').run(now())
        q('INSERT INTO admin_employee_sessions VALUES(?,?,?,?,?)').run(hash(token),e.id,e.role,now()+12*3600000,now())
      })
      audit(q,e.id,e.role,'login','session',e.id,null,{name:e.name})
      return {token,role:e.role,name:e.name}
    }
    check(false,'بيانات دخول غير صحيحة',401)
    const token=randomBytes(32).toString('hex')
    tx(()=>{
      q('DELETE FROM admin_sessions WHERE expires<=?').run(now())
      q('INSERT INTO admin_sessions VALUES(?,?)').run(hash(token),now()+12*3600000)
    })
    audit(q,'owner','owner','login','session','owner')
    return {token,role:'owner',name:'المالك'}
  }
  if(op==='adm.logout'){
    const s=auth(q,check,b)
    tx(()=>{
      if(s.isOwner)q('DELETE FROM admin_sessions WHERE token=?').run(hash(s.token))
      else q('DELETE FROM admin_employee_sessions WHERE token=?').run(hash(s.token))
    })
    audit(q,s.actor,s.role,'logout','session',s.actor)
    return {ok:true}
  }
  if(op==='adm.me'){
    const s=auth(q,check,b)
    return {actor:s.actor,role:s.role,name:s.name||actorLabel(q,s),isOwner:s.isOwner,permissions:perms(q,s.role)}
  }

  // ---- Dashboard (real server aggregates) ----
  if(op==='adm.dashboard'){
    requireAuth(q,check,b)
    const monthStart=new Date();monthStart.setDate(1);monthStart.setHours(0,0,0,0)
    const ms=monthStart.getTime()
    const active=q("SELECT COUNT(*) c FROM subscriptions WHERE status='active' AND end>?").get(ms).c
    const pending=q("SELECT COUNT(*) c FROM sub_requests WHERE status='pending'").get().c
    const expiring=q("SELECT COUNT(*) c FROM subscriptions WHERE status='active' AND end>? AND end<=?").get(ms,ms+30*86400000).c
    const collected=q("SELECT COALESCE(SUM(amount),0) s FROM admin_collections WHERE status='approved' AND created>=?").get(ms).s
    const expenses=q("SELECT COALESCE(SUM(amount),0) s FROM admin_expenses WHERE created>=?").get(ms).s
    const openTickets=q("SELECT COUNT(*) c FROM support_tickets WHERE status!='closed'").get().c
    const review=q("SELECT COUNT(*) c FROM admin_collections WHERE status IN ('recorded','matched')").get().c
    return {active,pending,expiring,collected,expenses,net:collected-expenses,openTickets,review}
  }

  // ---- Subscribers CRM ----
  if(op==='adm.subscribers'){
    requireAuth(q,check,b,'view.subscribers')
    const term=text(b.q,80)||''
    const status=b.status||'all'
    const rows=q(`SELECT u.id,u.phone,u.name,u.kind,u.shop_name,u.owner_name,u.activity,u.governorate,
      (SELECT s.plan FROM subscriptions s WHERE s.uid=u.id AND s.status='active' AND s.end>? ORDER BY s.end DESC LIMIT 1) AS plan,
      (SELECT s.end FROM subscriptions s WHERE s.uid=u.id AND s.status='active' AND s.end>? ORDER BY s.end DESC LIMIT 1) AS end,
      (SELECT s.price FROM subscriptions s WHERE s.uid=u.id AND s.status='active' AND s.end>? ORDER BY s.end DESC LIMIT 1) AS price,
      (SELECT COUNT(*) FROM subscriptions s WHERE s.uid=u.id AND s.status='active' AND s.end>?) AS activeSubs
      FROM users u WHERE (?='' OR u.phone LIKE ? OR u.name LIKE ? OR u.shop_name LIKE ? OR u.id LIKE ?)
      ORDER BY u.name LIMIT 200`).all(now(),now(),now(),now(),term,'%'+term+'%','%'+term+'%','%'+term+'%','%'+term+'%')
    return rows.filter(r=>status==='all'||(status==='active'?r.activeSubs>0:status==='stopped'?r.activeSubs===0:true))
  }
  if(op==='adm.subscriber'){
    const s=requireAuth(q,check,b,'view.subscribers')
    check(typeof b.id==='string','معرّف المشترك مطلوب')
    const u=q('SELECT * FROM users WHERE id=?').get(b.id)
    check(u,'المشترك غير موجود',404)
    return {user:u,subscriptions:q('SELECT * FROM subscriptions WHERE uid=? ORDER BY created DESC').all(b.id),
      requests:q('SELECT * FROM sub_requests WHERE uid=? ORDER BY created DESC').all(b.id),
      collections:q('SELECT * FROM admin_collections WHERE uid=? ORDER BY created DESC').all(b.id),
      tickets:q('SELECT * FROM support_tickets WHERE uid=? ORDER BY created DESC').all(b.id),
      actor:s.actor}
  }
  if(op==='adm.subscriberSave'){
    const s=requireAuth(q,check,b,'edit.subscribers')
    const id=text(b.id,64)
    const name=text(b.name,70),phone=text(b.phone,30)
    check(name&&/^\+967\d{9}$/.test(phone),'أدخل الاسم ورقمًا يمنيًا صحيحًا')
    const shop=text(b.shopName,80)||'',gov=text(b.governorate,40)||'',activity=text(b.activity,80)||''
    tx(()=>{
      if(id){
        const old=q('SELECT * FROM users WHERE id=?').get(id)
        check(old,'المشترك غير موجود',404)
        q('UPDATE users SET name=?,phone=?,shop_name=?,governorate=?,activity=? WHERE id=?').run(name,phone,shop,gov,activity,id)
        audit(q,s.actor,s.role,'subscriber.update','subscriber',id,old,{name,phone,shop,gov,activity})
      }else{
        const newId=randomUUID()
        check(!q('SELECT id FROM users WHERE phone=?').get(phone),'الهاتف مسجل مسبقًا',409)
        q('INSERT INTO users(id,phone,name,kind,shop_name,governorate,activity) VALUES(?,?,?,?,?,?,?)')
          .run(newId,phone,name,'shop',shop,gov,activity)
        audit(q,s.actor,s.role,'subscriber.create','subscriber',newId,null,{name,phone,shop})
      }
    })
    return {ok:true}
  }

  // ---- Collections: separated recording, matching and final approval ----
  if(op==='adm.collections'){
    requireAuth(q,check,b,'view.collections')
    const filter=b.status||'all'
    return q(`SELECT c.*,u.name,u.phone FROM admin_collections c LEFT JOIN users u ON u.id=c.uid
      WHERE (?='all' OR c.status=?) ORDER BY c.created DESC LIMIT 200`).all(filter,filter)
  }
  if(op==='adm.collectionRecord'){
    const s=requireAuth(q,check,b,'record.collection')
    const uid=text(b.uid,64),reference=text(b.reference,60),amt=Number(b.amount)
    check(uid&&q('SELECT id FROM users WHERE id=?').get(uid),'اختر المشترك',400)
    check(reference&&/^[A-Za-z0-9-]{5,60}$/.test(reference),'أدخل رقم الحوالة أو المرجع',400)
    check(amount(amt),'مبلغ غير صالح')
    check(!q('SELECT id FROM admin_collections WHERE reference=?').get(reference),'المرجع مسجل مسبقًا',409)
    const checkRef=q('SELECT 1 FROM sub_requests WHERE transfer=? AND status!=\'rejected\'').get(reference)
    check(!checkRef,'هذه الحوالة مرتبطة بطلب اشتراك قائم',409)
    const id='COL-'+randomBytes(4).toString('hex').toUpperCase()
    tx(()=>{
      q('INSERT INTO admin_collections(id,uid,plan,months,amount,reference,method,status,recorded_by,note,created,changed) VALUES(?,?,?,?,?,?,?,\'recorded\',?,?,?,?)')
        .run(id,uid,text(b.plan,24),Number(b.months)||null,amt,reference,text(b.method,20)||'bank',s.actor,text(b.note,300)||'',now(),now())
      audit(q,s.actor,s.role,'collection.record','collection',id,null,{amount:amt,reference})
    })
    return {ok:true,id,status:'recorded'}
  }
  if(op==='adm.collectionMatch'){
    const s=requireAuth(q,check,b,'match.collection')
    const c=q('SELECT * FROM admin_collections WHERE id=?').get(b.id)
    check(c&&c.status==='recorded','لا يمكن مطابقة هذا التحصيل',409)
    tx(()=>{
      q("UPDATE admin_collections SET status='matched',matched_by=?,changed=? WHERE id=?").run(s.actor,now(),c.id)
      audit(q,s.actor,s.role,'collection.match','collection',c.id,{status:c.status},{status:'matched'})
    })
    return {ok:true}
  }
  if(op==='adm.collectionApprove'){
    const s=requireAuth(q,check,b,'approve.collection')
    const c=q('SELECT * FROM admin_collections WHERE id=?').get(b.id)
    check(c&&c.status==='matched','يجب مطابقة التحصيل قبل الاعتماد',409)
    check(c.recorded_by!==s.actor&&c.matched_by!==s.actor,'لا يجوز اعتماد تحصيل سجلته أو طابقته بنفسك',403)
    const fund=text(b.fund,40)||'الصندوق الرئيسي'
    tx(()=>{
      q("UPDATE admin_collections SET status='approved',approved_by=?,changed=? WHERE id=?").run(s.actor,now(),c.id)
      q('UPDATE admin_funds SET balance=balance+?,changed=? WHERE name=?').run(c.amount,now(),fund)
      audit(q,s.actor,s.role,'collection.approve','collection',c.id,{status:c.status},{status:'approved',fund,amount:c.amount})
    })
    ctx.push?.('collectionApproved',c.uid)
    return {ok:true}
  }
  if(op==='adm.collectionReject'){
    const s=requireAuth(q,check,b,'approve.collection')
    const reason=text(b.reason,200)
    check(reason,'أدخل سبب الرفض')
    const c=q('SELECT * FROM admin_collections WHERE id=?').get(b.id)
    check(c&&['recorded','matched'].includes(c.status),'لا يمكن رفض هذا التحصيل',409)
    tx(()=>{
      q("UPDATE admin_collections SET status='rejected',approved_by=?,note=?,changed=? WHERE id=?").run(s.actor,reason,now(),c.id)
      audit(q,s.actor,s.role,'collection.reject','collection',c.id,{status:c.status},{status:'rejected'},reason)
    })
    return {ok:true}
  }

  // ---- Packages & Discounts ----
  if(op==='adm.packages'){requireAuth(q,check,b,'view.packages');return q('SELECT * FROM sub_plans ORDER BY active DESC,m12').all()}
  if(op==='adm.packageToggle'){
    const s=requireAuth(q,check,b,'edit.packages')
    const p=q('SELECT * FROM sub_plans WHERE code=?').get(b.code)
    check(p,'الباقة غير موجودة',404)
    const active=p.active?0:1
    tx(()=>{
      q('UPDATE sub_plans SET active=? WHERE code=?').run(active,p.code)
      audit(q,s.actor,s.role,'package.toggle','package',p.code,{active:p.active},{active})
    })
    return {ok:true,active}
  }
  if(op==='adm.discounts'){requireAuth(q,check,b,'edit.discounts');return q('SELECT * FROM sub_discounts ORDER BY created DESC').all()}

  // ---- Employees, Roles & Permissions ----
  if(op==='adm.employees'){
    requireAuth(q,check,b,'manage.employees')
    return q('SELECT id,username,name,phone,role,active,created,changed FROM admin_employees ORDER BY created DESC').all()
  }
  if(op==='adm.roles'){requireAuth(q,check,b,'manage.permissions');return q('SELECT * FROM admin_roles ORDER BY role').all()}
  if(op==='adm.employeeUpsert'){
    const s=requireAuth(q,check,b,'manage.employees')
    const username=text(b.username,40)?.toLowerCase(),name=text(b.name,70),role=text(b.role,30)
    check(username&&/^[a-z0-9._-]{3,40}$/.test(username),'اسم المستخدم يجب أن يكون ٣ أحرف أو أكثر',400)
    check(name&&q('SELECT role FROM admin_roles WHERE role=? AND active=1').get(role),'بيانات الموظف غير صالحة',400)
    check(typeof b.password==='string'&&b.password.length>=8,'كلمة المرور ٨ أحرف على الأقل',400)
    const salt=randomBytes(16).toString('hex'),pass=await hashPass(b.password,salt)
    const existing=q('SELECT id FROM admin_employees WHERE username=?').get(username)
    tx(()=>{
      if(existing){
        q('UPDATE admin_employees SET name=?,role=?,active=?,salt=?,pass=?,changed=? WHERE id=?')
          .run(name,role,b.active===false?0:1,salt,pass,now(),existing.id)
        audit(q,s.actor,s.role,'employee.update','employee',existing.id,null,{username,name,role})
      }else{
        const id=randomUUID()
        q('INSERT INTO admin_employees(id,username,name,phone,role,active,salt,pass,created_by,created,changed) VALUES(?,?,?,?,?,?,?,?,?,?,?)')
          .run(id,username,name,text(b.phone,30)||'',role,b.active===false?0:1,salt,pass,s.actor,now(),now())
        audit(q,s.actor,s.role,'employee.create','employee',id,null,{username,name,role})
      }
    })
    return {ok:true}
  }
  if(op==='adm.employeeDelete'){
    const s=requireAuth(q,check,b,'manage.employees')
    const e=q('SELECT * FROM admin_employees WHERE id=?').get(b.id)
    check(e,'الموظف غير موجود',404)
    tx(()=>{
      q('UPDATE admin_employees SET active=0,changed=? WHERE id=?').run(now(),e.id)
      q('DELETE FROM admin_employee_sessions WHERE employee_id=?').run(e.id)
      q('DELETE FROM passes WHERE actor=?').run(e.id)
      audit(q,s.actor,s.role,'employee.disable','employee',e.id,{active:e.active},{active:0})
    })
    return {ok:true}
  }
  if(op==='adm.roleSave'){
    const s=requireAuth(q,check,b,'manage.permissions')
    const role=text(b.role,30)
    check(role&&role!=='owner'&&q('SELECT role FROM admin_roles WHERE role=?').get(role),'دور غير صالح',400)
    check(Array.isArray(b.permissions)&&b.permissions.every(k=>PERMISSION_KEYS.includes(k)),'صلاحية غير معروفة',400)
    const old=q('SELECT permissions FROM admin_roles WHERE role=?').get(role)
    tx(()=>{
      q('UPDATE admin_roles SET permissions=?,changed=? WHERE role=?').run(JSON.stringify(b.permissions),now(),role)
      audit(q,s.actor,s.role,'role.permissions','role',role,JSON.parse(old.permissions),b.permissions)
    })
    return {ok:true}
  }

  // ---- Internal finance ----
  if(op==='adm.expenses'){
    requireAuth(q,check,b,'view.finance')
    return q('SELECT id,kind,amount,fund,note,created_by,created,(proof IS NOT NULL) AS has_proof FROM admin_expenses ORDER BY created DESC LIMIT 200').all()
  }
  if(op==='adm.expenseProof'){
    requireAuth(q,check,b,'view.finance')
    const e=q('SELECT proof FROM admin_expenses WHERE id=?').get(b.id)
    check(e&&e.proof,'لا يوجد إثبات مرفق',404)
    return {data:e.proof}
  }
  if(op==='adm.expenseAdd'){
    const s=requireAuth(q,check,b,'record.expense')
    const amt=Number(b.amount),kind=text(b.kind,60),fund=text(b.fund,40)||'الصندوق الرئيسي'
    check(kind&&amount(amt),'أدخل نوع المصروف ومبلغًا صحيحًا')
    const proof=typeof b.proof==='string'&&b.proof.startsWith('data:image/jpeg;base64,')&&b.proof.length<=2800000?b.proof:null
    const id='EXP-'+randomBytes(4).toString('hex').toUpperCase()
    tx(()=>{
      q('INSERT INTO admin_expenses(id,kind,amount,fund,note,proof,created_by,created) VALUES(?,?,?,?,?,?,?,?)')
        .run(id,kind,amt,fund,text(b.note,300)||'',proof,s.actor,now())
      q('UPDATE admin_funds SET balance=balance-?,changed=? WHERE name=?').run(amt,now(),fund)
      audit(q,s.actor,s.role,'expense.record','expense',id,null,{kind,amount:amt,fund})
    })
    return {ok:true,id}
  }
  if(op==='adm.funds'){requireAuth(q,check,b,'view.finance');return q('SELECT * FROM admin_funds ORDER BY name').all()}

  // ---- Read-only audit log ----
  if(op==='adm.audit'){
    requireAuth(q,check,b,'view.audit')
    const filter=text(b.entity,30)
    return q(`SELECT * FROM admin_audit WHERE (?='' OR entity=?) ORDER BY seq DESC LIMIT 200`).all(filter||'',filter||'')
  }

  // ---- Reports (confirmed cash vs earned revenue) ----
  if(op==='adm.reports'){
    requireAuth(q,check,b,'view.reports')
    const collected=q("SELECT COALESCE(SUM(amount),0) s FROM admin_collections WHERE status='approved'").get().s
    const active=q("SELECT COUNT(*) c,COALESCE(SUM(price),0) s FROM subscriptions WHERE status='active' AND end>?").get(now())
    const expired=q("SELECT COUNT(*) c FROM subscriptions WHERE status='cancelled' OR end<=?").get(now()).c
    const expenses=q('SELECT COALESCE(SUM(amount),0) s FROM admin_expenses').get().s
    return {collectedCash:collected,mrr:active.s,arr:active.s*12,active:active.c,expired,expenses,net:collected-expenses}
  }

  // ---- Settings / feature flags ----
  if(op==='adm.settings'){requireAuth(q,check,b,'view.reports');return q('SELECT * FROM admin_settings ORDER BY k').all()}
  if(op==='adm.settingSave'){
    const s=requireAuth(q,check,b,'manage.backup')
    const k=text(b.k,40),v=text(b.v,200)
    check(k&&v,'إعداد غير صالح')
    tx(()=>{
      q('INSERT OR REPLACE INTO admin_settings VALUES(?,?,?)').run(k,v,now())
      audit(q,s.actor,s.role,'setting.save','setting',k,null,{v})
    })
    return {ok:true}
  }
  return undefined
}
