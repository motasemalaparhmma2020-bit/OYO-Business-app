package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class BusinessStorageTest {
    private class MemoryStore : BusinessStore {
        var value: String? = null
        var reject = false
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (reject || value != expected) return false
            value = next
            return true
        }
    }

    private fun setup(store: MemoryStore): BusinessRepository {
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف: \n تجريبي", "123", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        return repo
    }

    @Test fun reloadRestoresBusinessAndLedger() {
        val store = MemoryStore()
        val repo = setup(store)
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "صنف", 10.0, 200, 2000)), 0))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 2.0, 300, 600)), 0, 0))
        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c", "عميل", 200, 0, "استلام: \n نقد")))
        val reopened = BusinessRepository(store)
        assertEquals(repo.products.toList(), reopened.products.toList())
        assertEquals(repo.contacts.toList(), reopened.contacts.toList())
        assertEquals(repo.invoices.toList(), reopened.invoices.toList())
        assertEquals(repo.vouchers.toList(), reopened.vouchers.toList())
        assertEquals(repo.exportBusinessBackup(), reopened.exportBusinessBackup())
        assertEquals(repo.accountingEngine.getAccounts(), reopened.accountingEngine.getAccounts())
        assertEquals(repo.accountingEngine.getJournalEntries(), reopened.accountingEngine.getJournalEntries())
        assertFalse(reopened.addVoucher(repo.vouchers.single()))
    }

    @Test fun failedCommitDoesNotPublishPartialState() {
        val store = MemoryStore()
        val repo = setup(store)
        val old = store.value
        val before = repo.products.toList()
        val ledger = repo.accountingEngine.getJournalEntries()
        val beforeSnapshot = repo.exportBusinessBackup()
        store.reject = true
        assertFalse(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))
        assertEquals(old, store.value)
        assertEquals(beforeSnapshot, repo.exportBusinessBackup())
        assertEquals(before, repo.products.toList())
        assertEquals(ledger, repo.accountingEngine.getJournalEntries())
        assertTrue(repo.invoices.isEmpty())
        assertEquals(0L, repo.contacts.first { it.id == "c" }.balance)
    }

    @Test fun staleRepositoryCannotOverwriteNewState() {
        val store = MemoryStore()
        val first = setup(store)
        val second = BusinessRepository(store)
        assertTrue(first.addContact(Contact("c2", "عميل 2", "", Contact.ContactType.CUSTOMER, 0)))
        assertFalse(second.addContact(Contact("c3", "عميل 3", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(BusinessRepository(store).contacts.any { it.id == "c2" })
        assertFalse(BusinessRepository(store).contacts.any { it.id == "c3" })
    }

    @Test fun corruptDataIsNotSilentlyReset() {
        val store = MemoryStore().apply { value = "invalid snapshot" }
        assertFails { BusinessRepository(store) }
        assertEquals("invalid snapshot", store.value)
    }
    @Test fun metadataEditSurvivesReloadWithoutChangingLedger() {
        val store = MemoryStore()
        val repo = setup(store)
        val journal = repo.accountingEngine.getJournalEntries()
        val original = repo.products.single()
        assertTrue(repo.editProduct("p", "صنف معدل", "999", 450, "تغليف"))
        val reopened = BusinessRepository(store)
        val updated = reopened.products.single()
        assertEquals("صنف معدل", updated.name)
        assertEquals("999", updated.barcode)
        assertEquals(450L, updated.sellPrice)
        assertEquals(original.inventoryValue, updated.inventoryValue)
        assertEquals(original.stockQuantity, updated.stockQuantity)
        assertEquals(journal, reopened.accountingEngine.getJournalEntries())
        store.reject = true
        assertFalse(reopened.editProduct("p", "رفض", "777", 500, "عام"))
        assertEquals(updated, reopened.products.single())
    }
    @Test fun backupRoundTripAndNoOverwrite() {
        val source = setup(MemoryStore())
        assertTrue(source.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 2.0, 300, 600)), 0, 0))
        val payload = source.exportBusinessBackup()
        val destination = MemoryStore()
        val restored = BusinessRepository(destination)
        assertTrue(restored.restoreBusinessBackupIntoEmpty(payload))
        assertEquals(source.products.toList(), restored.products.toList())
        assertEquals(source.contacts.toList(), restored.contacts.toList())
        assertEquals(source.invoices.toList(), restored.invoices.toList())
        assertEquals(source.accountingEngine.getJournalEntries(), restored.accountingEngine.getJournalEntries())
        assertEquals(payload, BusinessRepository(destination).exportBusinessBackup())
        assertFalse(restored.restoreBusinessBackupIntoEmpty(payload))
        assertEquals(payload, destination.value)
    }

    @Test fun restoreRejectsInvalidDataAndFailedOrStaleStorage() {
        val payload = setup(MemoryStore()).exportBusinessBackup()
        val store = MemoryStore()
        val empty = BusinessRepository(store)
        assertFalse(empty.restoreBusinessBackupIntoEmpty("invalid"))
        assertNull(store.value)
        store.reject = true
        assertFalse(empty.restoreBusinessBackupIntoEmpty(payload))
        assertTrue(empty.products.isEmpty())
        store.reject = false
        val other = BusinessRepository(store)
        assertTrue(other.addContact(Contact("other", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertFalse(empty.restoreBusinessBackupIntoEmpty(payload))
        assertEquals("other", BusinessRepository(store).contacts.single().id)
    }
}
