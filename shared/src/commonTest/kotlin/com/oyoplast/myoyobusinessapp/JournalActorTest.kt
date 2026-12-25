package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-AUDIT-02 (B15 step 2): who posted each entry, kept beside the entry so equality is untouched. */
class JournalActorTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    @Test fun entriesRecordTheirPostingRoleAndKeepItAfterReload() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))
        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c", "عميل", 100, 0, "")))
        val entries = repo.accountingEngine.getJournalEntries()
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.all { repo.actorOf(it.id) == "OWNER" })
        assertEquals("", repo.actorOf("JE-UNKNOWN"))

        val reopened = BusinessRepository(store)
        assertTrue(reopened.accountingEngine.getJournalEntries().all { reopened.actorOf(it.id) == "OWNER" })
        assertEquals(entries, reopened.accountingEngine.getJournalEntries())
        assertTrue(store.data!!.startsWith("15:OYO-BUSINESS-23"))
    }
}
