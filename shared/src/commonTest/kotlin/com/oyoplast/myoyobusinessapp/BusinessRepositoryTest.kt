package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class BusinessRepositoryTest {
    private fun repository() = BusinessRepository().apply {
        addProduct(Product("p", "Product", "1", 400L, 600L, 0.0, "General", "piece"))
        addContact(Contact("s", "Supplier", "", Contact.ContactType.SUPPLIER, 0L))
        addContact(Contact("c", "Customer", "", Contact.ContactType.CUSTOMER, 0L))
        assertTrue(processPurchase("s", "Supplier", listOf(item(10.0, 400)), 0))
    }

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "Product", quantity, price, (quantity * price).toLong())

    @Test fun purchaseSaleAndReceiptReconcile() {
        val repo = repository()
        assertTrue(repo.processSale("c", "Customer", listOf(item(2.0, 600)), 0, 0))
        assertEquals(8.0, repo.products.single().stockQuantity)
        assertEquals(1200L, repo.contacts.first { it.id == "c" }.balance)
        assertEquals(400L, repo.accountingEngine.calculateNetProfit())
        val receipt = Voucher("receipt-1", Voucher.VoucherType.RECEIPT, "c", "Customer", 1200, 0, "")
        assertTrue(repo.addVoucher(receipt))
        assertFalse(repo.addVoucher(receipt))
        assertEquals(0L, repo.contacts.first { it.id == "c" }.balance)
        assertEquals(1, repo.vouchers.size)
    }

    @Test fun rejectedTransactionsLeaveStateUnchanged() {
        val repo = repository()
        val products = repo.products.toList()
        val contacts = repo.contacts.toList()
        val entries = repo.accountingEngine.getJournalEntries()
        val invoices = repo.invoices.toList()
        assertFalse(repo.processSale("c", "Customer", listOf(item(11.0, 600)), 0, 0))
        assertFalse(repo.processSale("c", "Customer", listOf(item(6.0, 600), item(6.0, 600)), 0, 0))
        assertFalse(repo.processSale("c", "Customer", listOf(item(1.0, 600)), 601, 0))
        assertFalse(repo.processSale("missing", null, listOf(item(1.0, 600)), 0, 0))
        assertFalse(repo.processSale("c", "Customer", listOf(item(1.0, 600)), 0, -1))
        assertFalse(repo.processPurchase("s", "Supplier", listOf(item(1.0, 400).copy(productId = "missing")), 0))
        assertFalse(repo.addVoucher(Voucher("bad", Voucher.VoucherType.RECEIPT, "missing", null, 1, 0, "")))
        assertEquals(products, repo.products.toList())
        assertEquals(contacts, repo.contacts.toList())
        assertEquals(entries, repo.accountingEngine.getJournalEntries())
        assertEquals(invoices, repo.invoices.toList())
    }
}
