package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-STORE-02 (B14 step 2): sales and vouchers are saved as a small segment on top of the base book. */
class IncrementalStoreTest {
    private class Store : BusinessStore {
        var data: String? = null
        var writes = 0
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            writes++
            return true
        }
    }

    @Test fun saleIsWrittenAsASegmentAndReopensExactly() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        val base = store.data!!
        // Even the first product and contact are appended as records on top of the empty book.
        assertTrue(base.contains("OYO-SEGMENT-1"))

        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 2.0, 300, 600)), 0, 0))
        val afterSale = store.data!!
        assertTrue(afterSale.startsWith(base))
        assertTrue(afterSale.contains("OYO-SEGMENT-1"))
        assertTrue(afterSale.length - base.length < 2000)

        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c", "عميل", 200, 0, "")))
        val reopened = BusinessRepository(store)
        assertEquals(repo.invoices, reopened.invoices)
        assertEquals(repo.vouchers, reopened.vouchers)
        assertEquals(repo.products, reopened.products)
        assertEquals(repo.contacts, reopened.contacts)
        assertEquals(8.0, reopened.products.single().stockQuantity)
        assertEquals(400L, reopened.contacts.single().balance)
        assertEquals(200L, reopened.fundsBalance(BusinessRepository.FundsAccount.CASH))
        assertEquals(repo.snapshotSize(), reopened.snapshotSize())

        // A new product and a new contact are appended as their own records, not a full rewrite.
        val beforeMaster = store.data!!
        val segmentsBefore = beforeMaster.split("OYO-SEGMENT-1").size
        assertTrue(reopened.addProduct(Product("q", "صنف ٢", "2", 50, 90, 5.0, "عام", "قطعة")))
        assertTrue(store.data!!.startsWith(beforeMaster))
        assertEquals(segmentsBefore + 1, store.data!!.split("OYO-SEGMENT-1").size)
        assertTrue(reopened.addContact(Contact("d", "عميل ٢", "777", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(store.data!!.startsWith(beforeMaster))
        val final = BusinessRepository(store)
        assertEquals(2, final.products.size)
        assertEquals(2, final.contacts.size)
        assertEquals("عميل ٢", final.contacts.last().name)
        assertEquals(50L, final.products.last().buyPrice)
    }
}
