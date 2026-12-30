package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.parseExpiryDate
import com.oyoplast.myoyobusinessapp.model.OpeningStock
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.basePriceFromPack
import kotlin.test.*

/** OYO-ITEM-01: opening stock units, independent sub-unit price and unit lock. */
class InventoryItemTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    private fun cartonProduct() = Product(
        id = "p1", name = "ماء", barcode = "6280000000017", buyPrice = 0L, sellPrice = 1000L,
        stockQuantity = 0.0, category = "مشروبات", unit = "حبة", unitsPerCarton = 24, cartonUnit = "كرتون"
    )

    @Test fun openingTenCartonsIs240BaseUnits() {
        val store = Store()
        val repo = BusinessRepository(store)
        val expiry = parseExpiryDate("2027-06-30")
        assertTrue(repo.addProduct(cartonProduct(), OpeningStock(
            quantity = 10.0, unitIsSub = true, unitCost = 500_000L, date = 1_800_000_000_000L, expiryDate = expiry)))
        val p = repo.products.single()
        assertEquals(240.0, p.stockQuantity)
        assertEquals(5_000_000L, p.inventoryValue) // 10 × 5000 YER
        assertEquals(20_833L, p.buyPrice)          // rounded per base unit
        assertEquals(expiry, p.expiryDate)
        assertEquals(240.0, BusinessRepository(store).products.single().stockQuantity)
    }

    @Test fun openingGoesToTheChosenWarehouse() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addWarehouse("W2", "فرع صنعاء"))
        assertTrue(repo.addProduct(cartonProduct(), OpeningStock(quantity = 10.0, unitIsSub = true, unitCost = 500_000L, warehouseId = "W2")))
        assertEquals(240.0, repo.warehouseQuantity("p1", "W2"))
        assertEquals(0.0, repo.warehouseQuantity("p1", "MAIN"))
        assertEquals(240.0, repo.products.single().stockQuantity)
    }

    @Test fun cartonPriceDoesNotNeedToDivideByThePack() {
        // 5000 YER per carton of 24 → 208.33 YER per piece, accepted by rounding.
        val perBase = basePriceFromPack(500_000L, 24)
        assertEquals(20_833L, perBase)
        assertEquals(0L, basePriceFromPack(0L, 24))
        assertNull(basePriceFromPack(1_000L, 0))
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(cartonProduct().copy(wholesalePrice = perBase!!, semiWholesalePrice = 25_000L, sellPrice = 30_000L)))
        assertEquals(20_833L, repo.products.single().wholesalePrice)
    }

    @Test fun unitsAreFrozenOnceStockExists() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(cartonProduct(), OpeningStock(quantity = 10.0, unitIsSub = true, unitCost = 500_000L)))
        val p = repo.products.single()
        assertFalse(repo.editProduct(p.copy(unitsPerCarton = 12)))
        assertTrue(repo.editProduct(p.copy(name = "ماء معبأ", expiryDate = null)))
        val edited = repo.products.single()
        assertEquals("ماء معبأ", edited.name)
        assertEquals(240.0, edited.stockQuantity)
        assertEquals(5_000_000L, edited.inventoryValue)
        assertEquals(24, edited.unitsPerCarton)
    }

    @Test fun duplicateBarcodeIsRejected() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(cartonProduct()))
        assertFalse(repo.addProduct(cartonProduct().copy(id = "p2", name = "صنف آخر")))
        assertTrue(repo.addProduct(cartonProduct().copy(id = "p3", name = "بلا باركود", barcode = "")))
    }

    @Test fun zeroQuantityOpeningNeedsNoCost() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(cartonProduct(), OpeningStock(quantity = 0.0, unitCost = 0L)))
        assertEquals(0.0, repo.products.single().stockQuantity)
        assertEquals(0L, repo.products.single().inventoryValue)
    }
}
