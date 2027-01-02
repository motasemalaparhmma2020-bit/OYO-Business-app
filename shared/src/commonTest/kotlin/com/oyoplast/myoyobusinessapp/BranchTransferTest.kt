package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.interBranchElimination
import kotlin.test.*

/** OYO-BRANCH-02/03 (B12 step 3): transfers between branches and their elimination. */
class BranchTransferTest {
    private fun repo() = BusinessRepository().apply {
        assertTrue(postCash("cap", CashKind.CAPITAL_DEPOSIT, 1_000_000, "رأس المال"))
        assertTrue(addBranch("فرع عدن"))
        assertTrue(addBranch("فرع تعز"))
    }

    private fun BusinessRepository.balance(id: String) = accountingEngine.getAccounts().single { it.id == id }.balance

    @Test fun transferMovesTheLiabilityAndCancelsOutOnConsolidation() {
        val repo = repo()
        val before = repo.accountingEngine.financialReport()
        assertTrue(repo.transferBetweenBranches("MAIN", "B1", 300_000, "تمويل فرع عدن"))

        assertEquals(300_000L, repo.balance(AccountingEngine.ACC_BRANCH_RECEIVABLE))
        assertEquals(300_000L, repo.balance(AccountingEngine.ACC_BRANCH_PAYABLE))
        assertEquals(1_000_000L, repo.fundsBalance(FundsAccount.CASH))
        val after = repo.accountingEngine.financialReport()
        assertEquals(before.assets + 300_000, after.assets)
        assertEquals(before.liabilities + 300_000, after.liabilities)
        assertEquals(300_000L, repo.accountingEngine.interBranchElimination())
        assertEquals(before.assets, after.assets - repo.accountingEngine.interBranchElimination())
        assertEquals(before.liabilities, after.liabilities - repo.accountingEngine.interBranchElimination())
        assertTrue(after.trialBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun transferRefusesSameBranchUnknownBranchAndZero() {
        val repo = repo()
        assertFalse(repo.transferBetweenBranches("MAIN", "MAIN", 100, "نفس الفرع"))
        assertFalse(repo.transferBetweenBranches("MAIN", "B9", 100, "فرع مجهول"))
        assertFalse(repo.transferBetweenBranches("B1", "B2", 0, "صفر"))
        assertFalse(repo.transferBetweenBranches("B1", "B2", -5, "سالب"))
        assertEquals(0L, repo.accountingEngine.interBranchElimination())
        assertTrue(repo.transferBetweenBranches("B1", "B2", 50_000, "تحويل داخلي"))
        assertEquals(50_000L, repo.accountingEngine.interBranchElimination())
    }
}
