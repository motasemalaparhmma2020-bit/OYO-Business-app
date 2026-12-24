package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class FinancialReportsTest {
    @Test fun emptyReportBalances() {
        val report = BusinessRepository().accountingEngine.financialReport()
        assertTrue(report.trialBalanced)
        assertTrue(report.positionBalanced)
        assertEquals(0L, report.totalDebit)
        assertEquals(0L, report.netProfit)
    }

    @Test fun purchaseSaleExpenseAndTransferReconcile() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.CAPITAL_DEPOSIT, 10000, "capital"))
        assertTrue(repo.addProduct(Product("p", "product", "", 200, 300, 0.0, "general", "piece")))
        assertTrue(repo.addContact(Contact("s", "supplier", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.processPurchase("s", "supplier", listOf(InvoiceItem("p", "product", 10.0, 200, 2000)), 0))
        assertTrue(repo.processSale(null, null, listOf(InvoiceItem("p", "product", 4.0, 300, 1200)), 1200, 0))
        assertTrue(repo.postCash("2", CashKind.EXPENSE, 100, "expense"))
        assertTrue(repo.transferFunds("1", FundsAccount.CASH, FundsAccount.WALLET, 1000, "transfer"))
        val report = repo.accountingEngine.financialReport()
        assertEquals(1200L, report.revenue)
        assertEquals(800L, report.costOfSales)
        assertEquals(100L, report.operatingExpenses)
        assertEquals(300L, report.netProfit)
        assertEquals(12300L, report.assets)
        assertEquals(2000L, report.liabilities)
        assertEquals(10300L, report.equityIncludingProfit)
        assertTrue(report.trialBalanced)
        assertTrue(report.positionBalanced)
    }

    @Test fun negativeCapitalAndLossAppearOnCorrectTrialSides() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", CashKind.OTHER_INCOME, 100, "income"))
        assertTrue(repo.postCash("2", CashKind.OWNER_WITHDRAWAL, 100, "withdraw"))
        assertTrue(repo.addContact(Contact("s", "supplier", "", Contact.ContactType.SUPPLIER, 200)))
        val report = repo.accountingEngine.financialReport()
        val capital = report.trialBalance.single { it.account.id == AccountingEngine.ACC_CAPITAL }
        assertEquals(200L, capital.debit)
        assertEquals(0L, capital.credit)
        val drawings = report.trialBalance.single { it.account.id == AccountingEngine.ACC_DRAWINGS }
        assertEquals(100L, drawings.debit)
        assertEquals(0L, drawings.credit)
        assertTrue(report.trialBalanced)
        assertTrue(report.positionBalanced)
    }
}
