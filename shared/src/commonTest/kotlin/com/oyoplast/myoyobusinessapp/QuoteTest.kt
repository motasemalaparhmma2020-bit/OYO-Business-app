package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-QUOTE-01/02 (B13): an offer posts nothing until accepted, then posts its invoice once. */
class QuoteTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    private fun seeded(store: BusinessStore = Store()): BusinessRepository = BusinessRepository(store).apply {
        assertTrue(addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    private fun item(quantity: Double) = InvoiceItem("p", "صنف", quantity, 300, (quantity * 300).toLong())

    @Test fun quotePostsNothingUntilAcceptedThenPostsOneInvoice() {
        val store = Store()
        val repo = seeded(store)
        assertTrue(repo.createQuote(false, "c", "عميل", listOf(item(2.0)), "عرض سعر"))
        val quote = repo.quotes.single()
        assertEquals(600L, quote.totalAmount)
        assertEquals("MAIN", quote.branchId)
        assertTrue(repo.invoices.isEmpty())
        assertEquals(10.0, repo.products.single().stockQuantity)

        assertTrue(repo.convertQuote(quote.id))
        assertNotNull(repo.quotes.single().acceptedAt)
        val invoice = repo.invoices.single()
        assertEquals(Invoice.InvoiceType.SALE, invoice.type)
        assertEquals(600L, invoice.totalAmount)
        assertEquals("عرض سعر", invoice.notes)
        assertEquals(8.0, repo.products.single().stockQuantity)
        assertEquals(600L, repo.contacts.single { it.id == "c" }.balance)
        assertFalse(repo.convertQuote(quote.id))
        assertEquals(1, repo.invoices.size)

        val reopened = BusinessRepository(store)
        assertNotNull(reopened.quotes.single().acceptedAt)
        assertTrue(store.data!!.startsWith("15:OYO-BUSINESS-19"))
    }

    @Test fun cancelledQuoteNeverBecomesAnInvoiceAndPurchaseOrderWorks() {
        val repo = seeded()
        assertTrue(repo.createQuote(false, "c", "عميل", listOf(item(1.0)), "عرض"))
        val sale = repo.quotes.last().id
        assertFalse(repo.cancelQuote(sale, "  "))
        assertTrue(repo.cancelQuote(sale, "العميل رفض"))
        assertFalse(repo.convertQuote(sale))
        assertTrue(repo.invoices.isEmpty())

        assertTrue(repo.createQuote(true, "s", "مورد", listOf(InvoiceItem("p", "صنف", 3.0, 100, 300)), "أمر شراء"))
        val order = repo.quotes.last()
        assertTrue(order.purchase)
        assertTrue(repo.convertQuote(order.id))
        val invoice = repo.invoices.single()
        assertEquals(Invoice.InvoiceType.PURCHASE, invoice.type)
        assertEquals(300L, invoice.totalAmount)
        assertEquals(13.0, repo.products.single().stockQuantity)
        assertEquals(300L, repo.contacts.single { it.id == "s" }.balance)
        assertFalse(repo.createQuote(false, "c", "عميل", emptyList()))
    }
}
