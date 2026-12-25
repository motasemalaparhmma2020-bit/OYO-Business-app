package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.FixedAsset
import kotlin.test.*

/** OYO-ASSET-01 (B10): straight-line monthly depreciation, capped, and disposal at book value. */
class FixedAssetsTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    private fun BusinessRepository.account(id: String) =
        accountingEngine.getAccounts().single { it.id == id }.balance

    private fun book(repo: BusinessRepository) {
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 5_000_000, "رأس المال"))
        assertTrue(repo.addFixedAsset(FixedAsset("a1", "ثلاجة عرض", 1_200_000, 1L, 12, 0)))
    }

    @Test
    fun monthlyDepreciationChargesTheExpenseAndTheContraAsset() {
        val repo = BusinessRepository()
        book(repo)

        assertTrue(repo.depreciateAsset("a1", "2026-12"))

        assertEquals(100_000L, repo.account(AccountingEngine.ACC_DEPRECIATION))
        assertEquals(-100_000L, repo.account(AccountingEngine.ACC_ACCUM_DEPRECIATION))
        assertFalse(repo.depreciateAsset("a1", "2026-12"))      // never twice in one month
        assertTrue(repo.depreciateAsset("a1", "2027-01"))
        assertEquals(-200_000L, repo.account(AccountingEngine.ACC_ACCUM_DEPRECIATION))
        val report = repo.accountingEngine.financialReport()
        assertTrue(report.positionBalanced)
        assertEquals(5_000_000L - 200_000L, report.assets)      // cash 3.8M + cost 1.2M - accumulated 0.2M
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun depreciationStopsAtTheDepreciableAmount() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 5_000_000, "رأس المال"))
        assertTrue(repo.addFixedAsset(FixedAsset("a2", "حاسب", 100_000, 1L, 3, 10_000)))
        assertTrue(repo.depreciateAsset("a2", "2026-01"))
        assertTrue(repo.depreciateAsset("a2", "2026-02"))
        assertTrue(repo.depreciateAsset("a2", "2026-03"))
        assertEquals(-90_000L, repo.account(AccountingEngine.ACC_ACCUM_DEPRECIATION))
        assertFalse(repo.depreciateAsset("a2", "2026-04"))
    }

    @Test
    fun disposalRemovesCostAndBooksTheLoss() {
        val repo = BusinessRepository()
        book(repo)
        assertTrue(repo.depreciateAsset("a1", "2026-12"))
        assertTrue(repo.depreciateAsset("a1", "2027-01"))

        assertTrue(repo.disposeFixedAsset("a1", 700_000, FundsAccount.CASH))

        assertEquals(0L, repo.account(AccountingEngine.ACC_ACCUM_DEPRECIATION))
        assertEquals(0L, repo.account(AccountingEngine.ACC_FIXED_ASSETS))
        assertEquals(3_800_000L + 700_000L, repo.fundsBalance(FundsAccount.CASH))
        assertEquals(300_000L, repo.account(AccountingEngine.ACC_EXPENSES))   // 1,000,000 book - 700,000 proceeds
        assertFalse(repo.disposeFixedAsset("a1", 0))
        assertFalse(repo.depreciateAsset("a1", "2027-02"))
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun assetsSurviveReloadAndBadTermsAreRejected() {
        val store = Store()
        val repo = BusinessRepository(store)
        book(repo)
        assertFalse(repo.addFixedAsset(FixedAsset("a3", "بلا عمر", 100_000, 1L, 0)))
        assertFalse(repo.addFixedAsset(FixedAsset("a4", "قيمة تخريد أكبر", 100_000, 1L, 12, 100_000)))
        assertFalse(repo.addFixedAsset(FixedAsset("a1", "مكرر", 100_000, 1L, 12)))
        assertTrue(repo.depreciateAsset("a1", "2026-12"))

        val reopened = BusinessRepository(store)
        assertEquals("ثلاجة عرض", reopened.fixedAssets.single().name)
        assertEquals(-100_000L, reopened.account(AccountingEngine.ACC_ACCUM_DEPRECIATION))
        assertFalse(reopened.depreciateAsset("a1", "2026-12"))
        assertTrue(reopened.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
