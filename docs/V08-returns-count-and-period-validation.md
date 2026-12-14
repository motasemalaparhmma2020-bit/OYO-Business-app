# V0.8 — full reversals, stock count and posting lock

Implemented in the Kotlin Multiplatform app. Not certified for real transactions until the new builds and tests pass.

- New posted invoice lines store historical inventory cost; snapshot v2 reads v1, migrates on successful write, and stores a monotonic period cutoff. Do not downgrade an app after writing v2 without a compatible backup.
- Full sale and purchase reversals preserve original invoices, create a separate deterministic RET invoice, reverse original payment account, revenue/payables/receivables and cost entries, and update stock in the same staged save. No second reversal. Sale refunds require available funds.
- For older multi-line sales without historical per-item costs, purchase returns at changed carrying cost, or credit invoices with later counterparty settlements, reversal is intentionally refused rather than guessing. Partial returns, damaged goods handling, credit allocations and purchase price variance are pending.
- Single-location quantity count adjustments use carrying cost (last stored purchase cost for empty stock). Gain goes to other income, shortage to operating expense. Zero-valued adjustments are rejected. No full count session, multiple warehouses or approval workflow yet.
- Period posting lock is permanent in this version; closes through a prior timestamp. Blocks reversing an invoice in a locked period and new journal timestamps at or before cutoff, including clock rollback. It does not transfer profit to retained earnings, implement fiscal periods, authorize reopening or provide a historical financial report. No role permissions yet.
- Staged state is reconciled before publication, including in-memory operation. The existing snapshot store remains a single-writer whole-state approach, not a high-volume database architecture.
- UI controls: Reports > invoices/returns/period lock; mobile inventory > product detail > count adjustment. Dashboard shows net sales and purchases. These functional additions are not pixel-perfect design approvals.
- Six new regression test methods, not executed here.

Acceptance: run wrapper check and Android/Web builds at exact HEAD; test full paid/credit sale return, full matching-cost purchase return, duplicate and insufficient-funds rejection, stock count gain/shortage, v1 migration, and persistent period lock. Use isolated synthetic data; verify offline force-stop and reopen. Never delete real data for a test. Back up before locking or migrating. Do not use real customer data until role controls and physical storage checks pass.
