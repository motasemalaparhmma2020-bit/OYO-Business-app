import assert from 'node:assert/strict'
import {statementReport, statementCsv} from './statement.mjs'
const at = s => Date.parse(s)
const rows = [
  {doc:'old', kind:'sale', amount:100000, at:at('2026-12-14T20:59:59Z')},
  {doc:'=bad', kind:'receive', amount:25000, at:at('2026-12-14T21:00:00Z')},
  {doc:'p', kind:'pay', amount:5000, at:at('2026-12-15T20:59:59Z')},
  {doc:'later', kind:'buy', amount:1000, at:at('2026-12-15T21:00:00Z')}
]
const r = statementReport(rows, '2026-12-15', '2026-12-15')
assert.deepEqual([r.opening,r.debit,r.credit,r.movement,r.closing],[100000n,5000n,25000n,-20000n,80000n])
assert.deepEqual(r.rows.map(x=>x.doc),['=bad','p'])
const inverse = {sale:'buy',buy:'sale',pay:'receive',receive:'pay'}
const opposite = statementReport(rows.map(x=>({...x,kind:inverse[x.kind]})), '2026-12-15','2026-12-15')
assert.equal(opposite.closing,-r.closing)
assert.equal(statementReport(rows).closing,79000n)
assert.equal(statementReport([], '2026-12-15').closing,0n)
assert.equal(statementReport(rows,'2026-12-16','2026-12-16').opening,80000n)
assert.throws(()=>statementReport(rows,'2026-02-30'))
assert.throws(()=>statementReport(rows,'2026-12-16','2026-12-15'))
assert.throws(()=>statementReport([{...rows[0],amount:0}]))
assert.throws(()=>statementReport([{...rows[0],kind:'constructor'}]))
const csv = statementCsv(r)
assert.ok(csv.startsWith('\ufeff'))
assert.ok(csv.includes('"\'=bad"'))
assert.ok(csv.includes(',-20000,'))
assert.ok(!csv.includes('later'))
const huge = statementReport(Array.from({length:2},()=>({...rows[0],amount:Number.MAX_SAFE_INTEGER})))
assert.equal(huge.closing,18014398509481982n)
console.log('PASS statement date boundaries, mirrored balances, exact sums, invalid data and safe CSV')
