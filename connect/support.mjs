// OYO in-app support subsystem (tickets + conversations, fully logged).
import { randomBytes } from 'node:crypto'
import { admin } from './subscriptions.mjs'

export function initSupportTables(db) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS support_tickets(
      id TEXT PRIMARY KEY, uid TEXT NOT NULL REFERENCES users(id),
      subject TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'open',
      created INTEGER NOT NULL, changed INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS support_messages(
      seq INTEGER PRIMARY KEY AUTOINCREMENT, ticket_id TEXT NOT NULL REFERENCES support_tickets(id),
      sender TEXT NOT NULL, body TEXT NOT NULL, created INTEGER NOT NULL
    );
  `)
}

// ---- client ops ----
export function supportTickets(q, check, u) {
  check(u, 'سجّل الدخول أولًا', 401)
  return q(`SELECT t.id, t.subject, t.status, t.created, t.changed,
    (SELECT m.body FROM support_messages m WHERE m.ticket_id=t.id ORDER BY m.seq DESC LIMIT 1) AS last
    FROM support_tickets t WHERE t.uid=? ORDER BY t.changed DESC`).all(u.id)
}

export function supportOpen(q, tx, check, u, b) {
  check(u, 'سجّل الدخول أولًا', 401)
  check(String(b.subject || '').trim(), 'أدخل موضوع المحادثة')
  check(String(b.body || '').trim(), 'أدخل رسالتك')
  const id = 'TKT-' + randomBytes(4).toString('hex').toUpperCase()
  const now = Date.now()
  tx(() => {
    q('INSERT INTO support_tickets(id,uid,subject,status,created,changed) VALUES(?,?,?,?,?,?)')
      .run(id, u.id, String(b.subject).slice(0, 200), 'open', now, now)
    q('INSERT INTO support_messages(ticket_id,sender,body,created) VALUES(?,?,?,?)')
      .run(id, 'client', String(b.body).slice(0, 2000), now)
  })
  return { id, status: 'open' }
}

export function supportMessages(q, check, u, b) {
  check(u, 'سجّل الدخول أولًا', 401)
  const t = q('SELECT * FROM support_tickets WHERE id=? AND uid=?').get(b.id, u.id)
  check(t, 'محادثة غير موجودة')
  return q('SELECT sender, body, created FROM support_messages WHERE ticket_id=? ORDER BY seq').all(b.id)
}

export function supportSend(q, tx, check, u, b) {
  check(u, 'سجّل الدخول أولًا', 401)
  check(String(b.body || '').trim(), 'اكتب رسالتك')
  const t = q('SELECT * FROM support_tickets WHERE id=? AND uid=?').get(b.id, u.id)
  check(t, 'محادثة غير موجودة')
  const now = Date.now()
  tx(() => {
    q('INSERT INTO support_messages(ticket_id,sender,body,created) VALUES(?,?,?,?)').run(b.id, 'client', String(b.body).slice(0, 2000), now)
    q('UPDATE support_tickets SET changed=? WHERE id=?').run(now, b.id)
  })
  return { ok: true }
}

// ---- admin ops ----
export function adminTickets(q, check, b) {
  admin(q, check, b)
  return q(`SELECT t.*, u.phone, u.name FROM support_tickets t JOIN users u ON u.id=t.uid ORDER BY t.changed DESC`).all()
}

export function adminSupportMessages(q, check, b) {
  admin(q, check, b)
  return q('SELECT sender, body, created FROM support_messages WHERE ticket_id=? ORDER BY seq').all(b.id)
}

export function adminSupportReply(q, tx, check, b, notifyFn, pushFn) {
  admin(q, check, b)
  check(String(b.body || '').trim(), 'اكتب ردك')
  const t = q('SELECT * FROM support_tickets WHERE id=?').get(b.id)
  check(t, 'محادثة غير موجودة')
  const now = Date.now()
  tx(() => {
    q('INSERT INTO support_messages(ticket_id,sender,body,created) VALUES(?,?,?,?)').run(b.id, 'admin', String(b.body).slice(0, 2000), now)
    q('UPDATE support_tickets SET changed=? WHERE id=?').run(now, b.id)
  })
  pushFn?.('supportReply', t.uid)
  notifyFn?.(t.uid)
  return { ok: true }
}

export function adminSupportClose(q, tx, check, b) {
  admin(q, check, b)
  const t = q('SELECT * FROM support_tickets WHERE id=?').get(b.id)
  check(t, 'محادثة غير موجودة')
  const status = b.status === 'closed' ? 'closed' : 'open'
  tx(() => q('UPDATE support_tickets SET status=?, changed=? WHERE id=?').run(status, Date.now(), b.id))
  return { ok: true }
}
