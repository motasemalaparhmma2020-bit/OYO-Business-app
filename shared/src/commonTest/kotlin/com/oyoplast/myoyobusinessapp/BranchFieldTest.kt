package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-BRANCH-01 (B12 step 1): every document carries its branch; legacy books open as MAIN. */
class BranchFieldTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    @Test fun newDocumentsCarryTheMainBranchAndSurviveAReload() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))
        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c", "عميل", 100, 0, "")))
        assertEquals("MAIN", repo.invoices.single().branchId)
        assertEquals("MAIN", repo.vouchers.single().branchId)

        val reopened = BusinessRepository(store)
        assertEquals("MAIN", reopened.invoices.single().branchId)
        assertEquals("MAIN", reopened.vouchers.single().branchId)
        assertTrue(store.data!!.startsWith("15:OYO-BUSINESS-20"))
    }
}
