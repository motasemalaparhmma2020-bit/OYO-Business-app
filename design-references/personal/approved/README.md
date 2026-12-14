# OYO Personal — approved design implementation checkpoint

The four user-supplied mobile references are the exclusive visual baseline. These are the **actual approved byte hashes**, not generated replacements. Original binary files are still pending upload; the files below must not be treated as committed until the binary blobs are present. Extract the delivered OYO-Personal-approved-references.zip into the repository root and verify the hashes before committing to main.

| Path (relative to design-references/personal/approved/) | SHA-256 | Size |
|---|---|---:|
| P01-Home.webp | 5f554f4812e43a408a9c10c9e140410134e3b1c53ffcea14321597ec2beac35a | 62192 |
| P02-Debts.webp | 51d9b6ee997cfaf550ef9391be1b9cd76311d1e56d618c28e87cb522b3d60ad3 | 63376 |
| P03-Budget.webp | 507db12dcc1b60aa2002c50da78a42cf2a443ebafbe83b8d7e5bdfc94a558d0b | 65772 |
| P04-Account.webp | 3feb5af958c2b4b2bcdeef6ee15b144dfeb962c157f013e5bc6d37b8fce5214c | 51160 |

All are 941x1672. No reference screenshot is used as an interactive background.

## Implemented in source
- Four RTL personal tabs, capped-width responsive column, safe-area padding, original card organization, blue/white palette, vector glyphs, IBM Plex Sans Arabic with OFL license. Glyphs and proportions are provisional until screenshot comparison. Commercial screens and commercial repository unchanged.
- Personal schema 2 reads schema 1; named debts, existing versus cash-moving debt, repayment/collection, due date and optional installment amount, wallet transfers, categorized monthly expense budgets, savings wallet/target, profile, local alerts, transaction history and plain text backup/restore into an empty store.
- No seed balances/names. Whole YER, local calendar UTC+3 (Yemen). Existing unallocated personal debts remain explicitly labeled. Savings transfers and debt settlements do not count as income or expense.
- Personal data continues to use the existing separate SQLite (Android) and localStorage (web) adapters. Service Worker shell caching is generated for Cloudflare distributions; the browser's app data is not cached by that worker. No IndexedDB implementation yet. No background reminders, file-picker backup, multi-user family sync, full installment scheduling or secure encrypted backup yet.
- Six new common tests authored. Exact PersonalRepository.kt blob 17144796dc0b9c3d8ae726435c36d9f401512d74 compiled in a standalone JVM 1.9 harness with substitute Compose State/Clock/Instant and checked arithmetic adapters; seven scenario checks passed. This is not Gradle check, not a test of real SQLite/localStorage, and not a visual or platform build certification.
- The Cloudflare shell generator has not been verified against real Wasm output or offline cold start. Existing Cloudflare build still compiles the web distribution; automatic deploy behavior is not verified. Do not manually deploy or call this release certified before acceptance.

## Mandatory acceptance
1. On clean main, pull fast-forward and record HEAD. Run Gradle wrapper check, androidApp:assembleDebug, webApp:wasmJsBrowserDistribution. Verify old personal data opens and new writes survive restart, on actual devices. Never clear actual customer data.
2. Test all visible actions and four tabs (test tags personal-tab-0..3), subpage back paths, debt partial/full settlement, invalid amount, duplicate ID, stale writes, category/month budgets, transfers, goals, backup from a separate empty test destination.
3. Upload exact reference images and compare screenshots at viewport widths 320,360,375,390,412,430,768,1024,1440; screenshot after font loading. Reference values are illustration only. No pixel-perfect claim until measured.
4. Implement IndexedDB migration with async transactional storage; validate cold-start offline after complete initial caching, stale tabs and update lifecycle, persistence under force-stop, browser quota and corruption.
5. Only certify/approve deployment after actual tests. Verify published version.txt and live mobile behavior after deployment. No commercial UI or engine development in this checkpoint.
