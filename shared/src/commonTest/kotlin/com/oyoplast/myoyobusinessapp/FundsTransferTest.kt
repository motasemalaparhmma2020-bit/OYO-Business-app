package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import kotlin.test.*

class FundsTransferTest {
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

    @Test fun transfersPreserveAssetsAndProfit() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 10000, "opening"))
        assertTrue(repo.transferFunds("1", FundsAccount.CASH, FundsAccount.WALLET, 4000, "deposit"))
        assertTrue(repo.transferFunds("2", FundsAccount.WALLET, FundsAccount.BANK, 1000, "deposit"))
        assertEquals(6000L, repo.cashBalance)
        assertEquals(3000L, repo.fundsBalance(FundsAccount.WALLET))
        assertEquals(1000L, repo.fundsBalance(FundsAccount.BANK))
        assertEquals(10000L, repo.accountingEngine.getTotalAssets())
        assertEquals(0L, repo.accountingEngine.calculateNetProfit())
        assertEquals(2, repo.fundsJournal(FundsAccount.WALLET).size)
    }

    @Test fun transfersRejectDuplicatesOverdraftAndSameAccount() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "opening"))
        assertTrue(repo.transferFunds("1", FundsAccount.CASH, FundsAccount.BANK, 500, "transfer"))
        val before = repo.exportBusinessBackup()
        assertFalse(repo.transferFunds("1", FundsAccount.CASH, FundsAccount.BANK, 500, "retry"))
        assertFalse(repo.transferFunds("2", FundsAccount.CASH, FundsAccount.WALLET, 501, "overdraw"))
        assertFalse(repo.transferFunds("3", FundsAccount.CASH, FundsAccount.CASH, 100, "same"))
        assertFalse(repo.transferFunds("4", FundsAccount.CASH, FundsAccount.WALLET, -1, "invalid"))
        assertEquals(before, repo.exportBusinessBackup())
    }

    @Test fun walletExpensesAndBankIncomeSurviveReload() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.postFunds("1", FundsAccount.WALLET, CashKind.CAPITAL_DEPOSIT, 1000, "opening"))
        assertTrue(repo.postFunds("2", FundsAccount.WALLET, CashKind.EXPENSE, 200, "expense"))
        assertTrue(repo.postFunds("3", FundsAccount.BANK, CashKind.OTHER_INCOME, 300, "income"))
        assertTrue(repo.transferFunds("1", FundsAccount.WALLET, FundsAccount.BANK, 500, "transfer"))
        val restored = BusinessRepository(store)
        assertEquals(300L, restored.fundsBalance(FundsAccount.WALLET))
        assertEquals(800L, restored.fundsBalance(FundsAccount.BANK))
        assertEquals(100L, restored.accountingEngine.calculateNetProfit())
        assertEquals(repo.exportBusinessBackup(), restored.exportBusinessBackup())
        store.reject = true
        assertFalse(restored.transferFunds("2", FundsAccount.BANK, FundsAccount.CASH, 100, "failed save"))
        assertEquals(800L, restored.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, restored.cashBalance)
    }

    @Test fun staleWriterCannotTransferSameFunds() {
        val store = Store()
        val first = BusinessRepository(store)
        assertTrue(first.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "opening"))
        val stale = BusinessRepository(store)
        assertTrue(first.transferFunds("1", FundsAccount.CASH, FundsAccount.WALLET, 800, "first"))
        assertFalse(stale.transferFunds("2", FundsAccount.CASH, FundsAccount.BANK, 800, "stale"))
        assertEquals(200L, BusinessRepository(store).cashBalance)
    }
}
