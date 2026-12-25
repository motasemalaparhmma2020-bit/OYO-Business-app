package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Money

/**
 * OYO-REPORT-01 (B7): direct cash flow for an inclusive range.
 *
 * Cash means the tills this book really holds: cash, wallet, bank and the two foreign-currency
 * tills, all at book value. Every entry is classified once by what the money was for: capital
 * and owner drawings are financing, everything the shop does day to day (sales, purchases,
 * collections, payments, expenses, tax, discounts) is operating. Fixed assets do not exist yet,
 * so investing stays zero until depreciation lands in B10.
 *
 * Pinned invariant: opening cash + net == closing cash for the same range.
 */
data class CashFlow(val operating: Money, val investing: Money, val financing: Money) {
    val net: Money get() = checkedAdd(checkedAdd(operating, investing), financing)
}

val CASH_ACCOUNTS: Set<String> = setOf(
    AccountingEngine.ACC_CASH, AccountingEngine.ACC_WALLET, AccountingEngine.ACC_BANK,
    AccountingEngine.ACC_CASH_SAR, AccountingEngine.ACC_CASH_USD,
)

/** Cash held at the end of [cutoffMillis]; [before] gives the position just before that moment. */
fun LedgerReadView.cashAt(cutoffMillis: Long, before: Boolean = false): Money {
    val at = if (before) cutoffMillis - 1L else cutoffMillis
    if (at < 0L) return 0L
    val report = reportAt(at)
    return report.trialBalance.filter { it.account.id in CASH_ACCOUNTS }
        .fold(0L) { sum, row -> checkedAdd(sum, row.account.balance) }
}

fun LedgerReadView.cashFlow(fromMillis: Long, throughMillis: Long): CashFlow {
    require(fromMillis >= 0L && throughMillis >= fromMillis)
    val replay = AccountingEngine()
    val entries = getJournalEntries().filter {
        it.timestamp in fromMillis..throughMillis && !it.id.startsWith("CLOSE-")
    }
    require(entries.isEmpty() || replay.postEntries(entries)) { "Invalid cash flow range" }
    var operating = 0L
    var investing = 0L
    var financing = 0L
    for (entry in entries) {
        var delta = 0L
        var financingEntry = false
        for (line in entry.lines) {
            if (line.accountId in CASH_ACCOUNTS) delta = checkedAdd(delta, checkedSubtract(line.debit, line.credit))
            else if (line.accountId == AccountingEngine.ACC_CAPITAL || line.accountId == AccountingEngine.ACC_DRAWINGS)
                financingEntry = true
        }
        if (delta == 0L) continue
        if (financingEntry) financing = checkedAdd(financing, delta) else operating = checkedAdd(operating, delta)
    }
    return CashFlow(operating, investing, financing)
}
