package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-BRANCH-01 (B12 step 2): branches are registered and every document names its own. */
class BranchTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    private fun seeded(store: BusinessStore = Store()): BusinessRepository = BusinessRepository(store).apply {
        assertTrue(addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
    }

    private fun item() = InvoiceItem("p", "صنف", 1.0, 300, 300)

    @Test fun branchIsRegisteredOnceAndDocumentsCarryIt() {
        val repo = seeded()
        assertEquals(listOf("MAIN"), repo.branches.map { it.id })
        assertTrue(repo.addBranch("فرع عدن"))
        assertEquals(listOf("MAIN", "B1"), repo.branches.map { it.id })
        assertFalse(repo.addBranch("فرع عدن"))
        assertFalse(repo.addBranch("   "))

        assertTrue(repo.processSale("c", "عميل", listOf(item()), 0, 0, branchId = "B1"))
        assertEquals("B1", repo.invoices.last { it.type == Invoice.InvoiceType.SALE }.branchId)
        assertFalse(repo.processSale("c", "عميل", listOf(item()), 0, 0, branchId = "B9"))

        val sale = repo.invoices.last { it.type == Invoice.InvoiceType.SALE }.id
        assertTrue(repo.returnInvoicePart("1", sale, mapOf("p" to 1.0)))
        assertEquals("B1", repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }.branchId)

        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c", "عميل", 100, 0, "", "B1")))
        assertEquals("B1", repo.vouchers.single().branchId)
        assertFalse(repo.addVoucher(Voucher("v2", Voucher.VoucherType.RECEIPT, "c", "عميل", 100, 0, "", "B7")))
    }

    @Test fun branchesSurviveAReload() {
        val store = Store()
        val repo = seeded(store)
        assertTrue(repo.addBranch("فرع تعز"))
        val reopened = BusinessRepository(store)
        assertEquals(listOf("MAIN", "B1"), reopened.branches.map { it.id })
        assertEquals("فرع تعز", reopened.branches.single { it.id == "B1" }.name)
        assertTrue(reopened.processSale("c", "عميل", listOf(item()), 300, 0, branchId = "B1"))
    }
}
