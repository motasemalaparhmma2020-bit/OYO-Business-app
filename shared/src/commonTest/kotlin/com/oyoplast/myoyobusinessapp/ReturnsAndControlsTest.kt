package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class ReturnsAndControlsTest {
    private class Store : BusinessStore {
        var data: String? = null
        var reject = false
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (reject || data != expected) return false
            data = next
            return true
        }
    }

    private fun BusinessRepository.seed() {
        assertTrue(addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    private fun item(q: Double, price: Long, id: String = "p") =
        InvoiceItem(id, "صنف", q, price, (q * price).toLong())

    @Test fun fullMultiItemSaleReturnPreservesHistoryAndOriginalCost() {
        val store = Store()
        val repo = BusinessRepository(store).apply { seed() }
        assertTrue(repo.addProduct(Product("q", "ثاني", "2", 200, 500, 10.0, "عام", "قطعة")))
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 300), item(1.0, 500, "q")), 400, 100, FundsAccount.BANK))
        val sale = repo.invoices.last()
        assertTrue(repo.processPurchase("s", "مورد", listOf(item(2.0, 300)), 0))
        assertTrue(repo.returnInvoice(sale.id))
        val restored = BusinessRepository(store)
        assertEquals(sale, restored.invoices.first())
        assertTrue(restored.isFullyReturned(sale.id))
        assertEquals(Invoice.InvoiceType.SALE_RETURN, restored.invoices.last().type)
        assertEquals(12.0, restored.products.first { it.id == "p" }.stockQuantity)
        assertEquals(1600L, restored.products.first { it.id == "p" }.inventoryValue)
        assertEquals(2000L, restored.products.first { it.id == "q" }.inventoryValue)
        assertEquals(0L, restored.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, restored.contacts.first { it.id == "c" }.balance)
        assertEquals(0L, restored.accountingEngine.calculateNetProfit())
        assertTrue(restored.accountingEngine.financialReport().positionBalanced)
        assertFalse(restored.returnInvoice(sale.id))
    }

    @Test fun purchaseReturnAndUnsafeCostVariance() {
        val repo = BusinessRepository().apply { seed() }
        assertTrue(repo.processPurchase("s", "مورد", listOf(item(5.0, 100)), 0))
        val id = repo.invoices.last().id
        assertTrue(repo.returnInvoice(id))
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(1000L, repo.products.single().inventoryValue)
        assertEquals(0L, repo.contacts.first { it.id == "s" }.balance)
        assertTrue(repo.processPurchase("s", "مورد", listOf(item(5.0, 300)), 0))
        val before = repo.exportBusinessBackup()
        assertFalse(repo.returnInvoice(repo.invoices.last().id))
        assertEquals(before, repo.exportBusinessBackup())
    }

    /** OYO-ALLOC-01 (B5b): a receipt is allocated to the invoice it settled, so the settled part
     *  is refunded out of the drawer and only the unpaid part clears the customer balance. */
    @Test fun settledDebtRefundsTheReceiptAndCreditsTheRest() {
        val repo = BusinessRepository().apply { seed() }
        assertTrue(repo.processSale("c", "عميل", listOf(item(1.0, 300)), 0, 0))
        val id = repo.invoices.last().id
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 100, 0, "")))
        assertTrue(repo.returnInvoice(id))
        val returned = repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(300L, returned.totalAmount)
        assertEquals(100L, returned.paidAmount)
        assertEquals(0L, repo.contacts.first { it.id == "c" }.balance)
        assertEquals(0L, repo.fundsBalance(FundsAccount.CASH))
        assertTrue(repo.processSale(null, null, listOf(item(1.0, 300)), 300, 0))
        val cashSale = repo.invoices.last().id
        // The drawer now holds only this sale's 300; spending it leaves nothing to refund from.
        assertTrue(repo.postCash("a", BusinessRepository.CashKind.EXPENSE, 300, "مصروف"))
        assertEquals(0L, repo.fundsBalance(FundsAccount.CASH))
        assertFalse(repo.returnInvoice(cashSale))
    }

    @Test fun countGainLossAndRejectedWriteReconcile() {
        val store = Store()
        val repo = BusinessRepository(store).apply { seed() }
        assertTrue(repo.adjustStockCount("1", "p", 10.0, 8.0, "عجز"))
        assertEquals(800L, repo.products.single().inventoryValue)
        assertTrue(repo.adjustStockCount("2", "p", 8.0, 9.0, "زيادة"))
        assertEquals(900L, repo.products.single().inventoryValue)
        assertEquals(-100L, repo.accountingEngine.calculateNetProfit())
        val before = repo.exportBusinessBackup()
        assertFalse(repo.adjustStockCount("2", "p", 9.0, 10.0, "تكرار"))
        assertFalse(repo.adjustStockCount("3", "p", 8.0, 10.0, "قديم"))
        store.reject = true
        assertFalse(repo.adjustStockCount("4", "p", 9.0, 10.0, "فشل"))
        assertEquals(before, repo.exportBusinessBackup())
        assertEquals(before, BusinessRepository(store).exportBusinessBackup())
    }

    @Test fun periodLockSurvivesReloadAndRejectsClockRollback() {
        val store = Store()
        var now = 1000L
        val repo = BusinessRepository(store) { now }.apply { seed() }
        assertTrue(repo.processSale(null, null, listOf(item(1.0, 300)), 300, 0))
        val invoice = repo.invoices.last()
        now = 2000
        assertTrue(repo.lockPeriodThrough(1000))
        assertFalse(repo.lockPeriodThrough(999))
        assertFalse(repo.lockPeriodThrough(2000))
        val reopened = BusinessRepository(store) { now }
        assertEquals(1000L, reopened.closedThrough)
        assertFalse(reopened.returnInvoice(invoice.id))
        now = 999
        val before = reopened.exportBusinessBackup()
        assertFalse(reopened.postCash("x", BusinessRepository.CashKind.OTHER_INCOME, 10, "قديم"))
        assertEquals(before, reopened.exportBusinessBackup())
        now = 3000
        assertTrue(reopened.postCash("x", BusinessRepository.CashKind.OTHER_INCOME, 10, "جديد"))
    }

    @Test fun versionOneEmptySnapshotLoadsAndMigratesOnWrite() {
        val store = Store()
        store.data = "14:OYO-BUSINESS-1" + "1:0".repeat(5)
        val repo = BusinessRepository(store)
        assertEquals(-1L, repo.closedThrough)
        assertTrue(repo.products.isEmpty())
        assertTrue(repo.postCash("1", BusinessRepository.CashKind.CAPITAL_DEPOSIT, 100, "opening"))
        assertTrue(store.data!!.startsWith("15:OYO-BUSINESS-20"))
        assertEquals(100L, BusinessRepository(store).cashBalance)
    }
}
