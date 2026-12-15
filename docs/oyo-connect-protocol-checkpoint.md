# OYO Connect — isolated voucher protocol checkpoint

Not a deployed feature. The existing personal acceptance gate and commercial freeze remain in force. No existing screens, database, production configuration or real account records changed.

The new common Kotlin protocol defines immutable voucher proposals, recipient approval/rejection/revision, sender resubmission/cancellation, optimistic version checks, participant checks, audit history, and deterministic opposing receipt/payment posting intents after approval only. Amounts are positive integral units, with initial YER/SAR/USD allowlist; production currency precision must be agreed before integration. No actual posting, persistence, server, phone identity, notifications, network delivery or cross-account security is implemented by this module. Caller-provided identity must never be trusted in production.

Local isolated JVM check executed successfully using:
```sh
kotlinc shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/engine/ConnectVoucher.kt scripts/ConnectVoucherCheck.kt -include-runtime -d /tmp/oyo-connect-check.jar
java -jar /tmp/oyo-connect-check.jar
```
Expected output: PASS: voucher protocol scenarios. Full Gradle/Android/Web acceptance not run; no Android SDK or Gradle available in this environment.

Before enabling Connect: complete existing personal acceptance; choose approved server/phone auth and document costs; implement authenticated participant-scoped storage with atomic version CAS and unique operation IDs, durable offline outbox, notification delivery, and ledger idempotency by (operationId, accountId). Define settlement type, currency units, wallet selection and account mapping; reconcile actual postings separately from approval. Add six Connect screens only against real repositories and validate both accounts on two devices. Never mark a local proposal as delivered or an approved intent as posted. Commercial work resumes after personal acceptance.
