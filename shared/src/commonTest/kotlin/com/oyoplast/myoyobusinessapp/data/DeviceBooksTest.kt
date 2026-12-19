package com.oyoplast.myoyobusinessapp.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceBooksTest {
    private class MemoryStore : BusinessStore {
        var value: String? = null
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }
    private val stores = mutableMapOf<String, MemoryStore>()
    private fun open() = DeviceBooks { stores.getOrPut(it) { MemoryStore() } }

    @Test fun reopenAndKeepShopsSeparate() {
        val books = open()
        assertNull(books.last())
        val first = books.addShop("الأول")
        val second = books.addShop("الثاني")
        assertTrue(books.shop(first).compareAndSet(null, "first"))
        books.select(second)
        assertEquals(second, open().last())
        assertNull(open().shop(second).load())
        assertEquals("first", open().shop(first).load())
        books.select("personal")
        assertEquals("personal", open().last())
    }

    @Test fun settingsPersistPerDevice() {
        val books = open()
        assertNull(books.setting("home.services"))
        assertTrue(books.saveSetting("home.services", "pos,reports"))
        assertEquals("pos,reports", open().setting("home.services"))
        assertTrue(open().saveSetting("home.services", "inventory"))
        assertEquals("inventory", open().setting("home.services"))
        assertFails { books.setting("bad=key") }
        assertFails { books.saveSetting("home.services", "line\nbreak") }
    }

    @Test fun rejectDuplicateAndInvalidKeys() {
        val books = open()
        books.addShop("المتجر")
        assertFails { books.addShop(" المتجر ") }
        assertFails { books.addShop("سطر\nجديد") }
        assertFails { books.shop("personal") }
        assertFails { books.shop("shop_1_2") }
        assertEquals(1, books.names().size)
    }
}
