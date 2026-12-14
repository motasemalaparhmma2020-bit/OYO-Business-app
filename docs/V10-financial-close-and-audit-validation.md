# V0.10 — financial close and reconciliation

Implemented in the Kotlin Multiplatform app:
- Retained earnings account 302; closing of nonzero revenue/expense balances through a cutoff into retained earnings (profit or loss), including offsetting balances with zero net profit.
- Atomic closing entry and persistent posting lock. Reject future cutoff, cutoff before existing activity, repeat close, empty nominal balances and reconciliation errors. No change to cash, stock or contact balances.
- Reports distinguish capital from retained earnings, show current unclosed result, reconstruct financial position at a timestamp and reconstruct period income excluding closing transfers.
- Read-only local reconciliation: journal replay, trial balance, balance sheet, inventory and contact subledgers, warehouse quantities, negative funds warnings, missing invoice/voucher posting, closing cutoff and clock ordering.
- Append-only invoice/voucher history enforced at staged transaction publication. This is not a cryptographic audit log.
- Reports > financial closing and reconciliation, with explicit close confirmation and prior closing summaries.
- Five new test methods. Tests not executed here.

Constraints: current-period close through the actual cutoff, not a calendar-driven annual fiscal workflow. No automatic year-end accrual, depreciation, tax adjustments, opening balance export, reopening or post-close prior-period correction workflow. Old invoices in locked periods remain blocked from reversal. Closing adds a new account without changing snapshot format; do not downgrade after closing because older engines cannot replay account 302. Back up first. Reports and audit use local data; not a guarantee against external file tampering. No authenticated operator identity or role enforcement yet; do not enable forced login or confuse hidden UI with authorization. Original design assets still pending and new UI not pixel-perfect approved.

Acceptance:
1. Run Gradle wrapper check and Android/Web builds at exact HEAD.
2. Deposit capital, buy/sell goods, post expense, compare report before and after close. Profit becomes retained earnings; assets, liabilities, total equity, stock and debts stay unchanged.
3. Test loss, zero-profit offset, repeated close, failed storage write and new period. Verify historical period income, persistent lock and audit status after restarting offline.
4. Confirm permissions are not implemented; use synthetic test data only. Do not close real books until tested and authorized.
