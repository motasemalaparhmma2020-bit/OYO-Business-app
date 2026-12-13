package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.*

data class TrialBalanceRow(val account: Account, val debit: Money, val credit: Money)

data class FinancialReport(
    val trialBalance: List<TrialBalanceRow>,
    val totalDebit: Money,
    val totalCredit: Money,
    val revenue: Money,
    val costOfSales: Money,
    val operatingExpenses: Money,
    val netProfit: Money,
    val assets: Money,
    val liabilities: Money,
    val capital: Money,
    val equityIncludingProfit: Money
) {
    val trialBalanced: Boolean get() = totalDebit == totalCredit
    val positionBalanced: Boolean get() =
        runCatching { assets == checkedAdd(liabilities, equityIncludingProfit) }.getOrDefault(false)
}

/** All-time report from posted account balances. Not a closed-period financial statement. */
fun LedgerReadView.financialReport(): FinancialReport {
    val accounts = getAccounts()
    fun sum(type: Account.AccountType): Money =
        accounts.filter { it.type == type }.fold(0L) { acc, a -> checkedAdd(acc, a.balance) }
    fun account(id: String): Money = accounts.firstOrNull { it.id == id }?.balance ?: 0L
    val rows = accounts.map { a ->
        val debitNormal = a.type == Account.AccountType.ASSET || a.type == Account.AccountType.EXPENSE
        val signed = if (debitNormal) a.balance else checkedSubtract(0L, a.balance)
        TrialBalanceRow(a, signed.coerceAtLeast(0L), if (signed < 0L) checkedSubtract(0L, signed) else 0L)
    }
    val revenue = sum(Account.AccountType.REVENUE)
    val expense = sum(Account.AccountType.EXPENSE)
    val profit = checkedSubtract(revenue, expense)
    val equity = sum(Account.AccountType.EQUITY)
    val cost = account(AccountingEngine.ACC_PURCHASES)
    return FinancialReport(rows,
        rows.fold(0L) { acc, row -> checkedAdd(acc, row.debit) },
        rows.fold(0L) { acc, row -> checkedAdd(acc, row.credit) },
        revenue, cost, checkedSubtract(expense, cost), profit,
        sum(Account.AccountType.ASSET), sum(Account.AccountType.LIABILITY), equity,
        checkedAdd(equity, profit))
}
