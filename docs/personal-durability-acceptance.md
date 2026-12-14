# OYO Personal — local durability, monthly installments, and encrypted backup checkpoint

Personal-only development. The commercial repository and commercial screen files are unchanged.

## Source implementation
- Browser personal IndexedDB database, single versioned payload and read/write compare-and-set transaction. Publish only after transaction completion; no optimistic balance. One-time migration retains the legacy LocalStorage bytes and refuses further open/write if a legacy tab subsequently changes that key. Close all legacy tabs before upgrading; a conflict requires reconciliation, not deletion. Android continues separate SQLite.
- Monthly installments use first due date, end-of-month clamp, cumulative paid amount, partial payment and next unpaid installment. No automatic debit, interest or installment fee.
- Android optional inexact daily AlarmManager reminder, notification permission and reboot rescheduling; private generic notification text. Doze/force-stop can delay or disable delivery. Web alerts remain in-app: no server or guaranteed closed-browser notifications.
- Encrypted backup OYO-ENC-1: PBKDF2-HMAC-SHA256 (600000 iterations), random 16-byte salt, AES-256-GCM, random 12-byte IV, authenticated version, 12-character minimum password, 8 MiB plaintext limit. Android document provider and browser file chooser/download. Restore only into an empty durable account. Encryption is for exported files, not encryption at rest of SQLite/IndexedDB. Android JCE provider and browser interop still need platform validation. No silent plaintext fallback.
- Original image ZIP verified against all four approved SHA-256 hashes. Import script added; original binary image upload is not complete.

## Executed in the editing environment
- Exact PersonalRepository blob 4f7b18ec75bc80d3517c17155ce5e15204d4f41e compiled with Kotlin JVM 1.9 using minimal substitute Compose state and clock adapters. Four scenario checks passed: staged async commit/stale writer, failed save/reopen, leap-year monthly partial installments, backup non-overwrite. This is not a platform build or physical database test.
- Exact personal-backup.js blob c3518a5f27d221194cb83f2bcb102ec5724b4b0a: Node 22 Web Crypto five checks passed (Arabic round-trip, random salt/IV, wrong password, tampered ciphertext, short password). File pickers and Android crypto not tested.
- Exact personal-storage.js blob 830fece8c480d6f29f34fa6f6a509ef6d16c71d0: Node syntax check passed. Real Chromium navigation to a temporary local fixture was blocked by environment administrator policy, so real browser persistence tests did not run. No Android SDK or Gradle available here. No visual screenshot comparison, no verified Cloudflare deployment.

## Run on the authorized local machine
1. Pull main fast-forward, record exact HEAD. Import approved ZIP with scripts/import-approved-personal-references.py; review and commit only the four verified images. No design regeneration.
2. Run wrapper check, :androidApp:assembleDebug, :webApp:wasmJsBrowserDistribution. Run node scripts/test-personal-crypto.cjs and python scripts/test-personal-browser-storage.py with Playwright available. Tests use isolated synthetic data.
3. Test all personal tabs and subpages on phone, tablet, and widths 320,360,375,390,412,430,768,1024,1440. Compare screenshots to approved images after fonts load. Fix differences before acceptance.
4. Test actual SQLite and IndexedDB after force-stop/browser restart, first-load completed Service Worker then offline cold start, stale tabs, schema migration, Android notification permission and reminder delivery, encrypted file export and restore Android to web and web to Android. Never clear real data.
5. Verify Cloudflare build/deployment status and live version.txt, then live personal UI, using the approved release commit. Main auto-deploy configuration is not independently verified. Do not label as V1.0 certified until all acceptance checks pass.
