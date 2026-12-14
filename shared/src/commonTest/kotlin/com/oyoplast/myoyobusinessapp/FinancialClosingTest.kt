package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class FinancialClosingTest {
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

    @Test fun profitClosesIntoRetainedEarningsAndPreservesPhysicalBalances() {
        val store = Store()
        var now = 1000L
        val repo = BusinessRepository(store) { now }
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 10000, "capital"))
        assertTrue(repo.addProduct(Product("p", "product", "", 200, 300, 10.0, "general", "piece")))
        assertTrue(repo.processSale(null, null, listOf(InvoiceItem("p", "product", 4.0, 300, 1200)), 1200, 0))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 100, "expense"))
        val before = repo.accountingEngine.financialReport()
        val products = repo.products.toList()
        val invoices = repo.invoices.toList()
        assertEquals(300L, before.netProfit)
        now = 2000L
        assertTrue(repo.closeFinancialPeriod(now))
        val reopened = BusinessRepository(store) { now }
        val after = reopened.accountingEngine.financialReport()
        assertEquals(0L, after.netProfit)
        assertEquals(0L, after.revenue)
        assertEquals(0L, after.costOfSales)
        assertEquals(0L, after.operatingExpenses)
        assertEquals(300L, after.retainedEarnings)
        assertEquals(before.assets, after.assets)
        assertEquals(before.liabilities, after.liabilities)
        assertEquals(before.equityIncludingProfit, after.equityIncludingProfit)
        assertEquals(products, reopened.products.toList())
        assertEquals(invoices, reopened.invoices.toList())
        assertEquals(2000L, reopened.closedThrough)
        assertTrue(after.trialBalanced && after.positionBalanced)
        assertTrue(reopened.auditBusiness().isEmpty())
        assertEquals(300L, reopened.accountingEngine.periodIncome(0, 2000).netProfit)
        assertEquals(300L, reopened.accountingEngine.reportAt(1000).netProfit)
        assertFalse(reopened.postCash("3", CashKind.OTHER_INCOME, 100, "locked"))
        assertFalse(reopened.returnInvoice(invoices.single().id))
        assertFalse(reopened.closeFinancialPeriod(2000))
    }

    @Test fun lossClosesAsNegativeEquityAndNextPeriodIsIndependent() {
        var now = 1000L
        val repo = BusinessRepository(nowMillis = { now })
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "capital"))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 300, "expense"))
        now = 2000
        assertTrue(repo.closeFinancialPeriod(now))
        assertEquals(-300L, repo.accountingEngine.financialReport().retainedEarnings)
        assertEquals(0L, repo.accountingEngine.calculateNetProfit())
        now = 3000
        assertTrue(repo.postCash("3", CashKind.OTHER_INCOME, 500, "income"))
        assertEquals(500L, repo.accountingEngine.periodIncome(2001, 3000).netProfit)
        assertEquals(500L, repo.accountingEngine.calculateNetProfit())
        now = 4000
        assertTrue(repo.closeFinancialPeriod(now))
        val report = repo.accountingEngine.financialReport()
        assertEquals(200L, report.retainedEarnings)
        assertEquals(0L, report.netProfit)
        assertTrue(report.positionBalanced)
        assertEquals(-300L, repo.accountingEngine.reportAt(2000).retainedEarnings)
        assertEquals(200L, repo.accountingEngine.periodIncome(0, 4000).netProfit)
    }

    @Test fun refusesFutureBackdatedEmptyAndFailedClose() {
        val store = Store()
        var now = 1000L
        val repo = BusinessRepository(store) { now }
        assertFalse(repo.closeFinancialPeriod(now))
        assertTrue(repo.postCash("1", CashKind.OTHER_INCOME, 500, "income"))
        val prior = repo.exportBusinessBackup()
        assertFalse(repo.closeFinancialPeriod(999))
        assertFalse(repo.closeFinancialPeriod(1001))
        store.reject = true
        assertFalse(repo.closeFinancialPeriod(now))
        assertEquals(prior, repo.exportBusinessBackup())
        assertEquals(500L, repo.accountingEngine.calculateNetProfit())
        assertEquals(-1L, repo.closedThrough)
        assertEquals(prior, BusinessRepository(store).exportBusinessBackup())
    }

    @Test fun zeroProfitClosesOffsettingNominalAccounts() {
        val repo = BusinessRepository(nowMillis = { 1000L })
        assertTrue(repo.postCash("1", CashKind.OTHER_INCOME, 100, "income"))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 100, "expense"))
        assertTrue(repo.closeFinancialPeriod(1000))
        val report = repo.accountingEngine.financialReport()
        assertEquals(0L, report.revenue)
        assertEquals(0L, report.operatingExpenses)
        assertEquals(0L, report.retainedEarnings)
        assertEquals(1, repo.accountingEngine.getJournalEntries().count { it.id.startsWith("CLOSE-") })
        assertTrue(report.positionBalanced)
    }

    @Test fun auditReconcilesVouchersReturnsAndWarehouseTransfers() {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "product", "", 100, 200, 10.0, "general", "piece")))
        assertTrue(repo.addWarehouse("A", "warehouse"))
        assertTrue(repo.transferStock("1", "p", "MAIN", "A", 2.0, "transfer"))
        assertTrue(repo.addContact(Contact("c", "customer", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.processSale("c", "customer", listOf(InvoiceItem("p", "product", 2.0, 200, 400)), 0, 0))
        assertTrue(repo.returnInvoicePart("1", repo.invoices.single().id, mapOf("p" to 1.0)))
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "customer", 100, 0, "receipt")))
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
