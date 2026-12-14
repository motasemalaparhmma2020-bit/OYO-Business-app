# V0.9 — partial returns and warehouse allocations

## Implemented
- Return selected quantities by original invoice and product, or return all remaining quantities. Original invoice stays intact. Each partial return uses a deterministic invoice-linked request ID; the same ID is rejected on retry.
- Gross amount, historical item cost, net amount after discount and original paid/deferred amounts are allocated cumulatively. Final returned quantities absorb rounding differences. Original payment account is used for refund; insufficient funds, excess quantity, ambiguous subsequent credit settlements and locked periods reject posting.
- Warehouse records and append-only completed physical transfer history are persisted in snapshot schema v3. Existing v1/v2 records remain readable; existing product stock starts in MAIN. Back up before upgrading and do not downgrade after writing v3.
- Inventory quantity and carrying value remain consolidated. Secondary location allocations are replayed from transfer history; main quantity is consolidated quantity less secondary allocations. Internal transfers never create revenue, expenses or duplicate accounting assets.
- Mobile inventory includes warehouse creation, per-location quantities and completed transfer forms. Sales, purchases, returns and counts remain at MAIN. Both POS layouts use main-location availability. Period locks also prevent backdated transfer posting.
- Nine new unit test methods: four partial return, five warehouse tests; one existing migration expectation updated. Not executed here.

## Limits
- Purchase returns at a different carrying cost, legacy multi-line sales lacking historical costs, ambiguous credit settlement, and a return with no representable positive net amount are refused. No credit allocation, damaged returns or separate purchase variance posting yet.
- One legal entity and consolidated weighted average. No branch-specific GL, direct POS at secondary warehouses, location-specific cost, transfer-in-transit workflow, receiving approval, stock reservation or multi-device sync. Transfer replay is designed for the current small local dataset and needs performance testing.
- Period lock is not year-end profit closing. No operator permissions or signed audit records yet. New functional UI controls are provisional, not approved pixel-perfect designs. Original reference PNGs still pending upload.

## Local acceptance
1. Capture exact HEAD; run wrapper check and Android/Web builds.
2. In isolated test account sell 3 units at 101 minor units with discount 2 and paid 100. Return one unit twice, then remaining. Returned net 301, paid 100, discount 2, original stock and cost restored. Try duplicate and excess return.
3. Transfer 6 of 10 units MAIN to A, then 2 A to B. Balances MAIN 4, A 4, B 2; total and GL unchanged. A sale of 5 MAIN units must be refused. Verify count changes MAIN only.
4. Restart offline, verify transfer and return records, balances and v1/v2 migration, reject stale/failed storage writes. Verify lock blocks transfer with rolled-back clock.
5. Do not clear real data or treat unit tests as proof of physical storage durability.
