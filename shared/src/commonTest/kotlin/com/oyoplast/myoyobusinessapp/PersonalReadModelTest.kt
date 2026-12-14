package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import kotlin.test.*
import kotlin.coroutines.*

class PersonalReadModelTest {
    private class Store : PersonalAsyncStore {
        var payload: String? = null
        var throwOnWrite = false
        override suspend fun compareAndSet(expected: String?, next: String): Boolean {
            if (throwOnWrite) error("storage unavailable")
            if (payload != expected) return false
            payload = next
            return true
        }
    }

    private fun run(block: suspend () -> Unit) {
        var result: Result<Unit>? = null
        block.startCoroutine(object : Continuation<Unit> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<Unit>) { result = value }
        })
        checkNotNull(result).getOrThrow()
    }

    @Test fun cachedBalancesAndMonthIndexRefreshAfterSuccessfulCommit() {
        var now = 1767225600000L
        val repo = PersonalRepository(nowMillis = { now })
        assertEquals(0L, repo.totals.cash)
        assertEquals(0L, repo.monthAmount("2026-01", PersonalKind.INCOME))
        assertTrue(repo.post("1", PersonalKind.INCOME, 1000, "salary"))
        assertEquals(1000L, repo.totals.cash)
        assertEquals(1000L, repo.monthAmount("2026-01", PersonalKind.INCOME))
        assertTrue(repo.addWallet("2", "wallet"))
        assertTrue(repo.transfer("3", "MAIN", "2", 200))
        assertEquals(800L, repo.walletBalance("MAIN"))
        assertEquals(200L, repo.walletBalance("2"))
        assertTrue(repo.addDebt("4", "supplier", "", true, 300, "2026-01-31", "", 100, false))
        assertEquals(300L, repo.debtOriginal("4"))
        assertEquals(300L, repo.debtBalance("4"))
        assertTrue(repo.settleDebt("5", "4", 50))
        assertEquals(300L, repo.debtOriginal("4"))
        assertEquals(250L, repo.debtBalance("4"))
        assertEquals(PersonalInstallment("2026-01-31", 50), repo.nextInstallment("4"))
        now = 1769904000000L
        assertTrue(repo.post("6", PersonalKind.EXPENSE, 20, "food", category = "food"))
        assertEquals(20L, repo.monthAmount("2026-02", PersonalKind.EXPENSE, "food"))
        assertEquals(0L, repo.monthAmount("2026-01", PersonalKind.EXPENSE, "food"))
        assertEquals(930L, repo.totals.cash)
    }

    @Test fun asynchronousStorageExceptionDoesNotPublishAndAllowsRetry() = run {
        val store = Store()
        val repo = PersonalRepository.openAsync(PersonalStoreSession(store, null))
        assertEquals(0L, repo.totals.cash)
        assertTrue(repo.perform { post("1", PersonalKind.INCOME, 500, "salary") })
        assertEquals(500L, repo.totals.cash)
        store.throwOnWrite = true
        assertFalse(repo.perform { post("2", PersonalKind.EXPENSE, 100, "failure") })
        assertFalse(repo.saving)
        assertEquals(500L, repo.totals.cash)
        store.throwOnWrite = false
        assertTrue(repo.perform { post("2", PersonalKind.EXPENSE, 100, "retry") })
        assertEquals(400L, repo.totals.cash)
        assertEquals(400L, PersonalRepository.openAsync(PersonalStoreSession(store, store.payload)).totals.cash)
    }

    @Test fun invalidTimestampCannotCreateUnrenderableTransaction() {
        val repo = PersonalRepository(nowMillis = { Long.MAX_VALUE })
        assertFalse(repo.post("1", PersonalKind.INCOME, 100, "invalid time"))
        assertTrue(repo.entries.isEmpty())
        assertEquals(0L, repo.totals.cash)
    }
}
