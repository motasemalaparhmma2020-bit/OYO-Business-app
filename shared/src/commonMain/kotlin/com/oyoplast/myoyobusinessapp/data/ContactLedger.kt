package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.model.Voucher

/** One line of a customer/supplier account statement with the balance after it. */
data class ContactLedgerRow(
    val timestamp: Long,
    val label: String,
    val reference: String,
    val note: String,
    val charge: Money,
    val settle: Money,
    val balance: Money,
)

/**
 * Builds the running account statement of a contact from real invoices and vouchers.
 * Charge increases what is outstanding on the contact, settle decreases it, which
 * matches the balance rule used by the repository (balance never goes below zero).
 */
object ContactLedger {
    private data class Raw(
        val timestamp: Long, val order: Int, val label: String, val reference: String,
        val note: String, val charge: Money, val settle: Money,
    )

    fun rows(repository: BusinessRepository, contact: Contact): List<ContactLedgerRow> {
        val raw = ArrayList<Raw>()
        // A cancelled document was reversed by its own entry, so it is history, not a movement.
        repository.invoices.filter { it.contactId == contact.id && it.status == Invoice.InvoiceStatus.COMPLETED }
            .forEach { invoice ->
            val paid = invoice.paidAmount.coerceIn(0L, invoice.totalAmount)
            when (invoice.type) {
                Invoice.InvoiceType.SALE -> {
                    raw += Raw(invoice.timestamp, 0, "فاتورة بيع", invoice.id, "", invoice.totalAmount, 0L)
                    if (paid > 0L) raw += Raw(invoice.timestamp, 1, "دفعة مع الفاتورة", invoice.id, "", 0L, paid)
                }
                Invoice.InvoiceType.PURCHASE -> {
                    raw += Raw(invoice.timestamp, 0, "فاتورة شراء", invoice.id, "", invoice.totalAmount, 0L)
                    if (paid > 0L) raw += Raw(invoice.timestamp, 1, "دفعة مع الفاتورة", invoice.id, "", 0L, paid)
                }
                Invoice.InvoiceType.SALE_RETURN -> {
                    val debt = (invoice.totalAmount - paid).coerceAtLeast(0L)
                    raw += Raw(invoice.timestamp, 0, "مرتجع بيع", invoice.id, "", 0L, debt)
                }
                Invoice.InvoiceType.PURCHASE_RETURN -> {
                    val debt = (invoice.totalAmount - paid).coerceAtLeast(0L)
                    raw += Raw(invoice.timestamp, 0, "مرتجع شراء", invoice.id, "", 0L, debt)
                }
            }
        }
        repository.vouchers.filter { it.contactId == contact.id }.forEach { voucher ->
            val label = if (voucher.type == Voucher.VoucherType.RECEIPT) "سند قبض" else "سند صرف"
            raw += Raw(voucher.timestamp, 0, label, voucher.id, voucher.notes.trim(), 0L, voucher.amount)
        }
        raw.sortBy { it.timestamp }
        var balance = 0L
        val rows = ArrayList<ContactLedgerRow>(raw.size)
        raw.forEach { row ->
            balance = balance + row.charge - row.settle
            rows += ContactLedgerRow(row.timestamp, row.label, row.reference, row.note, row.charge, row.settle, balance)
        }
        return rows.reversed()
    }

    data class Summary(
        val invoices: Int,
        val vouchers: Int,
        val totalCharges: Money,
        val totalSettled: Money,
    )

    fun summary(rows: List<ContactLedgerRow>): Summary = Summary(
        invoices = rows.count { it.label.startsWith("فاتورة") || it.label.startsWith("مرتجع") },
        vouchers = rows.count { it.label.startsWith("سند") },
        totalCharges = rows.sumOf { it.charge },
        totalSettled = rows.sumOf { it.settle },
    )
}
