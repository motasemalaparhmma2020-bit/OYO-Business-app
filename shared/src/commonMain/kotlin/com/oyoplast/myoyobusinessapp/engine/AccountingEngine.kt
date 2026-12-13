package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Account
import com.oyoplast.myoyobusinessapp.model.JournalEntry
import com.oyoplast.myoyobusinessapp.model.Money

class AccountingEngine(
    initialAccounts: List<Account> = defaultAccounts()
) {
    private val accountsMap = initialAccounts.associateBy { it.id }.toMutableMap()
    private val journalEntries = mutableListOf<JournalEntry>()
    private val postedEntryIds = mutableSetOf<String>()

    companion object {
        const val ACC_CASH = "101"         // الصندوق والخزينة
        const val ACC_INVENTORY = "102"    // المخزون والبضائع
        const val ACC_CUSTOMERS = "103"    // العملاء والمدينون
        const val ACC_SUPPLIERS = "201"    // الموردون والدائنون
        const val ACC_CAPITAL = "301"      // رأس المال
        const val ACC_SALES = "401"        // إيرادات المبيعات
        const val ACC_PURCHASES = "501"    // تكلفة المشتريات والمبيعات
        const val ACC_EXPENSES = "502"     // المصروفات التشغيلية

        fun defaultAccounts(): List<Account> = listOf(
            Account(ACC_CASH, "الصندوق والخزينة", Account.AccountType.ASSET, 0L),
            Account(ACC_INVENTORY, "المخزون والبضائع", Account.AccountType.ASSET, 0L),
            Account(ACC_CUSTOMERS, "العملاء والمدينون", Account.AccountType.ASSET, 0L),
            Account(ACC_SUPPLIERS, "الموردون والدائنون", Account.AccountType.LIABILITY, 0L),
            Account(ACC_CAPITAL, "رأس المال", Account.AccountType.EQUITY, 0L),
            Account(ACC_SALES, "إيرادات المبيعات", Account.AccountType.REVENUE, 0L),
            Account(ACC_PURCHASES, "تكلفة المشتريات والمبيعات", Account.AccountType.EXPENSE, 0L),
            Account(ACC_EXPENSES, "المصروفات التشغيلية", Account.AccountType.EXPENSE, 0L)
        )
    }

    fun getAccounts(): List<Account> = accountsMap.values.toList()

    fun getJournalEntries(): List<JournalEntry> = journalEntries.toList()

    fun postEntry(entry: JournalEntry): Boolean {
        if (postedEntryIds.contains(entry.id)) return false
        if (entry.lines.isEmpty()) return false

        val totalDebit = entry.lines.sumOf { it.debit }
        val totalCredit = entry.lines.sumOf { it.credit }

        if (totalDebit != totalCredit) return false

        for (line in entry.lines) {
            if (!accountsMap.containsKey(line.accountId)) return false
        }

        val backupBalances = accountsMap.mapValues { it.value.balance }
        try {
            journalEntries.add(entry)
            postedEntryIds.add(entry.id)

            for (line in entry.lines) {
                val account = accountsMap[line.accountId] ?: continue
                val netChange = when (account.type) {
                    Account.AccountType.ASSET, Account.AccountType.EXPENSE -> line.debit - line.credit
                    Account.AccountType.LIABILITY, Account.AccountType.EQUITY, Account.AccountType.REVENUE -> line.credit - line.debit
                }
                accountsMap[line.accountId] = account.copy(balance = account.balance + netChange)
            }
            return true
        } catch (e: Exception) {
            for ((id, balance) in backupBalances) {
                accountsMap[id] = accountsMap[id]!!.copy(balance = balance)
            }
            journalEntries.remove(entry)
            postedEntryIds.remove(entry.id)
            return false
        }
    }

    fun calculateNetProfit(): Money {
        val totalRevenue = accountsMap.values.filter { it.type == Account.AccountType.REVENUE }.sumOf { it.balance }
        val totalExpense = accountsMap.values.filter { it.type == Account.AccountType.EXPENSE }.sumOf { it.balance }
        return totalRevenue - totalExpense
    }

    fun getTotalAssets(): Money {
        return accountsMap.values.filter { it.type == Account.AccountType.ASSET }.sumOf { it.balance }
    }

    fun getTotalLiabilities(): Money {
        return accountsMap.values.filter { it.type == Account.AccountType.LIABILITY }.sumOf { it.balance }
    }
}
