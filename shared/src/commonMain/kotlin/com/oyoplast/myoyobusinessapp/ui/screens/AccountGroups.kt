package com.oyoplast.myoyobusinessapp.ui.screens

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.Account

/** اتجاه صف في شاشة عام#: لك (أصل/إيراد) أو عليك (التزام/مصروف). */
internal enum class AccountSide { LAK, ALAIK }

internal data class AccountGroupRow(
    val code: String,
    val name: String,
    val balance: Long,
    val count: Int,
    val side: AccountSide,
)

/** مجموعة محاسبية عام# تُعرض بحساباتها. */
internal data class AccountGroup(
    val key: String,
    val title: String,
    val icon: String,
    val codes: List<String>,
)

internal object AccountGroups {
    val groups = listOf(
        AccountGroup("assets", "الأصول", "bank", listOf(
            AccountingEngine.ACC_CASH, AccountingEngine.ACC_BANK, AccountingEngine.ACC_WALLET,
            AccountingEngine.ACC_CASH_SAR, AccountingEngine.ACC_CASH_USD, AccountingEngine.ACC_CUSTOMERS,
            AccountingEngine.ACC_INVENTORY, AccountingEngine.ACC_FIXED_ASSETS, AccountingEngine.ACC_ACCUM_DEPRECIATION,
        )),
        AccountGroup("liabilities", "الالتزامات", "hand", listOf(
            AccountingEngine.ACC_SUPPLIERS, AccountingEngine.ACC_TAX_PAYABLE, AccountingEngine.ACC_ADVANCE_CUSTOMER,
            AccountingEngine.ACC_BRANCH_PAYABLE, AccountingEngine.ACC_DEDUCTIONS_PAYABLE, AccountingEngine.ACC_SALARIES_PAYABLE,
        )),
        AccountGroup("equity", "حقوق الملكية", "pie", listOf(
            AccountingEngine.ACC_CAPITAL, AccountingEngine.ACC_RETAINED_EARNINGS, AccountingEngine.ACC_DRAWINGS,
        )),
        AccountGroup("revenue", "الإيرادات", "trend", listOf(
            AccountingEngine.ACC_SALES, AccountingEngine.ACC_OTHER_INCOME, AccountingEngine.ACC_FX_GAIN, AccountingEngine.ACC_DISCOUNT_ALLOWED,
        )),
        AccountGroup("expenses", "المصروفات", "wallet", listOf(
            AccountingEngine.ACC_EXPENSES, AccountingEngine.ACC_RENT, AccountingEngine.ACC_SALARIES,
            AccountingEngine.ACC_UTILITIES, AccountingEngine.ACC_TRANSPORT, AccountingEngine.ACC_TELECOM,
            AccountingEngine.ACC_MAINTENANCE, AccountingEngine.ACC_STATIONERY, AccountingEngine.ACC_MARKETING,
            AccountingEngine.ACC_DEPRECIATION, AccountingEngine.ACC_PROFESSIONAL, AccountingEngine.ACC_BANK_FEES,
            AccountingEngine.ACC_FX_LOSS,
        )),
    )

    /** يبني صفوف المجموعة من الدفتر الحي: الرصيد وعدد الحركات والاتجاه. */
    fun rows(repo: BusinessRepository, group: AccountGroup): List<AccountGroupRow> {
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        val counts = HashMap<String, Int>()
        repo.accountingEngine.getJournalEntries().forEach { entry ->
            entry.lines.forEach { line -> counts[line.accountId] = (counts[line.accountId] ?: 0) + 1 }
        }
        return group.codes.mapNotNull { code ->
            accounts[code]?.let { account ->
                val side = if (account.type == Account.AccountType.ASSET || account.type == Account.AccountType.REVENUE)
                    AccountSide.LAK else AccountSide.ALAIK
                AccountGroupRow(code, account.name, account.balance, counts[code] ?: 0, side)
            }
        }
    }
}
