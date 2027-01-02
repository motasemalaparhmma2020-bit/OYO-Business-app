// OYO subscription & payments subsystem.
// Runs inside the existing Node service (core.mjs) and uses the same SQLite db.
import { randomBytes, createHash } from 'node:crypto'
import { Buffer } from 'node:buffer'

const hash = s => createHash('sha256').update(String(s)).digest('hex')

// Payment-proof validation matches the exchange system: a JPEG data URL only.
function imageProof(check, data) {
  check(typeof data === 'string' && data.length <= 2800000 && /^data:image\/jpeg;base64,[a-zA-Z0-9+/]+=*$/.test(data), 'صورة الإثبات غير صالحة')
  const b = Buffer.from(data.split(',')[1], 'base64')
  check(b.length > 10 && b.readUInt16BE() === 65496, 'صورة الإثبات غير صالحة')
  return b.length
}

// Prices in minor units (1/100 riyal). Kept in sync with the client app.
export const SEED_PLANS = [
  { code: 'basic', name: 'المحاسبي', flag: 'الأساس', m3: 250000, m6: 450000, m12: 800000, features: ['المحاسبة الكاملة', 'فواتير البيع والشراء', 'سندات القبض والصرف', 'المرتجعات والقيود اليومية', 'التقارير المالية'] },
  { code: 'pro', name: 'الاحترافي', flag: 'الأكثر طلباً', m3: 400000, m6: 720000, m12: 1200000, features: ['كل مزايا المحاسبي', 'المزامنة التلقائية بين المشتركين', 'القيد العكسي عند الموافقة', 'مشاركة السندات والفواتير'] },
  { code: 'premium', name: 'الشامل', flag: null, m3: 600000, m6: 1080000, m12: 1800000, features: ['كل مزايا الاحترافي', 'وكلاء AI يعملون دون إنترنت', 'الماسح الذكي للفواتير', 'دعم بأولوية'] }
]

