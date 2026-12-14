# Cash journal and backup — implementation status

This change builds on the V0.5 snapshot store. It does not certify production readiness.

## Implemented
- Cash capital deposit, non-sales income, operating expense, owner withdrawal.
- Ledger-backed cash balance and cash movement history (including existing invoice and counterparty voucher entries).
- Separate revenue account 402; capital deposits are not sales or profit; owner withdrawals are not expenses.
- Positive amount, mandatory description, duplicate cash request rejection and available cash checks for new outgoing cash operations.
- Cash statement screen based on recovered reference 053; accessible from the business dashboard.
- Version-1 business backup export API and restore API restricted to an empty durable repository, using the same validation and compare-and-set storage path.
- Six new unit test cases (four cash and two backup). Not run here.

## Limits
- One cashbox only. No wallet/bank accounts, internal transfers, currency exchange, shift reconciliation or period close.
- Existing purchase and supplier-payment routes retain their previous cash policy; the new outgoing cash checks do not establish a global no-overdraft rule.
- The cash screen lists all recorded movements, not a date-filtered statement. Dates shown in UTC. No PDF/print/share yet.
- Cash request IDs use a separate namespace, and duplicate protection requires the same ID on retry. No cross-device numbering.
- Backup is plaintext and currently an API, not a user-facing file picker/export screen. It covers commercial data only, not personal data or attachments. It does not replace encryption, signed backups, sync or off-device backup. It cannot overwrite an existing repository.
- Reference 053 was inspected. Exact visual parity, logo, typography and navigation remain unverified; binary reference files are still pending upload.

## Local checks
1. Record the exact git HEAD before building; use Gradle wrapper.
2. Run :shared:testAndroidHostTest, :shared:jsBrowserTest and :shared:wasmJsBrowserTest.
3. Build :androidApp:assembleDebug and :webApp:assemble.
4. Open commercial dashboard > cash. Deposit 1000 YER, record other income 200, expense 100, owner withdrawal 50. Cash balance must be 1050, net profit 100 (assuming no other transactions). Force-stop/reopen and repeat verification offline.
5. Attempt an expense larger than available cash; it must be rejected without a journal entry.
6. Check a separate empty test store can restore a valid backup, cannot overwrite existing data, and rejects stale/corrupt writes.

Use synthetic test accounts only. Do not clear real application data to test restore.
