package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessSnapshot
import com.oyoplast.myoyobusinessapp.data.BusinessSnapshotCodec
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-STORE-04: a book written by the earlier v21 build (no actor side table) still opens. */
class LegacyLayoutTest {
    @Test fun bookWithoutTheActorSideTableStillOpens() {
        val empty = BusinessSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val current = BusinessSnapshotCodec.encode(empty)
        // The earlier build ended right after the quotes list, so the empty actor list was absent.
        assertTrue(current.endsWith("1:01:0"))
        val legacy = current.removeSuffix("1:01:0") + "1:0"
        assertEquals(BusinessSnapshotCodec.decode(current), BusinessSnapshotCodec.decode(legacy))
    }

    @Test fun aBookWithTheSideTableStillRoundTrips() {
        val store = object : BusinessStore {
            var data: String? = null
            override fun load(): String? = data
            override fun compareAndSet(expected: String?, next: String): Boolean {
                if (data != expected) return false
                data = next
                return true
            }
        }
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        val reopened = BusinessRepository(store)
        assertEquals(repo.products, reopened.products)
        assertEquals(repo.contacts, reopened.contacts)
    }
}
