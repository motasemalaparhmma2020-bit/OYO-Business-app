// Shared pure reporting helpers. All network amounts are whole YER.
const directions = Object.freeze({pay: 1n, sale: 1n, receive: -1n, buy: -1n})
const labels = Object.freeze({pay: 'صرف', sale: 'بيع آجل', receive: 'قبض', buy: 'شراء آجل'})
function dateBoundary(value) {
  if (value === '') return null
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) throw Error('تاريخ غير صالح')
  const ms = Date.parse(value + 'T00:00:00.000+03:00')
  if (!Number.isFinite(ms) || new Date(ms + 10800000).toISOString().slice(0, 10) !== value) throw Error('تاريخ غير صالح')
  return ms
}
export function statementReport(rows, from = '', to = '') {
  const start = dateBoundary(from), end = dateBoundary(to)
  if (start !== null && end !== null && start > end) throw Error('تاريخ البداية بعد النهاية')
  let opening = 0n, movement = 0n, debit = 0n, credit = 0n
  const selected = []
  for (const row of rows) {
    if (!Object.hasOwn(directions, row.kind) || !Number.isSafeInteger(row.amount) || row.amount <= 0 || !Number.isSafeInteger(row.at) || row.at < 0 || row.at > 8640000000000000) throw Error('بيانات كشف غير صالحة')
    const amount = BigInt(row.amount), delta = amount * directions[row.kind]
    if (start !== null && row.at < start) { opening += delta; continue }
    if (end !== null && row.at >= end + 86400000) continue
    if (delta > 0n) debit += amount; else credit += amount
    movement += delta
    selected.push(row)
  }
  return {rows: selected, opening, movement, debit, credit, closing: opening + movement}
}
function cell(value) {
  const text = String(value)
  // Protect spreadsheet consumers against formulas, even if a future identifier format changes.
  const safe = /^[\s\u0000-\u001f]*[=+\-@]/.test(text) ? "'" + text : text
  return '"' + safe.replaceAll('"', '""') + '"'
}
export function statementCsv(report) {
  const lines = [['رقم المستند', 'التاريخ UTC', 'النوع', 'المبلغ', 'العملة']]
  for (const row of report.rows) lines.push([row.doc, new Date(row.at).toISOString(), labels[row.kind], row.amount, 'YER'])
  // Negative values in trusted numeric summary fields are emitted as numeric values, not formulas.
  const summary = [['رصيد التبادل قبل الفترة', report.opening], ['حركة تزيد المستحق لك', report.debit], ['حركة تخفض المستحق لك', report.credit], ['صافي حركة الفترة', report.movement], ['رصيد التبادل حتى نهاية الفترة', report.closing]]
  return '\ufeff' + [...lines.map(line => line.map(cell).join(',')), ...summary.map(([name, value]) => [cell(name), '', '', value.toString(), cell('YER')].join(','))].join('\r\n') + '\r\n'
}
