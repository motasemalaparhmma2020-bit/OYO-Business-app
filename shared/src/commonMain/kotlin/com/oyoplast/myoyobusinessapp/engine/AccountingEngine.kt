package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Account
import com.oyoplast.myoyobusinessapp.model.JournalEntry
import com.oyoplast.myoyobusinessapp.model.Money

interface LedgerReadView {
    fun getAccounts(): List<Account>
    fun getJournalEntries(): List<JournalEntry>
    fun calculateNetProfit(): Money
    fun getTotalAssets(): Money
    fun getTotalLiabilities(): Money
}

class AccountingEngine(
    initialAccounts: List<Account> = defaultAccounts()
) : LedgerReadView {
    private val accountsMap = initialAccounts.associateBy { it.id }.toMutableMap()
    private val journalEntries = mutableListOf<JournalEntry>()
    private val postedEntryIds = mutableSetOf<String>()

    companion object {
        const val ACC_CASH = "101"         // الصندوق والخزينة
        const val ACC_INVENTORY = "102"    // المخزون والبضائع
        const val ACC_WALLET = "104" // المحفظة الإلكترونية
        const val ACC_CASH_SAR = "106" // رصيد نقدي سعودي بقيمة دفترية يمنية
        const val ACC_CASH_USD = "107" // رصيد نقدي دولار بقيمة دفترية يمنية
        const val ACC_FX_GAIN = "403"
        const val ACC_FX_LOSS = "503"
        const val ACC_BANK = "105" // الحساب البنكي
        const val ACC_CUSTOMERS = "103"    // العملاء والمدينون
        const val ACC_SUPPLIERS = "201"    // الموردون والدائنون
        const val ACC_RETAINED_EARNINGS = "302" // الأرباح والخسائر المرحلة
        const val ACC_CAPITAL = "301"      // رأس المال
        const val ACC_OTHER_INCOME = "402" // إيرادات أخرى
        const val ACC_SALES = "401"        // إيرادات المبيعات
        const val ACC_PURCHASES = "501"    // تكلفة المشتريات والمبيعات
        const val ACC_EXPENSES = "502"     // المصروفات التشغيلية

        fun defaultAccounts(): List<Account> = listOf(
            Account(ACC_CASH, "الصندوق والخزينة", Account.AccountType.ASSET, 0L),
            Account(ACC_INVENTORY, "المخزون والبضائع", Account.AccountType.ASSET, 0L),
            Account(ACC_WALLET, "المحفظة الإلكترونية", Account.AccountType.ASSET, 0L),
            Account(ACC_BANK, "الحساب البنكي", Account.AccountType.ASSET, 0L),
            Account(ACC_CASH_SAR, "النقدية بالريال السعودي (قيمة دفترية)", Account.AccountType.ASSET, 0L),
            Account(ACC_CASH_USD, "النقدية بالدولار (قيمة دفترية)", Account.AccountType.ASSET, 0L),
            Account(ACC_CUSTOMERS, "العملاء والمدينون", Account.AccountType.ASSET, 0L),
            Account(ACC_SUPPLIERS, "الموردون والدائنون", Account.AccountType.LIABILITY, 0L),
            Account(ACC_CAPITAL, "رأس المال", Account.AccountType.EQUITY, 0L),
            Account(ACC_RETAINED_EARNINGS, "الأرباح والخسائر المرحلة", Account.AccountType.EQUITY, 0L),
            Account(ACC_SALES, "إيرادات المبيعات", Account.AccountType.REVENUE, 0L),
            Account(ACC_OTHER_INCOME, "إيرادات أخرى", Account.AccountType.REVENUE, 0L),
            Account(ACC_FX_GAIN, "فروق صرف محققة - أرباح", Account.AccountType.REVENUE, 0L),
            Account(ACC_PURCHASES, "تكلفة المشتريات والمبيعات", Account.AccountType.EXPENSE, 0L),
            Account(ACC_EXPENSES, "المصروفات التشغيلية", Account.AccountType.EXPENSE, 0L),
            Account(ACC_FX_LOSS, "فروق صرف محققة - خسائر", Account.AccountType.EXPENSE, 0L)
        )
    }

    override fun getAccounts(): List<Account> = accountsMap.values.toList()

    override fun getJournalEntries(): List<JournalEntry> = journalEntries.toList()

    // All mutations are staged before publication. This is an in-memory ledger;
    // durable transactions must be supplied by the storage layer.
    fun postEntry(entry: JournalEntry): Boolean = postEntries(listOf(entry))

    fun postEntries(entries: List<JournalEntry>): Boolean {
        if (entries.isEmpty()) return false
        val staged = accountsMap.toMutableMap()
        val ids = postedEntryIds.toMutableSet()
        val accepted = mutableListOf<JournalEntry>()
        try {
            for (entry in entries) {
                if (entry.id.isBlank() || !ids.add(entry.id) || entry.lines.size < 2) return false
                var debit = 0L
                var credit = 0L
                val lines = entry.lines.map { line ->
                    if (line.debit < 0L || line.credit < 0L ||
                        (line.debit == 0L) == (line.credit == 0L)) return false
                    val account = staged[line.accountId] ?: return false
                    debit = checkedAdd(debit, line.debit)
                    credit = checkedAdd(credit, line.credit)
                    val change = when (account.type) {
                        Account.AccountType.ASSET, Account.AccountType.EXPENSE -> line.debit - line.credit
                        else -> line.credit - line.debit
                    }
                    staged[line.accountId] = account.copy(balance = checkedAdd(account.balance, change))
                    line.copy(accountName = account.name)
                }
                if (debit == 0L || debit != credit) return false
                accepted.add(entry.copy(lines = lines))
            }
            // Ensure the exposed aggregate reports also remain representable.
            fun total(type: Account.AccountType): Long = staged.values
                .filter { it.type == type }.fold(0L) { acc, account -> checkedAdd(acc, account.balance) }
            val revenue = total(Account.AccountType.REVENUE)
            val expense = total(Account.AccountType.EXPENSE)
            checkedSubtract(revenue, expense)
            total(Account.AccountType.ASSET)
            total(Account.AccountType.LIABILITY)
            total(Account.AccountType.EQUITY)
        } catch (_: ArithmeticException) {
            return false
        }
        accountsMap.clear()
        accountsMap.putAll(staged)
        postedEntryIds.addAll(accepted.map { it.id })
        journalEntries.addAll(accepted)
        return true
    }

    override fun calculateNetProfit(): Money {
        val totalRevenue = accountsMap.values.filter { it.type == Account.AccountType.REVENUE }.sumOf { it.balance }
        val totalExpense = accountsMap.values.filter { it.type == Account.AccountType.EXPENSE }.sumOf { it.balance }
        return totalRevenue - totalExpense
    }

    override fun getTotalAssets(): Money {
        return accountsMap.values.filter { it.type == Account.AccountType.ASSET }.sumOf { it.balance }
    }

    override fun getTotalLiabilities(): Money {
        return accountsMap.values.filter { it.type == Account.AccountType.LIABILITY }.sumOf { it.balance }
    }
}

internal fun checkedAdd(a: Long, b: Long): Long {
    if ((b > 0 && a > Long.MAX_VALUE - b) || (b < 0 && a < Long.MIN_VALUE - b)) {
        throw ArithmeticException("Money overflow")
    }
    return a + b
}

internal fun checkedSubtract(a: Long, b: Long): Long {
    if ((b > 0 && a < Long.MIN_VALUE + b) || (b < 0 && a > Long.MAX_VALUE + b)) {
        throw ArithmeticException("Money overflow")
    }
    return a - b
}
