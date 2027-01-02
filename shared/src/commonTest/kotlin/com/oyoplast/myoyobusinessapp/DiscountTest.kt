package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-DISC-01: a sale discount is a contra-revenue account, not a hidden lower sale price. */
class DiscountTest {
    private fun repository() = BusinessRepository().apply {
        assertTrue(addProduct(Product("p", "شاي", "1", 400, 1000, 0.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(processPurchase("s", "مورد", listOf(item(10.0, 400L)), 0L))
    }

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "شاي", quantity, price, (quantity * price).toLong())

    @Test fun discountIsCreditedToSalesGrossAndDebitedToDiscountAllowed() {
        val repo = repository()
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 1000L)), 0L, 100L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals(1900L, invoice.totalAmount)
        assertEquals(100L, invoice.discount)
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(2000L, accounts.getValue("401").balance)
        assertEquals(-100L, accounts.getValue("405").balance)
        assertEquals(1900L, accounts.getValue("103").balance)
        assertEquals(1900L, repo.accountingEngine.financialReport().revenue)
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun partialReturnsReverseTheDiscountProportionally() {
        val repo = repository()
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 1000L)), 0L, 100L))
        val sale = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertTrue(repo.returnInvoicePart("1", sale.id, mapOf("p" to 1.0)))
        val first = repo.invoices.single { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(950L, first.totalAmount)
        assertEquals(50L, first.discount)
        assertTrue(repo.returnInvoicePart("2", sale.id, mapOf("p" to 1.0)))
        val after = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(0L, after.getValue("401").balance)
        assertEquals(0L, after.getValue("405").balance)
        assertEquals(0L, after.getValue("103").balance)
        assertEquals(0L, repo.accountingEngine.financialReport().revenue)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun discountWithVatKeepsBothAccountsBalanced() {
        val repo = repository()
        assertTrue(repo.setTax(500, false))
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 1000L)), 0L, 100L))
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(2000L, accounts.getValue("401").balance)
        assertEquals(-100L, accounts.getValue("405").balance)
        assertEquals(95L, accounts.getValue("214").balance)
        assertEquals(1995L, accounts.getValue("103").balance)
        val sale = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertTrue(repo.returnInvoicePart("1", sale.id, mapOf("p" to 2.0)))
        val after = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(0L, after.getValue("401").balance)
        assertEquals(0L, after.getValue("405").balance)
        assertEquals(0L, repo.accountingEngine.financialReport().revenue)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
