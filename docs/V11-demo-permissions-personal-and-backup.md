# V0.11 — demo permission policy, personal ledger, backup UI

Implemented:
- Local optional demo role selection (owner, cashier, stockkeeper, accountant, observer) without mandatory login.
- All 15 business transaction entry points and export/restore check explicit action permission. Receipt and supplier-payment permissions are separate. Rejected operations do not stage changes. Role selector intentionally lets the user return to owner.
- Commercial backup text export and confirmed paste-to-restore screen (empty durable destination only). No automatic overwrite, file picker, PDF, encryption or off-device backup.
- Personal ledger replaces ephemeral UI list. Separate SQLite file on Android and separate browser localStorage key on JS/Wasm. Personal account posts income, expense, borrow, lend, repay, collect. Whole YER, checked integer totals, positive amounts, no negative cash or excess settlement, duplicate request rejection, compare-and-set before publication, no destructive reset of corrupt payload.
- Three role and five personal test methods. Not run here.

Limits: Roles are freely selectable simulation and reset to owner on restart; all existing read screens remain visible. No password, secure identity, staff enrollment, signed audit, confidential access isolation or production authorization. Never rely on these roles for security. Personal debts are aggregate amounts, not per-counterparty; no budgets, goals, recurring bills, installments, multiple wallets or family sharing yet. Browser localStorage is origin-specific and is not a cross-tab atomic database; use one writer. Commercial backup does not include personal data. Plaintext copies must remain private. Original design assets not uploaded. No change to desktop service. No warehouse-specific sales yet.

Local acceptance: pull exact HEAD, run Gradle wrapper check and Android/Web assemble. Test every role directly against the repository including denied mutations, and verify demo role is not represented as authentication. Record personal income, expense, loan, repayment and collection; force-stop and reopen offline and compare balance and records. Verify commercial account is unaffected. Test plaintext backup on a separate empty synthetic account; do not clear real data.
