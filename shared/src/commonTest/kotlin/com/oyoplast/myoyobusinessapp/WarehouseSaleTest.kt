package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-WH-01: a sale or purchase names its warehouse and only that warehouse's stock moves. */
class WarehouseSaleTest {
    private fun item(q: Double) = InvoiceItem("p", "صنف", q, 300, (q * 300).toLong())

    @Test fun saleAndPurchaseUseTheChosenWarehouseAndReturnsGoBackThere() {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.addWarehouse("W1", "فرع عدن"))
        assertTrue(repo.transferStock("t1", "p", "MAIN", "W1", 3.0, "نقل"))
        assertEquals(3.0, repo.warehouseQuantity("p", "W1"))
        assertEquals(7.0, repo.warehouseQuantity("p", "MAIN"))

        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0)), 0, 0, warehouseId = "W1"))
        assertEquals(1.0, repo.warehouseQuantity("p", "W1"))
        assertEquals(7.0, repo.warehouseQuantity("p", "MAIN"))
        assertEquals(8.0, repo.products.single().stockQuantity)
        assertFalse(repo.processSale("c", "عميل", listOf(item(2.0)), 0, 0, warehouseId = "W1"))
        assertFalse(repo.processSale("c", "عميل", listOf(item(9.0)), 0, 0))
        assertFalse(repo.processSale("c", "عميل", listOf(item(1.0)), 0, 0, warehouseId = "W9"))

        assertTrue(repo.processPurchase("s", "مورد", listOf(item(5.0)), 0, warehouseId = "W1"))
        assertEquals(6.0, repo.warehouseQuantity("p", "W1"))
        assertEquals(13.0, repo.products.single().stockQuantity)
        assertEquals(7.0, repo.warehouseQuantity("p", "MAIN"))

        val sale = repo.invoices.first { it.type == Invoice.InvoiceType.SALE && it.warehouseId == "W1" }
        assertTrue(repo.returnInvoicePart("1", sale.id, mapOf("p" to 2.0)))
        assertEquals(8.0, repo.warehouseQuantity("p", "W1"))
        assertEquals(7.0, repo.warehouseQuantity("p", "MAIN"))
        assertEquals(15.0, repo.products.single().stockQuantity)
    }
}
