package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import kotlin.test.*

class PersonalV2Test {
    private class Store : BusinessStore {
        var payload: String? = null
        var reject = false
        override fun load(): String? = payload
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (reject || expected != payload) return false
            payload = next
            return true
        }
    }

    @Test fun individualDebtAndSettlementDoNotMixPeopleOrIncome() {
        val store = Store()
        val repo = PersonalRepository(store) { 1767225600000L }
        assertTrue(repo.post("1", PersonalKind.INCOME, 1000, "راتب"))
        assertTrue(repo.addDebt("2", "متجر", "777", true, 300, "2026-01-20", "دين سابق", 100, false))
        assertTrue(repo.addDebt("3", "صديق", "733", true, 200, "2026-01-25", "سلفة", 0, true))
        assertEquals(1200L, repo.totals.cash)
        assertEquals(1000L, repo.totals.income)
        assertFalse(repo.settleDebt("4", "2", 301))
        assertTrue(repo.settleDebt("4", "2", 100))
        val reopened = PersonalRepository(store) { 1767225600000L }
        assertEquals(200L, reopened.debtBalance("2"))
        assertEquals(200L, reopened.debtBalance("3"))
        assertEquals(1100L, reopened.totals.cash)
        assertEquals(400L, reopened.totals.owed)
        assertEquals(0L, reopened.totals.expense)
    }

    @Test fun transfersAndSavingsPreserveCashAndRejectOverdraft() {
        val repo = PersonalRepository()
        assertTrue(repo.post("1", PersonalKind.INCOME, 1000, "راتب"))
        assertTrue(repo.addWallet("2", "محفظة"))
        assertTrue(repo.addGoal("3", "ادخار", 500))
        assertTrue(repo.transfer("4", "MAIN", "2", 300))
        assertTrue(repo.transfer("5", "2", "GOAL-3", 100))
        assertFalse(repo.transfer("6", "2", "GOAL-3", 201))
        assertEquals(700L, repo.walletBalance("MAIN"))
        assertEquals(200L, repo.walletBalance("2"))
        assertEquals(100L, repo.walletBalance("GOAL-3"))
        assertEquals(1000L, repo.totals.cash)
        assertEquals(0L, repo.totals.expense)
    }

    @Test fun budgetUsesActualMonthlyExpensesNotDebtOrTransfers() {
        var time = 1767225600000L
        val store = Store()
        val repo = PersonalRepository(store) { time }
        assertTrue(repo.post("1", PersonalKind.INCOME, 1000, "دخل"))
        assertTrue(repo.setBudget("2026-01", "الطعام", 200))
        assertTrue(repo.post("2", PersonalKind.EXPENSE, 190, "طعام", category = "الطعام"))
        assertTrue(repo.addDebt("3", "صديق", "", true, 100, "", "", 0, true))
        assertTrue(repo.settleDebt("4", "3", 100))
        assertEquals(190L, repo.monthAmount("2026-01", PersonalKind.EXPENSE, "الطعام"))
        time = 1769904000000L
        assertTrue(repo.post("5", PersonalKind.EXPENSE, 50, "طعام", category = "الطعام"))
        assertEquals(50L, repo.monthAmount("2026-02", PersonalKind.EXPENSE, "الطعام"))
        assertEquals(190L, PersonalRepository(store).monthAmount("2026-01", PersonalKind.EXPENSE, "الطعام"))
    }

    @Test fun oldSnapshotMigratesWithoutInventingNamedDebts() {
        val fields = listOf("OYO-PERSONAL-1", "2", "1", "INCOME", "500", "راتب", "1767225600000",
            "2", "BORROW", "200", "سلفة", "1767225600000")
        val store = Store().apply { payload = fields.joinToString("") { it.length.toString() + ":" + it } }
        val repo = PersonalRepository(store)
        assertEquals(700L, repo.totals.cash)
        assertEquals(200L, repo.legacyDebt(true))
        assertTrue(repo.debts.isEmpty())
        assertTrue(repo.post("3", PersonalKind.REPAY, 100, "سداد"))
        val reopened = PersonalRepository(store)
        assertEquals(600L, reopened.totals.cash)
        assertEquals(100L, reopened.legacyDebt(true))
    }

    @Test fun backupAndFailedStorageAreNonDestructive() {
        val store = Store()
        val repo = PersonalRepository(store)
        assertTrue(repo.post("1", PersonalKind.INCOME, 1000, "دخل"))
        assertTrue(repo.saveProfile("مستخدم", "777", true))
        val backup = repo.exportBackup()
        val destination = Store()
        val restored = PersonalRepository(destination)
        assertTrue(restored.restoreEmpty(backup))
        assertEquals(repo.totals, restored.totals)
        assertEquals(repo.profile, restored.profile)
        assertFalse(restored.restoreEmpty(backup))
        val before = store.payload
        store.reject = true
        assertFalse(repo.post("2", PersonalKind.EXPENSE, 100, "فشل"))
        assertEquals(before, store.payload)
        assertEquals(1000L, repo.totals.cash)
        assertFalse(PersonalRepository(Store()).restoreEmpty("invalid"))
    }

    @Test fun dueDateAndDuplicateIdsAreValidated() {
        val repo = PersonalRepository()
        assertFalse(repo.addDebt("1", "متجر", "", true, 100, "2026-02-30", "", 0, false))
        assertTrue(repo.addDebt("1", "متجر", "", true, 100, "2026-02-28", "", 0, false))
        assertFalse(repo.addDebt("1", "آخر", "", true, 50, "", "", 0, false))
        assertEquals(100L, repo.totals.owed)
        assertEquals(0L, repo.totals.cash)
    }
}
