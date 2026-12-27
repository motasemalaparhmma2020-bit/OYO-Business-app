package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

class JournalResetTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    private fun repoWithSale(): BusinessRepository {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(Product("p1", "أرز", "001", 1000, 1500, 10.0, "عام", "كيس")))
        assertTrue(repo.addContact(Contact("c1", "أحمد", "777123456", Contact.ContactType.CUSTOMER, 0L)))
        assertTrue(repo.processSale("c1", "أحمد", listOf(InvoiceItem("p1", "أرز", 2.0, 1500, 3000)), 0, 0))
        return repo
    }

    @Test fun manualJournalPostsBalancedEntry() {
        val repo = repoWithSale()
        assertTrue(repo.postManualEntry(1_700_000_000_000L, "إيداع رأس مال إضافي",
            AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 5000))
        val entry = repo.accountingEngine.getJournalEntries().firstOrNull { it.id.startsWith("JV-") }
        assertNotNull(entry)
        assertEquals("إيداع رأس مال إضافي", entry.description)
        assertEquals(2, entry.lines.size)
        assertEquals(5000L, entry.lines.sumOf { it.debit })
        assertEquals(5000L, entry.lines.sumOf { it.credit })
        val cash = repo.accountingEngine.getAccounts().single { it.id == AccountingEngine.ACC_CASH }
        assertEquals(5000L, cash.balance)
        // Rejects same-account and non-positive amounts.
        assertFalse(repo.postManualEntry(1_700_000_001_000L, "خطأ", AccountingEngine.ACC_CASH, AccountingEngine.ACC_CASH, 100))
        assertFalse(repo.postManualEntry(1_700_000_002_000L, "خطأ", AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 0))
        assertFalse(repo.postManualEntry(1_700_000_003_000L, "  ", AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 100))
    }
}
