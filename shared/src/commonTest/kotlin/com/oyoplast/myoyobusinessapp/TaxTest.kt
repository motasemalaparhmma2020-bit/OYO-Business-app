package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-TAX-01: one VAT rate per shop, added to the invoice or extracted when prices include it. */
class TaxTest {
    private class MemoryStore : BusinessStore {
        var value: String? = null
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    private fun repository(store: BusinessStore? = null) = BusinessRepository(store).apply {
        assertTrue(addProduct(Product("p", "شاي", "1", 400, 1000, 0.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    /** Ten units at 400 = 4000 cost, bought before any tax is switched on. */
    private fun BusinessRepository.stock() {
        assertTrue(processPurchase("s", "مورد", listOf(line(10.0, 400L)), 0L))
    }

    private fun line(quantity: Double, price: Long = 1000L) =
        InvoiceItem("p", "شاي", quantity, price, (quantity * price).toLong())

    @Test fun exclusiveTaxIsAddedToTheInvoiceAndToTaxPayable() {
        val repo = repository()
        repo.stock()
        assertTrue(repo.setTax(500, false))
        assertTrue(repo.processSale("c", "عميل", listOf(line(2.0)), 0L, 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals(2100L, invoice.totalAmount)
        assertEquals(100L, invoice.taxAmount)
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(2000L, accounts.getValue("401").balance)
        assertEquals(100L, accounts.getValue("214").balance)
        assertEquals(2100L, repo.contacts.single { it.id == "c" }.balance)
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun inclusiveTaxIsExtractedFromTheEnteredPrice() {
        val repo = repository()
        repo.stock()
        assertTrue(repo.setTax(500, true))
        assertTrue(repo.processSale("c", "عميل", listOf(line(2.0, 1050L)), 0L, 0L))
        val invoice = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertEquals(2100L, invoice.totalAmount)
        assertEquals(100L, invoice.taxAmount)
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(2000L, accounts.getValue("401").balance)
        assertEquals(100L, accounts.getValue("214").balance)
    }

    @Test fun purchaseRecordsInputTaxAndKeepsInventoryAtNetCost() {
        val repo = repository()
        assertTrue(repo.setTax(500, false))
        assertTrue(repo.processPurchase("s", "مورد", listOf(line(10.0, 400L)), 0L))
        val invoice = repo.invoices.single()
        assertEquals(4200L, invoice.totalAmount)
        assertEquals(200L, invoice.taxAmount)
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(4000L, accounts.getValue("102").balance,
            "inventory=" + accounts.getValue("102").balance + " input=" + accounts.getValue("124").balance)
        assertEquals(200L, accounts.getValue("124").balance)
        assertEquals(4200L, repo.contacts.single { it.id == "s" }.balance)
        assertEquals(400L, repo.products.single().buyPrice)
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun creditSaleReturnReversesTheTaxPortion() {
        val repo = repository()
        repo.stock()
        assertTrue(repo.setTax(500, false))
        assertTrue(repo.processSale("c", "عميل", listOf(line(2.0)), 0L, 0L))
        val sale = repo.invoices.single { it.type == Invoice.InvoiceType.SALE }
        assertTrue(repo.returnInvoicePart("1", sale.id, mapOf("p" to 2.0)))
        val credit = repo.invoices.single { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(2100L, credit.totalAmount)
        assertEquals(100L, credit.taxAmount)
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(0L, accounts.getValue("214").balance)
        assertEquals(0L, accounts.getValue("401").balance)
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun purchaseReturnReversesInputTax() {
        val repo = repository()
        assertTrue(repo.setTax(500, false))
        assertTrue(repo.processPurchase("s", "مورد", listOf(line(10.0, 400L)), 0L))
        val purchase = repo.invoices.single()
        assertTrue(repo.returnInvoicePart("2", purchase.id, mapOf("p" to 10.0)))
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(0L, accounts.getValue("124").balance)
        assertEquals(0L, accounts.getValue("102").balance)
        assertEquals(0L, repo.contacts.single { it.id == "s" }.balance)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun taxSettingsSurviveReloadAndRejectInvalidRates() {
        val store = MemoryStore()
        val repo = repository(store)
        repo.stock()
        assertFalse(repo.setTax(-1L, false))
        assertFalse(repo.setTax(5001L, true))
        assertTrue(repo.setTax(500, true))
        assertTrue(repo.processSale(null, null, listOf(line(1.0, 1050L)), 1050L, 0L))
        val reopened = BusinessRepository(store)
        assertEquals(500L, reopened.taxRateBp)
        assertTrue(reopened.taxInclusive)
        assertEquals(50L, reopened.invoices.single { it.type == Invoice.InvoiceType.SALE }.taxAmount)
        assertTrue(reopened.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
