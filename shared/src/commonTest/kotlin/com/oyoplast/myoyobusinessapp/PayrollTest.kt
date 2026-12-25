package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.Employee
import kotlin.test.*

/** OYO-PAY-01 (B9): monthly salary accrual, withheld deductions and one-time payment. */
class PayrollTest {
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

    private fun staff(repo: BusinessRepository) {
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 5_000_000, "رأس المال"))
        assertTrue(repo.addEmployee(Employee("e1", "أحمد", "777000000", 300_000, 50_000, 20_000)))
    }

    @Test
    fun accrualExpensesGrossAndHoldsNetAndDeductions() {
        val repo = BusinessRepository()
        staff(repo)

        assertTrue(repo.accruePayroll("e1", "2026-12"))

        assertEquals(350_000L, repo.account(AccountingEngine.ACC_SALARIES))
        assertEquals(330_000L, repo.account(AccountingEngine.ACC_SALARIES_PAYABLE))
        assertEquals(20_000L, repo.account(AccountingEngine.ACC_DEDUCTIONS_PAYABLE))
        val run = repo.payrollRuns.single()
        assertEquals(350_000L, run.gross)
        assertEquals(20_000L, run.deductions)
        assertEquals(330_000L, run.net)
        assertFalse(run.paid)
        assertFalse(repo.accruePayroll("e1", "2026-12"))      // same month, same employee
        assertFalse(repo.accruePayroll("e1", "2026-13"))      // not a month
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun payingClearsTheLiabilityOnceOutOfTheDrawer() {
        val repo = BusinessRepository()
        staff(repo)
        assertTrue(repo.accruePayroll("e1", "2026-12"))
        val run = repo.payrollRuns.single()
        val cashBefore = repo.fundsBalance(FundsAccount.CASH)

        assertTrue(repo.payPayrollRun(run.id))
        assertTrue(repo.payrollRuns.single().paid)
        assertEquals(0L, repo.account(AccountingEngine.ACC_SALARIES_PAYABLE))
        assertEquals(20_000L, repo.account(AccountingEngine.ACC_DEDUCTIONS_PAYABLE))
        assertEquals(cashBefore - 330_000L, repo.fundsBalance(FundsAccount.CASH))
        assertFalse(repo.payPayrollRun(run.id))
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun paymentIsRefusedWhenTheDrawerCannotCoverIt() {
        val repo = BusinessRepository()
        assertTrue(repo.addEmployee(Employee("e2", "سالم", "", 900_000)))
        assertTrue(repo.accruePayroll("e2", "2026-12"))
        assertFalse(repo.payPayrollRun(repo.payrollRuns.single().id))
        assertFalse(repo.payrollRuns.single().paid)
        assertEquals(900_000L, repo.account(AccountingEngine.ACC_SALARIES_PAYABLE))
    }

    @Test
    fun payrollRecordsSurviveReloadAndRejectBadTerms() {
        val store = Store()
        val repo = BusinessRepository(store)
        staff(repo)
        assertFalse(repo.addEmployee(Employee("e3", "بلا راتب", "", 0)))
        assertFalse(repo.addEmployee(Employee("e4", "استقطاع أكبر", "", 100, 0, 200)))
        assertFalse(repo.addEmployee(Employee("e1", "مكرر", "", 100)))
        assertTrue(repo.accruePayroll("e1", "2026-11"))
        assertTrue(repo.payPayrollRun(repo.payrollRuns.single().id))

        val reopened = BusinessRepository(store)
        assertEquals(1, reopened.employees.size)
        assertEquals("أحمد", reopened.employees.single().name)
        assertEquals(true, reopened.payrollRuns.single().paid)
        assertEquals("2026-11", reopened.payrollRuns.single().month)
        assertFalse(reopened.accruePayroll("e1", "2026-11"))
        assertTrue(reopened.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
