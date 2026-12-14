package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import kotlin.test.*

class PersonalRepositoryTest {
    private class Store : BusinessStore {
        var value: String? = null
        var reject = false
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (reject || value != expected) return false
            value = next
            return true
        }
    }

    @Test fun cashDebtAndReceivablesPersistCorrectly() {
        val store = Store()
        val repo = PersonalRepository(store)
        assertTrue(repo.post("1", PersonalKind.INCOME, 1000, "راتب"))
        assertTrue(repo.post("2", PersonalKind.EXPENSE, 200, "غذاء"))
        assertTrue(repo.post("3", PersonalKind.BORROW, 300, "دين"))
        assertTrue(repo.post("4", PersonalKind.LEND, 400, "إقراض"))
        assertTrue(repo.post("5", PersonalKind.REPAY, 100, "سداد"))
        assertTrue(repo.post("6", PersonalKind.RECEIVE, 50, "تحصيل"))
        val reopened = PersonalRepository(store)
        assertEquals(PersonalTotals(650, 1000, 200, 200, 350), reopened.totals)
        assertEquals(repo.entries, reopened.entries)
    }

    @Test fun rejectsInsufficientFundsExcessSettlementAndDuplicates() {
        val repo = PersonalRepository()
        assertFalse(repo.post("1", PersonalKind.EXPENSE, 1, "invalid"))
        assertTrue(repo.post("1", PersonalKind.INCOME, 100, "income"))
        assertFalse(repo.post("1", PersonalKind.INCOME, 100, "duplicate"))
        assertFalse(repo.post("2", PersonalKind.REPAY, 1, "no debt"))
        assertFalse(repo.post("2", PersonalKind.RECEIVE, 1, "no receivable"))
        assertFalse(repo.post("2", PersonalKind.LEND, 101, "insufficient"))
        assertEquals(100L, repo.totals.cash)
        assertEquals(1, repo.entries.size)
    }

    @Test fun staleAndFailedWritesCannotPublish() {
        val store = Store()
        val first = PersonalRepository(store)
        assertTrue(first.post("1", PersonalKind.INCOME, 100, "income"))
        val stale = PersonalRepository(store)
        assertTrue(first.post("2", PersonalKind.EXPENSE, 70, "expense"))
        assertFalse(stale.post("3", PersonalKind.EXPENSE, 70, "stale"))
        val current = PersonalRepository(store)
        store.reject = true
        assertFalse(current.post("3", PersonalKind.EXPENSE, 20, "failed"))
        assertEquals(30L, current.totals.cash)
        assertEquals(30L, PersonalRepository(store).totals.cash)
    }

    @Test fun corruptPayloadIsNotSilentlyReset() {
        val store = Store().apply { value = "invalid" }
        assertFails { PersonalRepository(store) }
        assertEquals("invalid", store.value)
    }

    @Test fun overflowIsRejected() {
        val repo = PersonalRepository()
        assertTrue(repo.post("1", PersonalKind.INCOME, Long.MAX_VALUE, "income"))
        assertFalse(repo.post("2", PersonalKind.INCOME, 1, "overflow"))
        assertEquals(Long.MAX_VALUE, repo.totals.cash)
    }
}
