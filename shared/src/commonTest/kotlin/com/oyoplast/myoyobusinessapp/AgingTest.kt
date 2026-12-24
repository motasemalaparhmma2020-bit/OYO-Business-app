package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.receivableAging
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.Voucher
import kotlin.test.*

/** OYO-AGING-01 (B5): receipts settle the oldest invoice first; age buckets follow the invoice date. */
class AgingTest {
    private fun invoice(id: String, contactId: String, total: Long, at: Long, paid: Long = 0L) =
        Invoice(id, Invoice.InvoiceType.SALE, contactId, "أحمد", emptyList(), total, paid, 0L, at,
            Invoice.InvoiceStatus.COMPLETED)

    private fun receipt(id: String, contactId: String, amount: Long, at: Long) =
        Voucher(id, Voucher.VoucherType.RECEIPT, contactId, "أحمد", amount, at, "")

    private val day = 86_400_000L
    private val now = 200 * day

    @Test fun fifoReceiptClearsTheOldestInvoiceAndAgesTheRest() {
        val invoices = listOf(
            invoice("A", "c", 1000, now - 100 * day),
            invoice("B", "c", 2000, now - 70 * day),
            invoice("C", "c", 3000, now - 10 * day),
        )
        val vouchers = listOf(receipt("v1", "c", 1500, now - 5 * day))
        val row = receivableAging(invoices, vouchers, now).single()
        assertEquals(0L, row.days91)           // A fully settled, 500 of B applied
        assertEquals(1500L, row.days61)        // B: 2000 - 500
        assertEquals(3000L, row.current)       // C untouched
        assertEquals(4500L, row.total)
    }
}
