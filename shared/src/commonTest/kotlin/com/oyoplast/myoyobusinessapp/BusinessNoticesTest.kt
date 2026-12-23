package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.ui.screens.noticeAgo
import kotlin.test.*

class BusinessNoticesTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    @Test fun deriveIncludesInvoicesVouchersStockAndFinance() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(Product("p1", "أرز", "001", 30000, 50000, 10.0, "عام", "كيس", minimumStock = 5.0)))
        assertTrue(repo.addContact(Contact("c1", "أحمد", "777000001", Contact.ContactType.CUSTOMER, 0L)))
        assertTrue(repo.processSale(null, "عميل نقدي", listOf(InvoiceItem("p1", "أرز", 8.0, 50000, 400000)), 400000, 0))
        assertTrue(repo.processSale("c1", "أحمد", listOf(InvoiceItem("p1", "أرز", 1.0, 50000, 50000)), 0, 0))
        assertTrue(repo.addVoucher(Voucher("v1", Voucher.VoucherType.RECEIPT, "c1", "أحمد", 50000, 0L, "سداد جزئي")))
        assertTrue(repo.postFunds("exp-1", BusinessRepository.FundsAccount.CASH, BusinessRepository.CashKind.EXPENSE, 10000, "كهرباء"))

        val notices = BusinessNotices.derive(repo.invoices, repo.vouchers, repo.products, repo.stockTransfers,
            repo.storeOrders, repo.accountingEngine.getJournalEntries(), emptyList(), 1_700_000_000_000)

        val kinds = notices.map { it.kind }.toSet()
        assertTrue(NoticeKind.SALES in kinds)
        assertTrue(NoticeKind.VOUCHERS in kinds)
        assertTrue(NoticeKind.FINANCE in kinds)
        assertTrue(NoticeKind.STOCK in kinds)
        assertTrue(notices.any { it.title.contains("مخزون منخفض") })
        assertTrue(notices.count { it.kind == NoticeKind.SALES } == 2)
        assertEquals(notices.size, notices.map { it.id }.toSet().size)
        assertTrue(notices.zipWithNext().all { (a, b) -> a.timestamp >= b.timestamp })
    }

    @Test fun readIdsAndEventsPersistPerScope() {
        val stores = mutableMapOf<String, Store>()
        val books = DeviceBooks { key -> stores.getOrPut(key) { Store() } }
        val ids = setOf("invoice:INV-1001:SALE", "voucher:v1:RECEIPT")
        assertTrue(NoticeStore.saveReadIds(books, "demo", ids))
        assertEquals(ids, NoticeStore.readIds(books, "demo"))
        assertTrue(NoticeStore.readIds(books, "business").isEmpty())
        val event = BusinessNotice("sync:demo:1", NoticeKind.SYNC, "فشل في المزامنة", "تعذر الاتصال", 1234L, 25)
        assertTrue(NoticeStore.record(books, "demo", event))
        assertFalse(NoticeStore.record(books, "demo", event))
        val events = NoticeStore.events(books, "demo")
        assertEquals(1, events.size)
        assertEquals(NoticeKind.SYNC, events.single().kind)
        assertEquals("تعذر الاتصال", events.single().body)
        assertEquals(25, events.single().target)
        assertTrue(NoticeStore.clearEvents(books, "demo"))
        assertTrue(NoticeStore.events(books, "demo").isEmpty())
    }

    @Test fun formatsMoneyAndAgoLabels() {
        assertEquals("1,250 ر.ي", noticeMoney(125_000L))
        assertEquals("1,250.50 ر.ي", noticeMoney(125_050L))
        assertEquals("الآن", noticeAgo(1_000L, 1_030L))
        assertEquals("منذ 5 دقائق", noticeAgo(0L, 5 * 60_000L))
        assertEquals("منذ ساعتين", noticeAgo(0L, 2 * 3_600_000L))
    }
}
