package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.financialReport
import kotlin.test.*

class PartialReturnsTest {
    private class Store : BusinessStore {
        var value: String? = null
        var reject = false
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (reject || value != expected) return false
            value = next
            return true
        }
    }
    private fun seed(store: Store = Store()) = BusinessRepository(store).apply {
        assertTrue(addProduct(Product("p", "صنف", "", 100, 101, 10.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    @Test fun cumulativeDiscountPaymentAndCostRoundExactly() {
        val store = Store()
        val repo = seed(store)
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 3.0, 101, 303)), 100, 2, FundsAccount.BANK))
        val original = repo.invoices.single()
        assertTrue(repo.returnInvoicePart("10000", original.id, mapOf("p" to 1.0)))
        val first = repo.invoices.last()
        assertEquals(100L, first.totalAmount)
        assertEquals(33L, first.paidAmount)
        // OYO-DISC-01: the discount is prorated with floor, so the first share is 0 and the
        // remainder is allocated to the later returns (the total below still equals 2).
        assertEquals(0L, first.discount)
        assertEquals(2.0, repo.remainingReturnQuantity(original.id, "p"))
        val reopened = BusinessRepository(store)
        assertTrue(reopened.returnInvoicePart("10001", original.id, mapOf("p" to 1.0)))
        assertTrue(reopened.returnInvoice(original.id))
        val returns = reopened.invoices.drop(1)
        assertEquals(301L, returns.sumOf { it.totalAmount })
        assertEquals(100L, returns.sumOf { it.paidAmount })
        assertEquals(2L, returns.sumOf { it.discount })
        assertEquals(300L, returns.flatMap { it.items }.sumOf { it.postedCost!! })
        assertEquals(original, reopened.invoices.first())
        assertTrue(reopened.isFullyReturned(original.id))
        assertEquals(10.0, reopened.products.single().stockQuantity)
        assertEquals(1000L, reopened.products.single().inventoryValue)
        assertEquals(0L, reopened.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, reopened.contacts.first { it.id == "c" }.balance)
        assertEquals(0L, reopened.accountingEngine.calculateNetProfit())
        assertTrue(reopened.accountingEngine.financialReport().positionBalanced)
    }

    @Test fun duplicateExcessInvalidAndFailedSavePreserveState() {
        val store = Store()
        val repo = seed(store)
        assertTrue(repo.processSale(null, null, listOf(InvoiceItem("p", "صنف", 3.0, 101, 303)), 303, 0))
        val id = repo.invoices.single().id
        assertTrue(repo.returnInvoicePart("10000", id, mapOf("p" to 1.0)))
        val before = repo.exportBusinessBackup()
        assertFalse(repo.returnInvoicePart("10000", id, mapOf("p" to 1.0)))
        assertFalse(repo.returnInvoicePart("10001", id, mapOf("p" to 3.0)))
        assertFalse(repo.returnInvoicePart("10001", id, mapOf("p" to -1.0)))
        assertFalse(repo.returnInvoicePart("10001", id, mapOf("unknown" to 1.0)))
        store.reject = true
        assertFalse(repo.returnInvoicePart("10001", id, mapOf("p" to 1.0)))
        assertEquals(before, repo.exportBusinessBackup())
        assertEquals(before, BusinessRepository(store).exportBusinessBackup())
    }

    @Test fun partialPurchaseReducesStockAndPayable() {
        val repo = seed()
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "صنف", 5.0, 100, 500)), 0))
        val id = repo.invoices.single().id
        assertTrue(repo.returnInvoicePart("1", id, mapOf("p" to 2.0)))
        assertEquals(13.0, repo.products.single().stockQuantity)
        assertEquals(1300L, repo.products.single().inventoryValue)
        assertEquals(300L, repo.contacts.first { it.id == "s" }.balance)
        assertTrue(repo.returnInvoice(id))
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(0L, repo.contacts.first { it.id == "s" }.balance)
    }

    @Test fun fractionalReturnsUseHistoricalCostAfterNewPurchase() {
        val repo = seed()
        assertTrue(repo.processSale(null, null, listOf(InvoiceItem("p", "صنف", 2.0, 101, 202)), 202, 0))
        val id = repo.invoices.single().id
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "صنف", 2.0, 300, 600)), 0))
        assertTrue(repo.returnInvoicePart("1", id, mapOf("p" to 0.5)))
        assertEquals(1450L, repo.products.single().inventoryValue)
        assertTrue(repo.returnInvoice(id))
        assertEquals(1600L, repo.products.single().inventoryValue)
    }
}
