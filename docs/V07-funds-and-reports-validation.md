# Funds and financial reports — acceptance checklist

Implemented in the Kotlin Multiplatform app:
- Three fixed YER ledger accounts: cash, wallet and bank.
- Atomic recorded internal transfers, with duplicate request, same-account, positive amount and available balance checks.
- Capital, income, expense and owner withdrawals for each account.
- Selected funds account for mobile POS, purchases and customer/supplier vouchers. Purchase payments and supplier settlements reject insufficient funds.
- Numeric five-digit-or-longer IDs for newly created customer/supplier vouchers in the existing form; legacy IDs preserved.
- All-time trial balance, income statement, balance sheet and journal, calculated from the posted ledger.
- Eight new common test methods (five funds, three reports). Not executed in this environment.

No provider API or actual money movement is performed. Only one wallet and one bank account are available; named accounts, multiple currencies, split payments across accounts and bank reconciliation remain pending. The wide POS continues to use its existing cash default. Purchases still support one product per form; returns and closing periods are not implemented. Reports are all-time, without period filtering, official closing, export or separate general-ledger screen. UI extensions follow the current OYO colors but have not been visually approved against the full original reference pack. No PNGs uploaded by this change.

Local acceptance:
- Record exact HEAD, run Gradle wrapper check and both app builds.
- On an isolated test account deposit YER 1000 into cash, transfer YER 400 to wallet, then YER 100 from wallet to bank. Balances 600/300/100 and zero profit. Reject a transfer greater than available balance.
- Post purchase, sale, receipt and supplier payment using different funding accounts, compare account balances with the ledger and verify after restarting offline.
- Verify both sides of trial balance and assets = liabilities + equity including current profit.
- Never test by deleting real application data.
