package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.ContactLedger
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.screens.oyoUrlEncode
import com.oyoplast.myoyobusinessapp.ui.screens.oyoWhatsAppPhone
import kotlin.test.*

class ContactLedgerTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    private fun repoWithCustomer(): BusinessRepository {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(Product("p1", "أرز", "001", 1000, 1500, 10.0, "عام", "كيس")))
        assertTrue(repo.addContact(Contact("c1", "أحمد", "777123456", Contact.ContactType.CUSTOMER, 0L)))
        return repo
    }

    @Test fun statementShowsRunningBalanceMatchingRepository() {
        val repo = repoWithCustomer()
        assertTrue(repo.processSale("c1", "أحمد", listOf(InvoiceItem("p1", "أرز", 2.0, 1500, 3000)), 0, 0))
        assertTrue(repo.processSale("c1", "أحمد", listOf(InvoiceItem("p1", "أرز", 1.0, 1500, 1500)), 1500, 0))
        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c1", "أحمد", 2000, 0L, "دفعة نقدية")))
        val contact = repo.contacts.single { it.id == "c1" }
        assertEquals(1000L, contact.balance)

        val rows = ContactLedger.rows(repo, contact)
        assertEquals(4, rows.size)
        assertEquals(1000L, rows.first().balance)
        assertEquals("سند قبض", rows.first().label)
        assertEquals("v1", rows.first().reference)
        assertEquals(3000L, rows.last().balance)
        assertEquals("فاتورة بيع", rows.last().label)
        assertTrue(rows.zipWithNext().all { (a, b) -> a.timestamp >= b.timestamp })

        val summary = ContactLedger.summary(rows)
        assertEquals(2, summary.invoices)
        assertEquals(1, summary.vouchers)
        assertEquals(4500L, summary.totalCharges)
        assertEquals(3500L, summary.totalSettled)
    }

    @Test fun fullReturnSettlesTheOutstandingDebt() {
        val repo = repoWithCustomer()
        assertTrue(repo.processSale("c1", "أحمد", listOf(InvoiceItem("p1", "أرز", 2.0, 1500, 3000)), 0, 0))
        assertTrue(repo.returnInvoice("INV-1001"))
        val contact = repo.contacts.single { it.id == "c1" }
        assertEquals(0L, contact.balance)
        val rows = ContactLedger.rows(repo, contact)
        assertEquals(2, rows.size)
        assertEquals("مرتجع بيع", rows.first().label)
        assertEquals(3000L, rows.first().settle)
        assertEquals(0L, rows.first().balance)
        assertEquals(2, ContactLedger.summary(rows).invoices)
    }

    @Test fun whatsAppLinkHelpers() {
        assertEquals("967777123456", oyoWhatsAppPhone("777 123 456"))
        assertEquals("967777123456", oyoWhatsAppPhone("+967 777 123 456"))
        assertEquals("", oyoWhatsAppPhone(""))
        assertTrue(oyoUrlEncode("كشف حساب").startsWith("%D9%83%D8%B4%D9%81"))
        assertTrue(oyoUrlEncode("A B").contains("%20"))
    }
}
