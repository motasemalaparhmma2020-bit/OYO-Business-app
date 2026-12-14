package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.financialReport
import kotlin.test.*

class WarehouseTest {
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
    private fun BusinessRepository.seed() {
        assertTrue(addProduct(Product("p", "صنف", "", 100, 200, 10.0, "عام", "قطعة")))
        assertTrue(addWarehouse("A", "فرعي أول"))
        assertTrue(addWarehouse("B", "فرعي ثان"))
    }

    @Test fun transfersPreserveConsolidatedStockCostAndLedgerAfterReload() {
        val store = Store()
        val repo = BusinessRepository(store).apply { seed() }
        val journal = repo.accountingEngine.getJournalEntries()
        assertTrue(repo.transferStock("1", "p", "MAIN", "A", 6.0, "نقل"))
        assertTrue(repo.transferStock("2", "p", "A", "B", 2.0, "نقل"))
        val reopened = BusinessRepository(store)
        assertEquals(4.0, reopened.warehouseQuantity("p", "MAIN"))
        assertEquals(4.0, reopened.warehouseQuantity("p", "A"))
        assertEquals(2.0, reopened.warehouseQuantity("p", "B"))
        assertEquals(10.0, reopened.products.single().stockQuantity)
        assertEquals(1000L, reopened.products.single().inventoryValue)
        assertEquals(journal, reopened.accountingEngine.getJournalEntries())
        assertTrue(reopened.accountingEngine.financialReport().positionBalanced)
        assertEquals(2, reopened.stockTransfers.size)
    }

    @Test fun saleCannotConsumeStockAllocatedToOtherLocations() {
        val repo = BusinessRepository().apply { seed() }
        assertTrue(repo.transferStock("1", "p", "MAIN", "A", 8.0, "نقل"))
        val before = repo.exportBusinessBackup()
        assertFalse(repo.processSale(null, null, listOf(InvoiceItem("p", "صنف", 3.0, 200, 600)), 600, 0))
        assertEquals(before, repo.exportBusinessBackup())
        assertTrue(repo.processSale(null, null, listOf(InvoiceItem("p", "صنف", 2.0, 200, 400)), 400, 0))
        assertEquals(0.0, repo.warehouseQuantity("p", "MAIN"))
        assertEquals(8.0, repo.warehouseQuantity("p", "A"))
        assertTrue(repo.returnInvoice(repo.invoices.last().id))
        assertEquals(2.0, repo.warehouseQuantity("p", "MAIN"))
    }

    @Test fun countAdjustsMainOnlyAndCannotRemoveSecondaryStock() {
        val repo = BusinessRepository().apply { seed() }
        assertTrue(repo.transferStock("1", "p", "MAIN", "A", 8.0, "نقل"))
        assertFalse(repo.adjustStockCount("1", "p", 10.0, 0.0, "قديم"))
        assertTrue(repo.adjustStockCount("1", "p", 2.0, 0.0, "عجز"))
        assertEquals(8.0, repo.products.single().stockQuantity)
        assertEquals(800L, repo.products.single().inventoryValue)
        assertEquals(8.0, repo.warehouseQuantity("p", "A"))
        assertTrue(repo.adjustStockCount("2", "p", 0.0, 1.0, "زيادة"))
        assertEquals(900L, repo.products.single().inventoryValue)
        assertEquals(1.0, repo.warehouseQuantity("p", "MAIN"))
    }

    @Test fun rejectsDuplicateInsufficientStaleAndFailedTransfers() {
        val store = Store()
        val repo = BusinessRepository(store).apply { seed() }
        val stale = BusinessRepository(store)
        assertTrue(repo.transferStock("1", "p", "MAIN", "A", 8.0, "نقل"))
        val before = repo.exportBusinessBackup()
        assertFalse(repo.transferStock("1", "p", "MAIN", "B", 1.0, "تكرار"))
        assertFalse(repo.transferStock("2", "p", "MAIN", "B", 3.0, "رصيد"))
        assertFalse(repo.transferStock("2", "p", "A", "A", 1.0, "نفس المخزن"))
        assertFalse(stale.transferStock("3", "p", "MAIN", "B", 8.0, "قديم"))
        store.reject = true
        assertFalse(repo.transferStock("4", "p", "A", "B", 1.0, "فشل"))
        assertEquals(before, repo.exportBusinessBackup())
        assertEquals(before, BusinessRepository(store).exportBusinessBackup())
    }

    @Test fun transfersRespectPersistentPostingLockAndV2Migration() {
        val store = Store()
        store.value = "14:OYO-BUSINESS-2" + "1:0".repeat(5) + "2:-1"
        var now = 1000L
        val repo = BusinessRepository(store) { now }.apply { seed() }
        assertTrue(repo.transferStock("1", "p", "MAIN", "A", 1.0, "نقل"))
        now = 2000L
        assertTrue(repo.lockPeriodThrough(1000L))
        val reopened = BusinessRepository(store) { now }
        now = 1000L
        assertFalse(reopened.transferStock("2", "p", "MAIN", "A", 1.0, "مقفل"))
        now = 3000L
        assertTrue(reopened.transferStock("2", "p", "MAIN", "A", 1.0, "جديد"))
        assertEquals(2.0, reopened.warehouseQuantity("p", "A"))
    }
}
