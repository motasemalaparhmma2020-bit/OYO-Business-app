package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.model.Voucher

/**
 * OYO-ALLOC-01 (B5b): which document a receipt or payment actually settled.
 *
 * Allocation is derived from documents and never stored, so a restored book can never drift and
 * no schema migration is needed. A voucher is applied to the contact's oldest open document
 * first (FIFO). Capacity is what the document originally owed (total minus the money taken when
 * it was issued) and deliberately ignores later returns: the money received against one document
 * must stay a stable number, otherwise a later partial return would move the ground under the
 * refunds already posted against it.
 *
 * A voucher whose cash side cannot be read back from the journal is left unallocated, so a refund
 * is only ever promised out of funds that can be traced to a specific till.
 */
data class SettlementLine(val voucherId: String, val fundsAccountId: String, val amount: Money)

object SettlementAllocation {
    /** Document id -> settled lines, oldest document first, in voucher order. */
    fun byInvoice(
        invoices: List<Invoice>,
        vouchers: List<Voucher>,
        sale: Boolean,
        fundsOf: (Voucher) -> String?,
        journal: List<com.oyoplast.myoyobusinessapp.model.JournalEntry> = emptyList(),
    ): Map<String, List<SettlementLine>> {
        val documentType = if (sale) Invoice.InvoiceType.SALE else Invoice.InvoiceType.PURCHASE
        val voucherType = if (sale) Voucher.VoucherType.RECEIPT else Voucher.VoucherType.PAYMENT
        val documents = invoices.filter {
            it.type == documentType && it.contactId != null && it.status == Invoice.InvoiceStatus.COMPLETED &&
                it.paidAmount >= 0L && it.totalAmount >= it.paidAmount
        }.sortedWith(compareBy({ it.timestamp }, { it.id }))
        if (documents.isEmpty()) return emptyMap()
        val open = HashMap<String, Long>()
        for (document in documents) {
            open[document.id] = (document.totalAmount - document.paidAmount - advanceConsumed(document, journal))
                .coerceAtLeast(0L)
        }
        val out = LinkedHashMap<String, MutableList<SettlementLine>>()
        val rows = vouchers.filter { it.type == voucherType && it.contactId != null && it.amount > 0L }
            .sortedWith(compareBy({ it.timestamp }, { it.id }))
        for (voucher in rows) {
            val funds = fundsOf(voucher) ?: continue
            var left = voucher.amount
            for (document in documents) {
                if (left <= 0L) break
                if (document.contactId != voucher.contactId) continue
                val due = open.getValue(document.id)
                if (due <= 0L) continue
                val applied = minOf(due, left)
                open[document.id] = due - applied
                left -= applied
                out.getOrPut(document.id) { mutableListOf() }
                    .add(SettlementLine(voucher.id, funds, applied))
            }
        }
        return out
    }
}