export function initSubscriptionTables(db) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS sub_plans(
      code TEXT PRIMARY KEY, name TEXT NOT NULL, flag TEXT,
      m3 INTEGER NOT NULL, m6 INTEGER NOT NULL, m12 INTEGER NOT NULL,
      features TEXT NOT NULL DEFAULT '[]', active INTEGER NOT NULL DEFAULT 1
    );
    CREATE TABLE IF NOT EXISTS sub_requests(
      id TEXT PRIMARY KEY, uid TEXT NOT NULL REFERENCES users(id),
      plan TEXT NOT NULL, months INTEGER NOT NULL, price INTEGER NOT NULL,
      transfer TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '',
      status TEXT NOT NULL DEFAULT 'pending',
      reviewed_by TEXT, review_note TEXT, created INTEGER NOT NULL, changed INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS subscriptions(
      id TEXT PRIMARY KEY, uid TEXT NOT NULL REFERENCES users(id),
      plan TEXT NOT NULL, months INTEGER NOT NULL, price INTEGER NOT NULL,
      start INTEGER NOT NULL, end INTEGER NOT NULL,
      status TEXT NOT NULL DEFAULT 'active', created INTEGER NOT NULL, changed INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS sub_discounts(
      id TEXT PRIMARY KEY, uid TEXT, code TEXT UNIQUE, kind TEXT NOT NULL,
      value INTEGER NOT NULL, reason TEXT, expires INTEGER, active INTEGER NOT NULL DEFAULT 1,
      created_by TEXT, created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS admin_sessions(token TEXT PRIMARY KEY, expires INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS sub_proofs(
      request_id TEXT PRIMARY KEY REFERENCES sub_requests(id),
      digest TEXT NOT NULL, data TEXT NOT NULL, size INTEGER NOT NULL, created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS sub_audit(
      seq INTEGER PRIMARY KEY AUTOINCREMENT, actor TEXT, action TEXT,
      entity TEXT, entity_id TEXT, before TEXT, after TEXT, created INTEGER NOT NULL
    );
  `)
}

export function seedPlans(db) {
  const ins = db.prepare('INSERT OR IGNORE INTO sub_plans(code,name,flag,m3,m6,m12,features) VALUES(?,?,?,?,?,?,?)')
  for (const p of SEED_PLANS) ins.run(p.code, p.name, p.flag ?? null, p.m3, p.m6, p.m12, JSON.stringify(p.features))
}

const planPrice = (plan, months) => months === 3 ? plan.m3 : months === 6 ? plan.m6 : plan.m12
const endMs = (start, months) => start + Math.round(months * 30.44 * 86400000)

// ---- client ops ----
export function subPlans(q) {
  return q('SELECT code,name,flag,m3,m6,m12,features FROM sub_plans WHERE active=1 ORDER BY m12').all()
}

export function subSubmit(q, tx, check, u, b) {
  check(u, 'سجّل الدخول أولًا', 401)
  check([3, 6, 12].includes(b.months), 'مدة غير صالحة')
  const plan = q('SELECT * FROM sub_plans WHERE code=? AND active=1').get(String(b.plan || '').trim().toLowerCase())
  check(plan, 'باقة غير متاحة')
  const proof = typeof b.proof === 'string' ? b.proof.trim() : ''
  let proofDigest = null, proofSize = 0
  if (proof) {
    proofSize = imageProof(check, proof)
    proofDigest = hash(proof)
    check(!q('SELECT 1 FROM sub_proofs WHERE digest=?').get(proofDigest), 'سبق استخدام هذا الإثبات', 409)
  }
  const transfer = String(b.transfer || '').trim().slice(0, 120)
  if (transfer) {
    check(!q("SELECT 1 FROM sub_requests WHERE transfer=? AND status!='rejected'").get(transfer), 'سبق استخدام رقم الحوالة', 409)
    check(!q('SELECT 1 FROM admin_collections WHERE reference=?').get(transfer), 'رقم الحوالة مسجل مسبقًا', 409)
  }
  const id = 'SUB-' + randomBytes(4).toString('hex').toUpperCase()
  const now = Date.now()
  // Apply the most recent active discount belonging to this subscriber (or a general one).
  const disc = q(`SELECT * FROM sub_discounts WHERE active=1 AND (expires IS NULL OR expires>?)
    AND (uid=? OR uid IS NULL) ORDER BY CASE WHEN uid=? THEN 0 ELSE 1 END, created DESC LIMIT 1`)
    .get(now, u.id, u.id)
  let price = planPrice(plan, b.months)
  if (disc) {
    price = disc.kind === 'percent' ? Math.max(1, Math.round(price * (100 - disc.value) / 100)) : Math.max(1, price - disc.value)
  }
  tx(() => {
    q('INSERT INTO sub_requests(id,uid,plan,months,price,transfer,note,status,created,changed) VALUES(?,?,?,?,?,?,?,?,?,?)')
      .run(id, u.id, plan.code, b.months, price, transfer, String(b.note || '').slice(0, 500), 'pending', now, now)
    if (proof) q('INSERT INTO sub_proofs(request_id,digest,data,size,created) VALUES(?,?,?,?,?)')
      .run(id, proofDigest, proof, proofSize, now)
    q('INSERT INTO sub_audit(actor,action,entity,entity_id,before,after,created) VALUES(?,?,?,?,?,?,?)')
      .run(u.id, 'submit', 'sub_request', id, '', JSON.stringify({plan:plan.code,months:b.months,price,discount:disc?.id||null}), now)
  })
  return { id, status: 'pending' }
}

export function subStatus(q, check, u) {
  check(u, 'سجّل الدخول أولًا', 401)
  const request = q('SELECT * FROM sub_requests WHERE uid=? ORDER BY created DESC LIMIT 1').get(u.id)
  const subscription = q("SELECT * FROM subscriptions WHERE uid=? AND status='active' ORDER BY end DESC LIMIT 1").get(u.id)
  return { request: request || null, subscription: subscription || null }
}

// ---- admin auth ----
export function adminLogin(q, tx, check, adminSecret, b) {
  check(adminSecret, 'لوحة الإدارة غير مهيأة', 503)
  check(typeof b.secret === 'string' && b.secret === adminSecret, 'بيانات دخول غير صحيحة', 401)
  const token = randomBytes(32).toString('hex')
  const now = Date.now()
  tx(() => {
    q('DELETE FROM admin_sessions WHERE expires<=?').run(now)
    q('INSERT INTO admin_sessions VALUES(?,?)').run(hash(token), now + 12 * 3600 * 1000)
  })
  return { token }
}

export function admin(q, check, b) {
  const token = typeof b.adminToken === 'string' ? hash(b.adminToken) : ''
  const t = token
    ? (q('SELECT * FROM admin_sessions WHERE token=? AND expires>?').get(token, Date.now()) ||
       q(`SELECT s.* FROM admin_employee_sessions s JOIN admin_employees e ON e.id=s.employee_id
          WHERE s.token=? AND s.expires>? AND e.active=1`).get(token, Date.now()))
    : undefined
  check(t, 'جلسة الإدارة غير صالحة', 401)
  return t
}

export function adminRequests(q, check, b) {
  admin(q, check, b)
  return q(`SELECT r.*, u.phone, u.name,
    (SELECT COUNT(*) FROM sub_proofs p WHERE p.request_id=r.id) AS has_proof
    FROM sub_requests r JOIN users u ON u.id=r.uid ORDER BY r.created DESC`).all()
}

export function adminProof(q, check, b) {
  admin(q, check, b)
  const p = q('SELECT data FROM sub_proofs WHERE request_id=?').get(b.id)
  check(p, 'لا يوجد إثبات مرفق لهذا الطلب', 404)
  return { mime: 'image/jpeg', data: p.data }
}

export function adminDecide(q, tx, check, b, notifyFn, pushFn) {
  admin(q, check, b)
  const r = q('SELECT * FROM sub_requests WHERE id=?').get(b.id)
  check(r, 'طلب غير موجود')
  check(r.status === 'pending', 'الطلب عولج مسبقًا')
  check(['approved', 'rejected'].includes(b.action), 'إجراء غير صالح')
  const note = String(b.reviewNote || '')
  if (b.action === 'rejected') check(note.trim(), 'أدخل سبب الرفض')
  const now = Date.now()
  if (b.action === 'approved') {
    const months = [3, 6, 12].includes(b.months) ? b.months : r.months
    const plan = q('SELECT * FROM sub_plans WHERE code=? AND active=1').get(r.plan)
    check(plan, 'باقة غير متاحة')
    const price = r.price
    const id = 'SUB-' + randomBytes(4).toString('hex').toUpperCase()
    // Renewal policy ADM-04: keep the remaining period of the active subscription and add the new term.
    const active = q("SELECT * FROM subscriptions WHERE uid=? AND status='active' AND end>? ORDER BY end DESC LIMIT 1").get(r.uid, now)
    const start = active ? now : now
    const end = endMs(active && active.end > now ? active.end : now, months)
    tx(() => {
      q('UPDATE sub_requests SET status=?,reviewed_by=?,review_note=?,changed=? WHERE id=?')
        .run('approved', b.actor || 'admin', note, now, r.id)
      if (active) q("UPDATE subscriptions SET status='renewed',changed=? WHERE id=?").run(now, active.id)
      q('INSERT INTO subscriptions(id,uid,plan,months,price,start,end,status,created,changed) VALUES(?,?,?,?,?,?,?,?,?,?)')
        .run(id, r.uid, r.plan, months, price, start, end, 'active', now, now)
      q('INSERT INTO sub_audit(actor,action,entity,entity_id,before,after,created) VALUES(?,?,?,?,?,?,?)')
        .run(b.actor || 'admin', 'approve', 'sub_request', r.id, JSON.stringify({status:r.status}),
          JSON.stringify({status:'approved',subscription:id,end,preservedRemaining:!!active}), now)
    })
    pushFn?.('subApproved', r.uid)
  } else {
    tx(() => {
      q('UPDATE sub_requests SET status=?,reviewed_by=?,review_note=?,changed=? WHERE id=?')
        .run('rejected', b.actor || 'admin', note, now, r.id)
      q('INSERT INTO sub_audit(actor,action,entity,entity_id,before,after,reason,created) VALUES(?,?,?,?,?,?,?,?)')
        .run(b.actor || 'admin', 'reject', 'sub_request', r.id, JSON.stringify({status:r.status}),
          JSON.stringify({status:'rejected'}), note, now)
    })
    pushFn?.('subRejected', r.uid)
  }
  notifyFn?.(r.uid)
  return { ok: true }
}

export function adminSubscriptions(q, check, b) {
  admin(q, check, b)
  return q('SELECT s.*, u.phone, u.name FROM subscriptions s JOIN users u ON u.id=s.uid ORDER BY s.end DESC').all()
}

export function adminPlans(q, check, b) {
  admin(q, check, b)
  return q('SELECT * FROM sub_plans ORDER BY m12').all()
}

export function adminDiscounts(q, check, b) {
  admin(q, check, b)
  return q('SELECT * FROM sub_discounts ORDER BY created DESC').all()
}

export function adminPayments(q, check, b) {
  admin(q, check, b)
  return q("SELECT r.id, r.uid, u.phone, u.name, r.plan, r.months, r.price, r.transfer, r.status, r.created FROM sub_requests r JOIN users u ON u.id=r.uid WHERE r.status!='rejected' ORDER BY r.created DESC").all()
}

export function adminReports(q, check, b) {
  admin(q, check, b)
  const active = q("SELECT COUNT(*) c FROM subscriptions WHERE status='active' AND end>?").get(Date.now()).c
  const pending = q("SELECT COUNT(*) c FROM sub_requests WHERE status='pending'").get().c
  const revenue = q("SELECT COALESCE(SUM(price),0) s FROM subscriptions WHERE status='active' AND end>?").get(Date.now()).s
  const collected = q("SELECT COALESCE(SUM(amount),0) s FROM admin_collections WHERE status='approved'").get().s
  return { active, pending, revenue, collected }
}

// ---- admin CRUD ----
export function adminPlanUpsert(q, tx, check, b) {
  admin(q, check, b)
  const code = String(b.code || '').trim().toLowerCase()
  const name = String(b.name || '').trim()
  check(/^[a-z0-9_-]{2,24}$/.test(code), 'كود الباقة غير صالح (أحرف وأرقام وشرطات)')
  check(name && name.length <= 60, 'أدخل اسم الباقة')
  const m3 = Number(b.m3), m6 = Number(b.m6), m12 = Number(b.m12)
  check([m3, m6, m12].every(m => Number.isSafeInteger(m) && m >= 0 && m <= 1e9), 'أدخل أسعارًا صحيحة (بفلس الريال)')
  const features = Array.isArray(b.features) ? b.features.map(f => String(f).slice(0, 120)).slice(0, 20) : []
  const flag = String(b.flag || '').slice(0, 30) || null
  tx(() => {
    const exists = q('SELECT code FROM sub_plans WHERE code=?').get(code)
    if (exists) q('UPDATE sub_plans SET name=?,flag=?,m3=?,m6=?,m12=?,features=?,active=1 WHERE code=?')
      .run(name, flag, m3, m6, m12, JSON.stringify(features), code)
    else q('INSERT INTO sub_plans(code,name,flag,m3,m6,m12,features,active) VALUES(?,?,?,?,?,?,?,1)')
      .run(code, name, flag, m3, m6, m12, JSON.stringify(features))
  })
  return { ok: true }
}

export function adminPlanDelete(q, tx, check, b) {
  admin(q, check, b)
  tx(() => q('UPDATE sub_plans SET active=0 WHERE code=?').run(b.code))
  return { ok: true }
}

export function adminDiscountUpsert(q, tx, check, b) {
  admin(q, check, b)
  const kind = b.kind === 'percent' ? 'percent' : 'amount'
  const value = Number(b.value)
  check(Number.isSafeInteger(value) && value > 0 && (kind !== 'percent' || value <= 100), 'قيمة الخصم غير صالحة')
  const uid = String(b.uid || '').trim() || null
  const reason = String(b.reason || '').slice(0, 300)
  const now = Date.now()
  const id = 'DISC-' + randomBytes(4).toString('hex').toUpperCase()
  tx(() => q('INSERT INTO sub_discounts(id,uid,code,kind,value,reason,expires,active,created_by,created) VALUES(?,?,NULL,?,?,?,NULL,1,?,?)')
    .run(id, uid, kind, value, reason, 'admin', now))
  return { ok: true, id }
}

export function adminDiscountDelete(q, tx, check, b) {
  admin(q, check, b)
  tx(() => q('UPDATE sub_discounts SET active=0 WHERE id=?').run(b.id))
  return { ok: true }
}

export function adminSubscriptionEdit(q, tx, check, b) {
  admin(q, check, b)
  const s = q('SELECT * FROM subscriptions WHERE id=?').get(b.id)
  check(s, 'اشتراك غير موجود')
  if (b.action === 'cancel') {
    tx(() => q("UPDATE subscriptions SET status='cancelled', changed=? WHERE id=?").run(Date.now(), b.id))
    return { ok: true }
  }
  if (b.action === 'extend') {
    const addDays = Number(b.days)
    check(Number.isSafeInteger(addDays) && addDays > 0 && addDays <= 3660, 'أدخل عدد أيام صحيحًا للتمديد')
    const end = (s.end > Date.now() ? s.end : Date.now()) + addDays * 86400000
    tx(() => q("UPDATE subscriptions SET status='active', end=?, months=?, changed=? WHERE id=?")
      .run(end, s.months, Date.now(), b.id))
    return { ok: true, end }
  }
  check(false, 'إجراء غير صالح')
}

export function adminRequestDelete(q, tx, check, b) {
  admin(q, check, b)
  // ADM-00: financial records and payment proofs are never deleted.
  const r = q('SELECT * FROM sub_requests WHERE id=?').get(b.id)
  check(r, 'طلب غير موجود', 404)
  check(r.status === 'pending', 'لا يمكن حذف طلب معتمد أو مرفوض؛ السجلات المالية محمية', 409)
  tx(() => {
    q("UPDATE sub_requests SET status='cancelled',changed=? WHERE id=?").run(Date.now(), r.id)
    q('INSERT INTO sub_audit(actor,action,entity,entity_id,before,after,created) VALUES(?,?,?,?,?,?,?)')
      .run('admin', 'cancel_request', 'sub_request', r.id, JSON.stringify({status:r.status}), JSON.stringify({status:'cancelled'}), Date.now())
  })
  return { ok: true }
}
