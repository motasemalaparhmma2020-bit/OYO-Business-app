package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** Boundary values around the financial engines; complements the existing suites. */
class ExceptionalBoundaryTest {
    private fun business() = BusinessRepository().apply {
        assertTrue(addProduct(Product("p", "Product", "1", 400L, 600L, 0.0, "General", "piece")))
        assertTrue(addContact(Contact("c", "Customer", "", Contact.ContactType.CUSTOMER, 0L)))
        assertTrue(addContact(Contact("s", "Supplier", "", Contact.ContactType.SUPPLIER, 0L)))
        assertTrue(processPurchase("s", "Supplier", listOf(item(10.0, 400)), 0))
    }

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "Product", quantity, price, (quantity * price).toLong())

    @Test fun saleBoundaryValuesAreRejectedWithoutStateChange() {
        val repo = business()
        val entries = repo.accountingEngine.getJournalEntries()
        val stock = repo.products.single().stockQuantity
        // Discount equal to the total, credit without a customer, overpayment,
        // zero/negative quantity and an empty cart are all invalid.
        assertFalse(repo.processSale("c", "Customer", listOf(item(1.0, 600)), 0, 600))
        assertFalse(repo.processSale(null, null, listOf(item(1.0, 600)), 0, 0))
        assertFalse(repo.processSale("c", "Customer", listOf(item(1.0, 600)), 601, 0))
        assertFalse(repo.processSale("c", "Customer", listOf(item(0.0, 600)), 0, 0))
        assertFalse(repo.processSale("c", "Customer", listOf(item(-1.0, 600)), 0, 0))
        assertFalse(repo.processSale("c", "Customer", emptyList(), 0, 0))
        assertEquals(entries, repo.accountingEngine.getJournalEntries())
        assertEquals(stock, repo.products.single().stockQuantity)
        assertEquals(0L, repo.contacts.first { it.id == "c" }.balance)
    }

    @Test fun productAndContactBoundariesAreRejected() {
        val repo = business()
        assertFalse(repo.addProduct(Product("x", "Negative price", "2", 100, -1, 1.0, "G", "piece")))
        assertFalse(repo.addProduct(Product("x", "Negative buy", "3", -1, 100, 1.0, "G", "piece")))
        assertFalse(repo.addProduct(Product("x", "Negative stock", "4", 100, 100, -1.0, "G", "piece")))
        assertFalse(repo.addProduct(Product("p", "Duplicate id", "5", 100, 100, 1.0, "G", "piece")))
        assertFalse(repo.addProduct(Product("y", "Duplicate barcode", "1", 100, 100, 1.0, "G", "piece")))
        assertFalse(repo.addContact(Contact("c", "Duplicate", "", Contact.ContactType.CUSTOMER, 0)))
        assertFalse(repo.addContact(Contact("z", "Negative", "", Contact.ContactType.CUSTOMER, -1)))
        assertEquals(1, repo.products.size)
        assertEquals(2, repo.contacts.size)
    }

    @Test fun unpricedDraftMayBeInventoriedButCannotBeSoldForZero() {
        val repo = business()
        assertTrue(repo.addProduct(Product("draft", "Unpriced stock", "2", 100, 0, 1.0, "G", "piece", published = false)))
        val draft = repo.products.single { it.id == "draft" }
        assertEquals(100L, draft.inventoryValue)
        assertFalse(draft.published)
        val before = repo.accountingEngine.getJournalEntries()
        assertFalse(repo.processSale("c", "Customer", listOf(InvoiceItem("draft", "Unpriced stock", 1.0, 0L, 0L)), 0, 0))
        assertEquals(before, repo.accountingEngine.getJournalEntries())
        assertEquals(1.0, repo.products.single { it.id == "draft" }.stockQuantity)
    }

    @Test fun purchaseOverpaymentAndOversellAreRejected() {
        val repo = business()
        assertFalse(repo.processPurchase("s", "Supplier", listOf(item(1.0, 400)), 401))
        assertFalse(repo.processSale("c", "Customer", listOf(item(11.0, 600)), 0, 0))
        assertEquals(10.0, repo.products.single().stockQuantity)
    }

    @Test fun personalTransferAndBudgetBoundariesAreRejected() {
        val repo = PersonalRepository()
        assertTrue(repo.post("1", PersonalKind.INCOME, 1_000, "income"))
        val before = repo.totals
        assertFalse(repo.transfer("2", "MAIN", "MAIN", 100))
        assertFalse(repo.transfer("3", "MAIN", "MAIN", 0))
        assertFalse(repo.transfer("4", "MAIN", "MISSING", 100))
        assertFalse(repo.transfer("5", "MAIN", "MAIN", -5))
        assertFalse(repo.setBudget("2026-01", "Food", 0))
        assertEquals(before, repo.totals)
        assertEquals(1, repo.entries.size)
    }
}

