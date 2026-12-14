# V0.5 business storage — implementation, not release certification

## Implemented
- Shared versioned snapshot codec with exact Long monetary serialization and Arabic text.
- Android private SQLite database (one transactional snapshot row).
- JS and Wasm browser localStorage adapter; single writer only, not IndexedDB/PWA.
- Stage business mutations, compare against saved version, persist then publish. Ledger, invoices, contacts, vouchers and inventory are saved together.
- On startup replay journal and reconcile inventory/contact balances. Unsupported or malformed snapshots fail closed instead of being erased.
- Mobile POS 006–010 preliminary flow connects to the same repository.

## Scope and limits
No server synchronization, encryption at rest beyond platform protections, export/import, schema upgrade beyond version 1, normalized relational tables, or personal-finance persistence. Browser localStorage quota and storage eviction apply; it is not safe as a sole production backup. Web CAS is not atomic across tabs. No service worker/offline cold-start support yet. The snapshot is re-encoded on each write and the ledger is replayed: benchmark and migrate to scalable storage before large datasets. All operations currently run on the UI caller thread. No release claim until builds, device persistence and recovery tests pass.

## Local validation (Windows PowerShell 5.1)
From repository root, with clean working tree:
```powershell
if ((git branch --show-current) -ne 'main') { throw 'Follow AGENTS.md to switch to main safely.' }
git pull --ff-only origin main
if ($LASTEXITCODE -ne 0) { throw 'Sync failed. Preserve local changes and reconcile with origin/main.' }
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio5\jbr"
.\gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug --no-configuration-cache
.\gradlew.bat :shared:wasmJsTest :webApp:wasmJsBrowserDevelopmentWebpack --no-configuration-cache
```
If browser test environment requires a Chrome launcher, report the exact blocker instead of skipping silently.

## Acceptance tests (not yet run)
1. Run all common tests, including BusinessStorageTest and prior accounting/inventory tests.
2. Android: create product, supplier and customer; purchase 10 units, sell 2 on account, collect part of the debt. Record invoice IDs, balances, quantities, and journal.
3. Force-stop and relaunch without clearing app data; verify identical IDs, quantities, customer/supplier balances and ledger totals. Repeat with airplane mode.
4. Reject insufficient inventory and overpayment; verify no change after relaunch.
5. Web: use the same origin/port, record operations, reload and reopen the tab. Check localStorage persistence; do not clear site data.
6. Check a stale repository cannot replace a newer snapshot, and corruption fails closed. Verify actual device/browser storage separately from fake-store unit tests.
7. Inspect compact mobile catalog/cart/payment/receipt on narrow viewport and wide screen compatibility. Compare against recovered references after exact PNG upload.

No tests are marked passed based solely on the presence of code.
