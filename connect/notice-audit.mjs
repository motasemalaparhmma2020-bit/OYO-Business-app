import {DatabaseSync} from 'node:sqlite'

// OYO-NOTICE-07: which accepted notices were booked by the receiver before the mirror fix?
// Every accepted notice is a candidate: the old screen booked the sender's own side for both
// types (receipt -> RECEIPT, payment -> PAYMENT) and always against a CUSTOMER contact, with the
// cash fund hard-coded. A payment therefore usually failed silently; a receipt posted inverted.
//
// The old client read the flag as `content != "false"`, so the value may be a JSON boolean
// (true/false), a string ("true"/"false") or missing (missing counted as a receipt).
// SQLite's json_extract returns 1/0 for JSON booleans, so a plain `= 'true'` misses them.
export const AFFECTED_SQL = `
SELECT id, fromUid, toUid, fromPhone, toPhone, created, changed, payload
FROM notices
WHERE status='accepted'
ORDER BY created`

export function senderSide(payload) {
  const raw = payload && Object.prototype.hasOwnProperty.call(payload, 'receipt') ? payload.receipt : true
  if (typeof raw === 'string') return raw.trim().toLowerCase() === 'false' ? 'payment' : 'receipt'
  if (raw === false || raw === 0) return 'payment'
  return 'receipt'
}

export function classify(row) {
  const payload = (() => { try { return JSON.parse(row.payload) } catch { return {} } })()
  const side = senderSide(payload)
  return {
    id: row.id,
    fromPhone: row.fromPhone || '',
    toPhone: row.toPhone || '',
    acceptedAt: row.changed || row.created,
    amount: Number(payload.amount) || 0,
    label: payload.label || (side === 'receipt' ? 'سند قبض' : 'سند صرف'),
    senderSide: side,
    receiverBooked: side === 'receipt' ? 'RECEIPT' : 'PAYMENT', // what the old screen attempted
    receiverShouldBook: side === 'receipt' ? 'PAYMENT' : 'RECEIPT',
    // What to look for in the receiver's local book under the voucher id NV-<notice id>.
    localVoucherId: 'NV-' + row.id,
  }
}

export function auditNotices(db) {
  const rows = db.prepare(AFFECTED_SQL).all()
  const items = rows.map(classify)
  return {
    total: items.length,
    receipts: items.filter(i => i.senderSide === 'receipt').length,
    payments: items.filter(i => i.senderSide === 'payment').length,
    items,
  }
}

if (import.meta.main) {
  const path = process.argv[2]
  if (!path) { console.error('usage: node connect/notice-audit.mjs <sqlite-path>'); process.exit(2) }
  const db = new DatabaseSync(path, {readOnly: true})
  try { console.log(JSON.stringify(auditNotices(db), null, 2)) } finally { db.close() }
}
