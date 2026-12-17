package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.ui.screens.storefrontCartTotal
import com.oyoplast.myoyobusinessapp.ui.screens.storefrontProducts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StorefrontTest {
    private fun product(id: String, published: Boolean, stock: Double, category: String = "بلاستيك",
                        price: Long = 500L) = Product(id, "منتج $id", id, 100L, price, stock,
        category, "قطعة", published = published)

    @Test
    fun storeShowsOnlyPublishedAvailableMatchingProducts() {
        val products = listOf(
            product("1", true, 5.0),
            product("2", false, 5.0),
            product("3", true, 0.0),
            product("4", true, 2.0, "منظفات")
        )
        assertEquals(listOf("1", "4"), storefrontProducts(products, "", "الكل").map { it.id })
        assertEquals(listOf("4"), storefrontProducts(products, "4", "الكل").map { it.id })
        assertEquals(listOf("1"), storefrontProducts(products, "", "بلاستيك").map { it.id })
    }

    @Test
    fun cartUsesRetailPriceAndRejectsOverflow() {
        val products = listOf(product("1", true, 5.0, price = 500L), product("2", true, 2.0, price = 250L))
        assertEquals(1_500L, storefrontCartTotal(products, mapOf("1" to 2, "2" to 2)))
        assertNull(storefrontCartTotal(listOf(product("x", true, 5.0, price = Long.MAX_VALUE)), mapOf("x" to 2)))
        assertEquals(0L, storefrontCartTotal(products, mapOf("missing" to 3)))
    }
}
