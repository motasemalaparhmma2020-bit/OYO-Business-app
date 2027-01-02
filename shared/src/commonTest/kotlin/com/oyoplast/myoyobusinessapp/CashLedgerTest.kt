package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import kotlin.test.*

class CashLedgerTest {
    private class Store : BusinessStore {
        var data: String? = null
        var reject = false
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (reject || data != expected) return false
            data = next
            return true
        }
    }

    @Test fun capitalIncomeExpenseWithdrawalAreDistinct() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 10000, "opening"))
        assertTrue(repo.postCash("2", CashKind.OTHER_INCOME, 2000, "service"))
        assertTrue(repo.postCash("3", CashKind.EXPENSE, 1000, "rent"))
        assertTrue(repo.postCash("4", CashKind.OWNER_WITHDRAWAL, 500, "owner"))
        assertEquals(10500L, repo.cashBalance)
        assertEquals(1000L, repo.accountingEngine.calculateNetProfit())
        val balances = repo.accountingEngine.getAccounts().associate { it.id to it.balance }
        assertEquals(10000L, balances[AccountingEngine.ACC_CAPITAL])
        assertEquals(-500L, balances[AccountingEngine.ACC_DRAWINGS])
        assertEquals(4, repo.cashJournal().size)
    }

    @Test fun rejectsDuplicateInvalidAndUnfundedRequests() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "opening"))
        assertFalse(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "retry"))
        assertFalse(repo.postCash("2", CashKind.EXPENSE, 1001, "overdraw"))
        assertFalse(repo.postCash("3", CashKind.EXPENSE, -1, "invalid"))
        assertFalse(repo.postCash("", CashKind.OTHER_INCOME, 1, "invalid id"))
        assertFalse(repo.postCash("4", CashKind.EXPENSE, 100, ""))
        assertEquals(1000L, repo.cashBalance)
        assertEquals(1, repo.cashJournal().size)
    }

    @Test fun committedCashRestoresAndRejectedSaveIsUnchanged() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "رأس المال"))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 300, "إيجار"))
        val reopened = BusinessRepository(store)
        assertEquals(700L, reopened.cashBalance)
        assertEquals(-300L, reopened.accountingEngine.calculateNetProfit())
        assertEquals(repo.cashJournal(), reopened.cashJournal())
        val prior = store.data
        store.reject = true
        assertFalse(reopened.postCash("3", CashKind.EXPENSE, 100, "رفض"))
        assertEquals(prior, store.data)
        assertEquals(700L, reopened.cashBalance)
        assertEquals(2, reopened.cashJournal().size)
    }

    @Test fun staleRepositoryCannotDoubleSpend() {
        val store = Store()
        val a = BusinessRepository(store)
        assertTrue(a.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "opening"))
        val b = BusinessRepository(store)
        assertTrue(a.postCash("2", CashKind.EXPENSE, 800, "first"))
        assertFalse(b.postCash("3", CashKind.EXPENSE, 800, "second"))
        assertEquals(200L, BusinessRepository(store).cashBalance)
    }
}
