package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.OyoChart
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.Account
import kotlin.test.*

/** OYO-CHART-01: hierarchy covers every posting account and expense categories post correctly. */
class ChartOfAccountsTest {
    @Test fun everyPostingAccountSitsUnderAnExistingGroup() {
        val all = OyoChart.all()
        val codes = all.map { it.code }
        assertEquals(codes.distinct().size, codes.size)
        val groups = all.filter { !it.postable }.map { it.code }.toSet()
        val posting = all.filter { it.postable }
        assertEquals(AccountingEngine.defaultAccounts().map { it.id }.sorted(), posting.map { it.code }.sorted())
        for (node in posting) {
            assertNotNull(node.parent, node.code + " has no parent")
            assertTrue(node.parent in groups, node.code + " parent is missing")
        }
        for (node in all.filter { !it.postable }) {
            val parent = node.parent ?: continue
            assertTrue(all.any { it.code == parent && !it.postable }, node.code + " group parent missing")
        }
    }

    @Test fun orderedTreeStartsAtRootsAndReachesEveryNode() {
        val rows = OyoChart.ordered()
        assertEquals(OyoChart.all().size, rows.size)
        assertEquals(0, rows.first().second)
        assertTrue(rows.any { it.first.code == "101" && it.second == 2 })
        assertTrue(rows.any { it.first.code == "521" && it.second == 2 })
    }

    @Test fun groupTotalsEqualTheSumOfTheirAccounts() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 10000, "capital"))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 700, "rent", AccountingEngine.ACC_RENT))
        assertTrue(repo.postCash("3", CashKind.EXPENSE, 300, "taxi", AccountingEngine.ACC_TRANSPORT))
        val balances = repo.accountingEngine.getAccounts().associate { it.id to it.balance }
        val totals = OyoChart.rollup(balances)
        assertEquals(10000L - 1000L, totals.getValue("G11"))
        assertEquals(700L, totals.getValue("521"))
        assertEquals(1000L, totals.getValue("G52"))
        assertEquals(1000L, totals.getValue("G5"))
        assertEquals(10000L, totals.getValue("G1"))
        assertEquals(10000L, totals.getValue("G3"))
    }

    @Test fun expenseCategoryReceivesThePostingAndUnknownFallsBackTo502() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 5000, "capital"))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 250, "electricity", AccountingEngine.ACC_UTILITIES))
        assertTrue(repo.postCash("3", CashKind.EXPENSE, 150, "other", "G52"))
        assertTrue(repo.postCash("4", CashKind.EXPENSE, 50, "unknown", "999"))
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(250L, accounts.getValue(AccountingEngine.ACC_UTILITIES).balance)
        assertEquals(200L, accounts.getValue(AccountingEngine.ACC_EXPENSES).balance)
        assertEquals(-450L, repo.accountingEngine.financialReport().netProfit)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun groupsAndAssetCodesAreNeverAcceptedAsExpenseCategories() {
        assertNull(OyoChart.expenseAccount("G52"))
        assertNull(OyoChart.expenseAccount("101"))
        assertNull(OyoChart.expenseAccount("502"))
        assertNull(OyoChart.expenseAccount(null))
        assertEquals(AccountingEngine.ACC_RENT, OyoChart.expenseAccount(" 521 "))
    }

    @Test fun withdrawalUsesDrawingsAndKeepsCapitalWhole() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 1000, "capital"))
        assertTrue(repo.postCash("2", CashKind.OWNER_WITHDRAWAL, 400, "owner"))
        val accounts = repo.accountingEngine.getAccounts().associateBy { it.id }
        assertEquals(1000L, accounts.getValue(AccountingEngine.ACC_CAPITAL).balance)
        assertEquals(-400L, accounts.getValue(AccountingEngine.ACC_DRAWINGS).balance)
        val report = repo.accountingEngine.financialReport()
        assertEquals(Account.AccountType.EQUITY, accounts.getValue(AccountingEngine.ACC_DRAWINGS).type)
        assertEquals(600L, report.capital)
        assertEquals(600L, report.equityIncludingProfit)
    }
}
