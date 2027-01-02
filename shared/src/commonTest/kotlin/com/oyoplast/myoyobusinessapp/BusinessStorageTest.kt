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
        assertTrue(repo.addProduct(Product("p", "صنف: \n تجريبي", "123", 100, 300, 10.0, "عام", "قطعة")), "setup: addProduct rejected")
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
    @Test fun completeProductCardSurvivesReloadAndKeepsLedgerStable() {
        val store = MemoryStore()
        // OYO-ITEM-01: units are frozen once stock exists, so the full card is edited on a zero-stock item.
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p", "صنف", "123", 100, 300, 0.0, "عام", "قطعة")), "setup: addProduct rejected")
        val journal = repo.accountingEngine.getJournalEntries()
        val original = repo.products.single()
        val card = original.copy(
            name = "أكياس تغليف",
            description = "مقاس كبير مناسب للمحلات",
            imageUrls = listOf("https://cdn.example/main.jpg", "https://cdn.example/side.jpg"),
            packageUnit = "ربطة",
            unitsPerPackage = 25,
            cartonUnit = "كرتون",
            unitsPerCarton = 200,
            wholesalePrice = 250,
            semiWholesalePrice = 275,
            sellPrice = 300,
            minimumStock = 12.5,
            published = true
        )
        assertTrue(repo.editProduct(card))
        val reopened = BusinessRepository(store)
        val saved = reopened.products.single()
        assertEquals(card.description, saved.description)
        assertEquals(card.imageUrls, saved.imageUrls)
        assertEquals(25, saved.unitsPerPackage)
        assertEquals(200, saved.unitsPerCarton)
        assertEquals(250L, saved.wholesalePrice)
        assertEquals(275L, saved.semiWholesalePrice)
        assertEquals(12.5, saved.minimumStock)
        assertTrue(saved.published)
        assertEquals(original.buyPrice, saved.buyPrice)
        assertEquals(original.stockQuantity, saved.stockQuantity)
        assertEquals(original.inventoryValue, saved.inventoryValue)
        assertEquals(journal, reopened.accountingEngine.getJournalEntries())
    }

    @Test fun invalidProductCardIsRejectedWithoutPartialSave() {
        val store = MemoryStore()
        val repo = setup(store)
        val before = repo.products.single()
        assertFalse(repo.editProduct(before.copy(wholesalePrice = 500, semiWholesalePrice = 400, sellPrice = 300)), "case1 price order accepted")
        assertFalse(repo.editProduct(before.copy(unitsPerPackage = 20, unitsPerCarton = 10)), "case2 units accepted")
        assertFalse(repo.editProduct(before.copy(minimumStock = Double.NaN)), "case3 NaN accepted")
        assertFalse(repo.editProduct(before.copy(imageUrls = List(7) { "https://example.com/$it" })), "case4 images accepted")
        assertEquals(before, repo.products.single())
        assertEquals(before, BusinessRepository(store).products.single())
    }

    @Test fun unitChangeIsRejectedOnceStockExists() {
        val store = MemoryStore()
        val repo = setup(store)
        val before = repo.products.single()
        assertFalse(repo.editProduct(before.copy(unitsPerPackage = 25, unitsPerCarton = 200, packageUnit = "ربطة")), "case5 unit freeze")
        assertEquals(before, repo.products.single())
    }

    @Test fun oldSnapshotReceivesSafeProductCardDefaults() {
        fun token(value: Any): String {
            val text = value.toString()
            return "${text.length}:$text"
        }
        val old = buildString {
            append(token("OYO-BUSINESS-3"))
            append(token(1))
            listOf("old", "منتج قديم", "", 0, 300, 0.0, "عام", "قطعة", 0).forEach { append(token(it)) }
            repeat(4) { append(token(0)) }
            append(token(-1))
            append(token(0))
            append(token(0))
        }
        val repo = BusinessRepository(MemoryStore().apply { value = old })
        val product = repo.products.single()
        assertEquals(300L, product.wholesalePrice)
        assertEquals(300L, product.semiWholesalePrice)
        assertEquals(0.0, product.minimumStock)
        assertFalse(product.published)
        assertTrue(product.imageUrls.isEmpty())
    }

    @Test fun versionTwelveBackupStillOpens() {
        val current = setup(MemoryStore()).exportBusinessBackup()
        assertTrue(current.startsWith("15:OYO-BUSINESS-25"))
        val reopened = BusinessRepository(MemoryStore().apply { value = current })
        assertEquals(1, reopened.products.size)
        assertTrue(reopened.customAccounts.isEmpty())
    }

    @Test fun version25BranchMetadataAndIncrementalUpdatesSurviveAReload() {
        val branch = Branch("B2", "فرع مثبت", "business", true)
        val state = BusinessSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            branches = listOf(branch))
        val base = BusinessSnapshotCodec.encode(state)
        assertTrue(base.startsWith("15:OYO-BUSINESS-25"))
        assertEquals(listOf(branch), BusinessSnapshotCodec.decode(base).branches)

        val next = state.copy(contacts = listOf(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        val appended = assertNotNull(BusinessSnapshotCodec.appendSegment(base, state, next))
        assertTrue(appended.startsWith(base))
        assertTrue(appended.length > base.length)
        assertEquals(next, BusinessSnapshotCodec.decode(appended))
        assertFailsWith<IllegalArgumentException> {
            BusinessSnapshotCodec.decode(base.replaceFirst("OYO-BUSINESS-25", "OYO-BUSINESS-26"))
        }
    }

    @Test fun version24LegacyBranchOpensWithDefaultsAndMigratesOnWrite() {
        // v24 branch records contained only id and name; this fixture does not use the business encoder.
        val old = listOf("OYO-BUSINESS-24", 0, 0, 0, 0, 0, -1, 0, 0,
            CurrencyCatalogCodec.encode(CurrencyCatalog()), CurrencyCashCodec.encode(CurrencyCashBook()),
            0, 0, 0, 0, 0, 0, 0, 0, 0, 1, "B2", "الفرع القديم", 0, 0, 0, 0)
            .joinToString("") { value ->
                val field = value.toString()
                "${field.length}:$field"
            }
        val state = BusinessSnapshotCodec.decode(old)
        assertEquals(listOf(Branch("B2", "الفرع القديم")), state.branches)
        val next = state.copy(contacts = listOf(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertNull(BusinessSnapshotCodec.appendSegment(old, state, next))
        val migrated = BusinessSnapshotCodec.encode(next)
        assertTrue(migrated.startsWith("15:OYO-BUSINESS-25"))
        assertEquals(next, BusinessSnapshotCodec.decode(migrated))
    }

    @Test fun storeOrderApprovalCreatesOneInvoiceAndOneStockPost() {
        val store = MemoryStore()
        val repo = setup(store)
        assertTrue(repo.editProduct(repo.products.single().copy(published = true)))
        val stockBefore = repo.products.single().stockQuantity
        assertTrue(repo.submitStoreOrder("أحمد علي", "777123456", mapOf("p" to 2), "توصيل"))
        assertEquals(stockBefore, repo.products.single().stockQuantity)
        assertTrue(repo.invoices.isEmpty())
        assertFalse(repo.submitStoreOrder("أحمد علي", "777123456", mapOf("p" to 2)))
        val order = repo.storeOrders.single()
        assertEquals(StoreOrder.Status.PENDING, order.status)
        assertTrue(repo.approveStoreOrder(order.id))
        assertFalse(repo.approveStoreOrder(order.id))
        val completed = repo.storeOrders.single()
        assertEquals(StoreOrder.Status.COMPLETED, completed.status)
        assertEquals(completed.invoiceId, repo.invoices.single().id)
        assertEquals(8.0, repo.products.single().stockQuantity)
        val customer = repo.contacts.single { it.phone == "777123456" }
        assertEquals(600L, customer.balance)
        val reopened = BusinessRepository(store)
        assertEquals(repo.storeOrders, reopened.storeOrders)
        assertEquals(repo.invoices, reopened.invoices)
        assertFalse(reopened.approveStoreOrder(order.id))
    }

    @Test fun rejectedOrUnavailableStoreOrderNeverPostsFinancially() {
        val store = MemoryStore()
        val repo = setup(store)
        assertTrue(repo.editProduct(repo.products.single().copy(published = true)))
        assertTrue(repo.submitStoreOrder("عميل", "711111111", mapOf("p" to 1)))
        val rejected = repo.storeOrders.single().id
        assertTrue(repo.rejectStoreOrder(rejected))
        assertFalse(repo.rejectStoreOrder(rejected))
        assertTrue(repo.invoices.isEmpty())
        assertEquals(10.0, repo.products.single().stockQuantity)

        assertTrue(repo.submitStoreOrder("عميل", "711111111", mapOf("p" to 10)))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))
        val pending = repo.storeOrders.single { it.status == StoreOrder.Status.PENDING }
        val invoiceCount = repo.invoices.size
        val contactCount = repo.contacts.size
        assertFalse(repo.approveStoreOrder(pending.id))
        assertEquals(StoreOrder.Status.PENDING, repo.storeOrders.single { it.id == pending.id }.status)
        assertEquals(invoiceCount, repo.invoices.size)
        assertEquals(contactCount, repo.contacts.size)
        assertEquals(9.0, repo.products.single().stockQuantity)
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

