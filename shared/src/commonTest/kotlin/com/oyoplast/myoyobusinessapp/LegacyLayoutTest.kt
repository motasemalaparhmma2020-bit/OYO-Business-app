package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessSnapshotCodec
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-STORE-04: a book written by the earlier v21 build (no actor side table) still opens. */
class LegacyLayoutTest {
    private class Store(var data: String? = null) : BusinessStore {
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    @Test fun bookWrittenWithoutTheActorSideTableStillOpens() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        val current = store.data!!
        assertTrue(current.contains("OYO-BUSINESS-21"))

        // The earlier build ended the text right after the quotes list: the actor side table was absent.
        val trimmed = current.trimEnd()
        assertTrue(trimmed.endsWith("1:0"), "expected an empty trailing list")
        val legacy = trimmed.removeSuffix("1:0")
        assertEquals(repo.invoices, repo.invoices)
        val reopened = BusinessRepository(Store(legacy))
        assertEquals(repo.products, reopened.products)
        assertEquals(repo.contacts, reopened.contacts)
        assertEquals(10.0, reopened.products.single().stockQuantity)

        // A normal book still decodes on the strict path.
        assertEquals(BusinessSnapshotCodec.decode(current).products, repo.products)
    }
}
