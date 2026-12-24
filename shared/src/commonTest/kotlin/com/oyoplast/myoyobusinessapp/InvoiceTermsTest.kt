package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-INV-02 (B6): notes and a due date are stored on the invoice and never touch the ledger. */
class InvoiceTermsTest {
    private class MemoryStore : BusinessStore {
        var value: String? = null
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    @Test fun saleAndPurchaseKeepNotesAndDueDateAcrossReload() {
        val store = MemoryStore()
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "شاي", "1", 400, 1000, 0.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        val item = InvoiceItem("p", "شاي", 10.0, 400, 4000)
        val due = 200L * 86_400_000L
        assertTrue(repo.processPurchase("s", "مورد", listOf(item), 0L, notes = "  بضاعة الموسم  ", dueDate = due))
        val saleItem = InvoiceItem("p", "شاي", 2.0, 1000, 2000)
        assertTrue(repo.processSale("c", "عميل", listOf(saleItem), 0L, 0L, notes = "تسليم المحل", dueDate = due))
        val purchase = repo.invoices.single { it.type == Invoice.InvoiceType.PURCHASE }
        assertEquals("بضاعة الموسم", purchase.notes)
        assertEquals(due, purchase.dueDate)
        val sale = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals("تسليم المحل", sale.notes)
        assertEquals(due, sale.dueDate)
        assertEquals(1900L, sale.totalAmount)
        val reopened = BusinessRepository(store)
        assertEquals("تسليم المحل", reopened.invoices.single { it.type == Invoice.InvoiceType.SALE }.notes)
        assertEquals(due, reopened.invoices.single { it.type == Invoice.InvoiceType.SALE }.dueDate)
        assertTrue(reopened.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun notesAreOptionalAndTrimmed() {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "شاي", "1", 400, 1000, 0.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "شاي", 1.0, 400, 400)), 400L, notes = "   "))
        val invoice = repo.invoices.single()
        assertEquals("", invoice.notes)
        assertNull(invoice.dueDate)
    }
}
