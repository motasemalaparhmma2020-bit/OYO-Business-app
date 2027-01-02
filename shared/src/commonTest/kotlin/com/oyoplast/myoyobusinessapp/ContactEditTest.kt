package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.Contact
import kotlin.test.*

/** OYO-CRM-01 (B6): editing a party keeps the ledger untouched. */
class ContactEditTest {
    private class MemoryStore : BusinessStore {
        var value: String? = null
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    @Test fun renameAndRephoneKeepsBalanceAndSurvivesReload() {
        val store = MemoryStore()
        val repo = BusinessRepository(store)
        assertTrue(repo.addContact(Contact("c", "أحمد", "777111222", Contact.ContactType.CUSTOMER, 500)))
        assertTrue(repo.updateContact("c", "  أحمد علي  ", "733999888"))
        val edited = repo.contacts.single()
        assertEquals("أحمد علي", edited.name)
        assertEquals("733999888", edited.phone)
        assertEquals(500L, edited.balance)
        val reopened = BusinessRepository(store)
        assertEquals("أحمد علي", reopened.contacts.single().name)
        assertEquals("733999888", reopened.contacts.single().phone)
        assertEquals(500L, reopened.accountingEngine.getAccounts().first { it.id == "103" }.balance)
    }

    @Test fun updateContactRejectsBadInputAndDuplicatePhone() {
        val repo = BusinessRepository()
        assertTrue(repo.addContact(Contact("c", "أحمد", "777111222", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("d", "سالم", "777333444", Contact.ContactType.SUPPLIER, 0)))
        assertFalse(repo.updateContact("missing", "اسم", ""))
        assertFalse(repo.updateContact("c", "   ", ""))
        assertFalse(repo.updateContact("c", "أحمد", "777333444"))
        assertTrue(repo.updateContact("c", "أحمد", ""))
        assertEquals("", repo.contacts.single { it.id == "c" }.phone)
        assertEquals("أحمد", repo.contacts.single { it.id == "c" }.name)
    }
}
