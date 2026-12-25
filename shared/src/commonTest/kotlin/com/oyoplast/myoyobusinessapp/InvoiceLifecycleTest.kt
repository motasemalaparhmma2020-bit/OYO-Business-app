package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.ContactLedger
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.receivableAging
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-LIFECYCLE-01 (B6): a document can be cancelled once, by reversal, and only while untouched. */
class InvoiceLifecycleTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    private fun seed(repo: BusinessRepository) {
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    private fun seeded(): BusinessRepository = BusinessRepository().also(::seed)

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "صنف", quantity, price, (quantity * price).toLong())

    private fun BusinessRepository.account(id: String) =
        accountingEngine.getAccounts().single { it.id == id }.balance

    @Test
    fun cancelCreditSaleReversesEntryStockAndBalance() {
        val repo = seeded()
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 300)), 0, 0))
        val id = repo.invoices.single().id
        assertEquals(600L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(8.0, repo.products.single().stockQuantity)

        assertTrue(repo.cancelInvoice(id, "خطأ في إدخال الصنف"))

        val cancelled = repo.invoices.single()
        assertEquals(Invoice.InvoiceStatus.CANCELLED, cancelled.status)
        assertEquals("خطأ في إدخال الصنف", cancelled.cancelReason)
        assertNotNull(cancelled.cancelledAt)
        assertEquals(600L, cancelled.totalAmount)              // the document keeps its numbers
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(1000L, repo.products.single().inventoryValue)
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(0L, repo.account(AccountingEngine.ACC_CUSTOMERS))
        assertEquals(0L, repo.accountingEngine.calculateNetProfit())
        val reversal = repo.accountingEngine.getJournalEntries().single { it.id == "JE-CANCEL-" + id }
        assertEquals(600L, reversal.lines.single { it.accountId == AccountingEngine.ACC_SALES }.debit)
        assertEquals(600L, reversal.lines.single { it.accountId == AccountingEngine.ACC_CUSTOMERS }.credit)
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
        assertFalse(repo.cancelInvoice(id, "مرة ثانية"))
        assertFalse(repo.returnInvoice(id))
    }

    @Test
    fun cancelCashSaleReturnsMoneyToTheDrawer() {
        val repo = seeded()
        assertTrue(repo.processSale(null, null, listOf(item(1.0, 300)), 300, 0))
        val id = repo.invoices.single().id
        assertEquals(300L, repo.fundsBalance(FundsAccount.CASH))

        assertTrue(repo.cancelInvoice(id, "العميل عدل عن الشراء"))

        assertEquals(0L, repo.fundsBalance(FundsAccount.CASH))
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(1000L, repo.products.single().inventoryValue)
        assertEquals(0L, repo.accountingEngine.calculateNetProfit())
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun cancelIsRefusedOnceTheInvoiceIsSettledOrReturned() {
        val repo = seeded()
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 300)), 0, 0))
        val id = repo.invoices.single().id
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 200, 0, "")))
        assertFalse(repo.cancelInvoice(id, "محاولة بعد السداد"))
        assertEquals(Invoice.InvoiceStatus.COMPLETED, repo.invoices.single().status)
        assertEquals(400L, repo.contacts.single { it.id == "c" }.balance)

        val other = seeded()
        assertTrue(other.processSale("c", "عميل", listOf(item(2.0, 300)), 0, 0))
        val second = other.invoices.single().id
        assertTrue(other.returnInvoicePart("1", second, mapOf("p" to 1.0)))
        assertFalse(other.cancelInvoice(second, "محاولة بعد المرتجع"))
        assertEquals(Invoice.InvoiceStatus.COMPLETED, other.invoices.first { it.id == second }.status)
    }

    @Test
    fun cancelPurchaseRestoresSupplierBalanceAndStock() {
        val repo = seeded()
        assertTrue(repo.processPurchase("s", "مورد", listOf(item(2.0, 100)), 0))
        val id = repo.invoices.single().id
        assertEquals(200L, repo.contacts.single { it.id == "s" }.balance)
        assertEquals(12.0, repo.products.single().stockQuantity)

        assertTrue(repo.cancelInvoice(id, "وصل خطأ من المورد"))

        assertEquals(0L, repo.contacts.single { it.id == "s" }.balance)
        assertEquals(0L, repo.account(AccountingEngine.ACC_SUPPLIERS))
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(1000L, repo.products.single().inventoryValue)
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun cancelledDocumentLeavesAgeingAndStatement() {
        val repo = seeded()
        assertTrue(repo.processSale("c", "عميل", listOf(item(1.0, 300)), 0, 0))
        val id = repo.invoices.single().id
        val asOf = repo.invoices.single().timestamp + 1
        assertEquals(1, receivableAging(repo.invoices, repo.vouchers, asOf).size)

        assertTrue(repo.cancelInvoice(id, "إلغاء"))

        assertTrue(receivableAging(repo.invoices, repo.vouchers, asOf).isEmpty())
        assertEquals(0, ContactLedger.rows(repo, repo.contacts.single { it.id == "c" }).size)
    }

    @Test
    fun cancellationSurvivesReloadWithItsReason() {
        val store = Store()
        val repo = BusinessRepository(store).also(::seed)
        assertTrue(repo.processSale("c", "عميل", listOf(item(1.0, 300)), 0, 0))
        val id = repo.invoices.single().id
        assertTrue(repo.cancelInvoice(id, "فاتورة مكررة"))

        val reopened = BusinessRepository(store)
        val cancelled = reopened.invoices.single()
        assertEquals(Invoice.InvoiceStatus.CANCELLED, cancelled.status)
        assertEquals("فاتورة مكررة", cancelled.cancelReason)
        assertEquals(0L, reopened.contacts.single { it.id == "c" }.balance)
        assertEquals(10.0, reopened.products.single().stockQuantity)
        assertTrue(reopened.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
