package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.model.Voucher

/**
 * OYO-AGING-01 (B5): receivables ageing derived from documents only.
 *
 * Policy: a receipt settles the customer's oldest unpaid invoice first (FIFO), returns
 * reduce the original invoice by their unpaid part. Nothing is stored, so the report can
 * never drift from the ledger.
 */
data class AgingBucket(
    val contactId: String,
    val contactName: String,
    val current: Money,
    val days31: Money,
    val days61: Money,
    val days91: Money,
) {
    val total: Money get() = current + days31 + days61 + days91
}

private const val DAY_MILLIS = 86_400_000L
private const val MONTH_MILLIS = 30L * DAY_MILLIS

/**
 * OYO-ADV-01 (B8): how much of a document a party's advance already settled. The amount lives on
 * the document's own journal entry (215/125), so nothing extra has to be stored.
 */
fun advanceConsumed(invoice: Invoice, journal: List<com.oyoplast.myoyobusinessapp.model.JournalEntry>): Money {
    val entry = journal.firstOrNull { it.id == "JE-" + invoice.id } ?: return 0L
    return when (invoice.type) {
        Invoice.InvoiceType.SALE -> entry.lines.filter { it.accountId == AccountingEngine.ACC_ADVANCE_CUSTOMER }
            .sumOf { it.debit - it.credit }
        Invoice.InvoiceType.PURCHASE -> entry.lines.filter { it.accountId == AccountingEngine.ACC_ADVANCE_SUPPLIER }
            .sumOf { it.credit - it.debit }
        else -> 0L
    }.coerceAtLeast(0L)
}

fun linkedReturnInvoices(invoices: List<Invoice>, invoiceId: String): List<Invoice> = invoices.filter {
    (it.type == Invoice.InvoiceType.SALE_RETURN || it.type == Invoice.InvoiceType.PURCHASE_RETURN) &&
        (it.id == "RET-" + invoiceId || it.id.startsWith("RET-P-" + invoiceId + "-"))
}

fun receivableAging(invoices: List<Invoice>, vouchers: List<Voucher>, asOfMillis: Long,
                     journal: List<com.oyoplast.myoyobusinessapp.model.JournalEntry> = emptyList()): List<AgingBucket> {
    val sales = invoices.filter {
        it.type == Invoice.InvoiceType.SALE && it.contactId != null && it.status == Invoice.InvoiceStatus.COMPLETED
    }
    val open = sales.associate { invoice ->
        val returned = linkedReturnInvoices(invoices, invoice.id).sumOf { it.totalAmount - it.paidAmount }
        invoice.id to (invoice.totalAmount - invoice.paidAmount - advanceConsumed(invoice, journal) - returned)
            .coerceAtLeast(0L)
    }.toMutableMap()
    val order = sales.sortedWith(compareBy({ it.timestamp }, { it.id }))
    vouchers.filter { it.type == Voucher.VoucherType.RECEIPT && it.contactId != null }
        .sortedWith(compareBy({ it.timestamp }, { it.id }))
        .forEach { receipt ->
            var left = receipt.amount
            order.filter { it.contactId == receipt.contactId }.forEach { invoice ->
                if (left <= 0L) return@forEach
                val due = open.getValue(invoice.id)
                val paid = minOf(due, left)
                open[invoice.id] = due - paid
                left -= paid
            }
        }
    val buckets = LinkedHashMap<String, AgingBucket>()
    for (invoice in order) {
        val remaining = open.getValue(invoice.id)
        if (remaining <= 0L) continue
        val age = asOfMillis - invoice.timestamp
        val key = invoice.contactId!!
        val prev = buckets[key] ?: AgingBucket(key, invoice.contactName ?: "", 0L, 0L, 0L, 0L)
        buckets[key] = when {
            age <= MONTH_MILLIS -> prev.copy(current = prev.current + remaining)
            age <= 2 * MONTH_MILLIS -> prev.copy(days31 = prev.days31 + remaining)
            age <= 3 * MONTH_MILLIS -> prev.copy(days61 = prev.days61 + remaining)
            else -> prev.copy(days91 = prev.days91 + remaining)
        }
    }
    return buckets.values.filter { it.total > 0L }.sortedByDescending { it.total }
}
