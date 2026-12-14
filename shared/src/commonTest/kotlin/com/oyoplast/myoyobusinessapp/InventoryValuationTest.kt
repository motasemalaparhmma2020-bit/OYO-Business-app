package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class InventoryValuationTest {
    private fun item(qty: Double, price: Long) = InvoiceItem("p", "Product", qty, price, (qty * price).toLong())
    private fun book(repo: BusinessRepository) =
        repo.accountingEngine.getAccounts().single { it.id == AccountingEngine.ACC_INVENTORY }.balance

    @Test fun openingAndWeightedAverageReconcile() {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "Product", "1", 100, 300, 10.0, "General", "piece")))
        assertTrue(repo.addContact(Contact("s", "Supplier", "", Contact.ContactType.SUPPLIER, 0)))
        assertEquals(1000L, book(repo))
        assertTrue(repo.processPurchase("s", "Supplier", listOf(item(10.0, 200)), 0))
        assertEquals(150L, repo.products.single().buyPrice)
        assertEquals(3000L, book(repo))
        assertTrue(repo.processSale(null, null, listOf(item(4.0, 300)), 1200, 0))
        assertEquals(2400L, repo.products.single().inventoryValue)
        assertEquals(2400L, book(repo))
        assertEquals(600L, repo.accountingEngine.calculateNetProfit())
    }

    @Test fun sellingRemainderClearsRoundingResidual() {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "Product", "1", 100, 300, 1.0, "General", "piece")))
        assertTrue(repo.addContact(Contact("s", "Supplier", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.processPurchase("s", "Supplier", listOf(item(2.0, 101)), 0))
        repeat(3) { assertTrue(repo.processSale(null, null, listOf(item(1.0, 300)), 300, 0)) }
        assertEquals(0.0, repo.products.single().stockQuantity)
        assertEquals(0L, repo.products.single().inventoryValue)
        assertEquals(0L, book(repo))
        assertEquals(598L, repo.accountingEngine.calculateNetProfit())
    }

    @Test fun openingDebtsAndDuplicateRecords() {
        val repo = BusinessRepository()
        val customer = Contact("c", "Customer", "", Contact.ContactType.CUSTOMER, 800)
        val supplier = Contact("s", "Supplier", "", Contact.ContactType.SUPPLIER, 500)
        assertTrue(repo.addContact(customer))
        assertTrue(repo.addContact(supplier))
        assertFalse(repo.addContact(customer))
        assertEquals(800L, repo.accountingEngine.getTotalAssets())
        assertEquals(500L, repo.accountingEngine.getTotalLiabilities())
        assertEquals(2, repo.accountingEngine.getJournalEntries().size)
        assertEquals("-0.50 ر.ي", (-50L).toFormattedMoney())
    }
}
