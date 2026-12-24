package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.DemoRole
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-STAFF-02: an approved cashier sale is a real invoice, journal entry and stock movement. */
class StaffSalePostingTest {
    private fun repository() = BusinessRepository().apply {
        addProduct(Product("p", "Product", "1", 400L, 600L, 0.0, "General", "piece"))
        addContact(Contact("s", "Supplier", "", Contact.ContactType.SUPPLIER, 0L))
        assertTrue(processPurchase("s", "Supplier", listOf(item(10.0, 400L)), 0))
    }

    private fun item(quantity: Double, price: Long = 600L) =
        InvoiceItem("p", "Product", quantity, price, (quantity * price).toLong())

    @Test fun approvedStaffSalePostsInvoiceJournalAndStock() {
        val repo = repository()
        assertTrue(repo.postStaffSale("sale-1", null, null, listOf(item(2.0)), 1200L, 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals("INV-STAFF-sale-1", invoice.id)
        assertEquals(Invoice.InvoiceType.SALE, invoice.type)
        assertEquals(1200L, invoice.totalAmount)
        assertEquals(8.0, repo.products.single().stockQuantity)
        val journal = repo.accountingEngine.getJournalEntries()
        assertTrue(journal.any { it.id == "JE-INV-STAFF-sale-1" })
        assertTrue(journal.any { it.id == "JE-COGS-INV-STAFF-sale-1" })
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(1200L, accounts.getValue("401").balance)
        assertEquals(800L, accounts.getValue("501").balance)
        assertEquals(3200L, accounts.getValue("102").balance)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun repeatedApprovalNeverPostsTwice() {
        val repo = repository()
        assertTrue(repo.postStaffSale("sale-1", null, null, listOf(item(2.0)), 1200L, 0L))
        val journal = repo.accountingEngine.getJournalEntries().size
        assertTrue(repo.postStaffSale("sale-1", null, null, listOf(item(2.0)), 1200L, 0L))
        assertEquals(1, repo.invoices.count { it.type == Invoice.InvoiceType.SALE })
        assertEquals(8.0, repo.products.single().stockQuantity)
        assertEquals(journal, repo.accountingEngine.getJournalEntries().size)
        assertTrue(repo.postStaffSale(" sale-1 ", null, null, listOf(item(2.0)), 1200L, 0L))
        assertEquals(1, repo.invoices.count { it.type == Invoice.InvoiceType.SALE })
    }

    @Test fun rejectedStaffSaleLeavesTheBookUntouched() {
        val repo = repository()
        val stock = repo.products.single().stockQuantity
        val journal = repo.accountingEngine.getJournalEntries().size
        assertFalse(repo.postStaffSale("sale-2", null, null, listOf(item(11.0)), 6600L, 0L))
        assertFalse(repo.postStaffSale("sale-3", null, null, listOf(InvoiceItem("missing", "x", 1.0, 10L, 10L)), 10L, 0L))
        assertFalse(repo.postStaffSale("sale-4", null, null, listOf(item(1.0)), 601L, 0L))
        assertFalse(repo.postStaffSale("", null, null, listOf(item(1.0)), 600L, 0L))
        assertEquals(stock, repo.products.single().stockQuantity)
        assertEquals(journal, repo.accountingEngine.getJournalEntries().size)
        assertTrue(repo.invoices.none { it.type == Invoice.InvoiceType.SALE })
    }

    @Test fun observerRoleCannotApproveASale() {
        val repo = repository()
        repo.selectDemoRole(DemoRole.OBSERVER)
        assertFalse(repo.postStaffSale("sale-5", null, null, listOf(item(1.0)), 600L, 0L))
        assertTrue(repo.invoices.none { it.type == Invoice.InvoiceType.SALE })
    }
}
