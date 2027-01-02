package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-TAX-02: what the screen shows before saving is exactly what gets posted. */
class InvoicePreviewTest {
    private class MemoryStore : BusinessStore {
        var value: String? = null
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    private fun repository() = BusinessRepository(MemoryStore()).apply {
        assertTrue(addProduct(Product("p", "شاي", "1", 400, 1000, 0.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    /** Ten units at 400 so sales have stock. */
    private fun BusinessRepository.stock() {
        assertTrue(processPurchase("s", "مورد", listOf(line(10.0, 400L)), 0L))
    }

    private fun line(quantity: Double, price: Long = 1000L) =
        InvoiceItem("p", "شاي", quantity, price, (quantity * price).toLong())

    @Test fun exclusiveSalePreviewEqualsPostedInvoice() {
        val repo = repository()
        repo.stock()
        assertTrue(repo.setTax(500, false))
        val preview = repo.previewSaleTotals(listOf(line(2.0)), 0L)
        assertNotNull(preview)
        assertEquals(2000L, preview.subtotal)
        assertEquals(100L, preview.tax)
        assertEquals(2100L, preview.total)
        assertEquals(2000L, preview.netOfTax)

        assertTrue(repo.processSale("c", "عميل", listOf(line(2.0)), 0L, 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals(invoice.totalAmount, preview.total)
        assertEquals(invoice.taxAmount, preview.tax)
        assertEquals(invoice.totalAmount - invoice.paidAmount, preview.total)
    }

    @Test fun inclusiveSalePreviewEqualsPostedInvoice() {
        val repo = repository()
        repo.stock()
        assertTrue(repo.setTax(500, true))
        val preview = repo.previewSaleTotals(listOf(line(2.0, 1050L)), 0L)
        assertNotNull(preview)
        assertEquals(2100L, preview.subtotal)
        assertEquals(100L, preview.tax)
        assertEquals(2100L, preview.total)

        assertTrue(repo.processSale("c", "عميل", listOf(line(2.0, 1050L)), 0L, 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals(invoice.totalAmount, preview.total)
        assertEquals(invoice.taxAmount, preview.tax)
    }

    @Test fun discountIsTakenBeforeExclusiveTaxAndRemainingFollowsIt() {
        val repo = repository()
        repo.stock()
        assertTrue(repo.setTax(1000, false))
        val preview = repo.previewSaleTotals(listOf(line(4.0)), 500L)
        assertNotNull(preview)
        assertEquals(4000L, preview.subtotal)
        assertEquals(500L, preview.discount)
        assertEquals(3500L, preview.net)
        assertEquals(350L, preview.tax)
        assertEquals(3850L, preview.total)

        assertTrue(repo.processSale("c", "عميل", listOf(line(4.0)), 1000L, 500L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals(3850L, invoice.totalAmount)
        assertEquals(350L, invoice.taxAmount)
        assertEquals(500L, invoice.discount)
        // The screen's "المتبقي" is total - paid, the same as the customer's debt on the invoice.
        assertEquals(2850L, preview.total - 1000L)
        assertEquals(2850L, repo.contacts.single { it.id == "c" }.balance)
    }

    @Test fun exclusivePurchasePreviewEqualsPostedInvoice() {
        val repo = repository()
        assertTrue(repo.setTax(1000, false))
        val preview = repo.previewPurchaseTotals(listOf(line(10.0, 400L)))
        assertNotNull(preview)
        assertEquals(4000L, preview.subtotal)
        assertEquals(400L, preview.tax)
        assertEquals(4400L, preview.total)

        assertTrue(repo.processPurchase("s", "مورد", listOf(line(10.0, 400L)), 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.PURCHASE }
        assertEquals(invoice.totalAmount, preview.total)
        assertEquals(invoice.taxAmount, preview.tax)
        assertEquals(4400L, repo.contacts.single { it.id == "s" }.balance)
    }

    @Test fun inclusivePurchasePreviewEqualsPostedInvoice() {
        val repo = repository()
        assertTrue(repo.setTax(500, true))
        val preview = repo.previewPurchaseTotals(listOf(line(10.0, 420L)))
        assertNotNull(preview)
        assertEquals(4200L, preview.subtotal)
        assertEquals(200L, preview.tax)
        assertEquals(4200L, preview.total)

        assertTrue(repo.processPurchase("s", "مورد", listOf(line(10.0, 420L)), 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.PURCHASE }
        assertEquals(invoice.totalAmount, preview.total)
        assertEquals(invoice.taxAmount, preview.tax)
    }

    @Test fun previewRejectsInvalidInputAndStaysFlatWithoutTax() {
        val repo = repository()
        assertNull(repo.previewSaleTotals(emptyList(), 0L))
        assertNull(repo.previewSaleTotals(listOf(line(1.0)), 1000L))
        assertNull(repo.previewSaleTotals(listOf(line(1.0)), -1L))
        assertTrue(repo.setTax(0, false))
        val flat = repo.previewPurchaseTotals(listOf(line(2.0, 400L)))
        assertNotNull(flat)
        assertEquals(0L, flat.tax)
        assertEquals(800L, flat.total)
    }
}
