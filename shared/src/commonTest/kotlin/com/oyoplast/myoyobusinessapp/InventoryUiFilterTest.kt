package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.ui.screens.inventoryRows
import kotlin.test.Test
import kotlin.test.assertEquals

class InventoryUiFilterTest {
    @Test
    fun inventoryFiltersCombineNameBarcodeCategoryAndStockState() {
        val products = listOf(
            Product("1", "ماء", "A001", 100L, 500L, 9.0, "بقالة", "حبة", minimumStock = 2.0),
            Product("2", "زيت", "A002", 100L, 500L, 2.0, "بقالة", "حبة", minimumStock = 2.0),
            Product("3", "صابون", "B001", 100L, 500L, 0.0, "منظفات", "حبة", minimumStock = 2.0)
        )
        assertEquals(listOf("1", "2"), inventoryRows(products, " a00 ", "بقالة", 1).map { it.id })
        assertEquals(listOf("2"), inventoryRows(products, "زيت", "all", 3).map { it.id })
        assertEquals(listOf("3"), inventoryRows(products, "B001", "all", 2).map { it.id })
        assertEquals(emptyList(), inventoryRows(products, "", "منظفات", 3))
    }
}
