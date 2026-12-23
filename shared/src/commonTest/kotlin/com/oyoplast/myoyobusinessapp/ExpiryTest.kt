package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessNotices
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.NoticeKind
import com.oyoplast.myoyobusinessapp.data.parseExpiryDate
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

class ExpiryTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    private fun repoWithProduct(expiry: Long?): BusinessRepository {
        val repo = BusinessRepository(Store())
        assertTrue(repo.addProduct(Product("p1", "حليب", "001", 1000, 1500, 5.0, "عام", "علبة")))
        assertTrue(repo.editProduct(repo.products.single().copy(expiryDate = expiry)))
        return repo
    }

    private fun expiryNotices(repo: BusinessRepository, now: Long) = BusinessNotices.derive(
        repo.invoices, repo.vouchers, repo.products, emptyList(), emptyList(), emptyList(), emptyList(), now,
    ).filter { it.kind == NoticeKind.EXPIRY }

    @Test fun parsesValidExpiryDatesOnly() {
        val value = parseExpiryDate("2027-01-31")
        assertNotNull(value)
        assertEquals("2027-01-31", personalDate(value))
        assertNull(parseExpiryDate("2027-02-31"))
        assertNull(parseExpiryDate("31-01-2027"))
        assertNull(parseExpiryDate("abcd-ef-gh"))
        assertNull(parseExpiryDate(""))
    }

    @Test fun expiryNoticeAppearsWithinThirtyDaysThenExpires() {
        val expiry = 1_800_000_000_000L
        val repo = repoWithProduct(expiry)
        val soon = expiry - 5L * 86_400_000L
        val near = expiryNotices(repo, soon)
        assertEquals(1, near.size)
        assertTrue(near.single().title.contains("قرب انتهاء الصلاحية"))
        assertTrue(near.single().body.contains("خلال 6 يوم"))
        assertTrue(expiryNotices(repo, expiry - 60L * 86_400_000L).isEmpty())
        assertTrue(expiryNotices(repo, expiry - 40L * 86_400_000L).isEmpty())
        val expired = expiryNotices(repo, expiry + 86_400_000L)
        assertEquals(1, expired.size)
        assertTrue(expired.single().title.contains("انتهت صلاحية"))
    }

    @Test fun snapshotKeepsExpiryAfterReload() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p1", "حليب", "001", 1000, 1500, 5.0, "عام", "علبة")))
        val expiry = parseExpiryDate("2027-06-30")
        assertTrue(repo.editProduct(repo.products.single().copy(expiryDate = expiry)))
        val reopened = BusinessRepository(store)
        assertEquals(expiry, reopened.products.single().expiryDate)
        val plain = BusinessRepository(Store())
        assertTrue(plain.addProduct(Product("p2", "أرز", "002", 1000, 1500, 5.0, "عام", "كيس")))
        assertNull(plain.products.single().expiryDate)
    }
}
