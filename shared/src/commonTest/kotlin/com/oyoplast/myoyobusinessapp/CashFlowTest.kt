package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.cashAt
import com.oyoplast.myoyobusinessapp.engine.cashFlow
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-REPORT-01 (B7): direct cash flow, classified by what the money was for. */
class CashFlowTest {
    private fun seed(repo: BusinessRepository) {
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    private fun seeded(): BusinessRepository = BusinessRepository().also(::seed)

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "صنف", quantity, price, (quantity * price).toLong())

    @Test
    fun operatingAndFinancingAddUpToTheChangeInCash() {
        val repo = seeded()
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 1_000, "رأس المال"))
        assertTrue(repo.processPurchase("s", "مورد", listOf(item(5.0, 100)), 0))
        assertTrue(repo.addVoucher(Voucher("1", Voucher.VoucherType.PAYMENT, "s", "مورد", 500, 0, "")))
        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 300)), 600, 0))
        assertTrue(repo.postCash("exp", CashKind.EXPENSE, 100, "كهرباء"))
        assertTrue(repo.postCash("drw", CashKind.OWNER_WITHDRAWAL, 200, "مسحوبات"))

        val flow = repo.accountingEngine.cashFlow(0L, Long.MAX_VALUE / 2)

        assertEquals(0L, flow.operating)        // 600 collected - 500 supplier - 100 expense
        assertEquals(0L, flow.investing)        // no fixed assets yet
        assertEquals(800L, flow.financing)      // 1000 capital - 200 drawings
        assertEquals(800L, flow.net)
        assertEquals(800L, repo.fundsBalance(FundsAccount.CASH))
        val opening = repo.accountingEngine.cashAt(0L, before = true)
        val closing = repo.accountingEngine.cashAt(Long.MAX_VALUE / 2)
        assertEquals(0L, opening)
        assertEquals(opening + flow.net, closing)
    }

    @Test
    fun creditSaleIsCashOnlyWhenItIsCollected() {
        val repo = seeded()
        assertTrue(repo.processSale("c", "عميل", listOf(item(1.0, 300)), 0, 0))
        val atSale = repo.accountingEngine.cashFlow(0L, Long.MAX_VALUE / 2)
        assertEquals(0L, atSale.operating)                 // invoice on credit moves no cash
        assertEquals(0L, atSale.net)

        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 200, 0, ""),
            FundsAccount.WALLET))

        val afterReceipt = repo.accountingEngine.cashFlow(0L, Long.MAX_VALUE / 2)
        assertEquals(200L, afterReceipt.operating)
        assertEquals(200L, repo.accountingEngine.cashAt(Long.MAX_VALUE / 2))
        assertEquals(200L, repo.fundsBalance(FundsAccount.WALLET))
    }

    @Test
    fun aClosedPeriodKeepsItsOwnCashFlow() {
        var now = 1_000L
        val repo = BusinessRepository { now }.also(::seed)
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 500, "رأس المال"))
        val firstEnd = now
        now = 2_000L
        assertTrue(repo.processSale("c", "عميل", listOf(item(1.0, 300)), 300, 0))

        val first = repo.accountingEngine.cashFlow(0L, firstEnd)
        val second = repo.accountingEngine.cashFlow(firstEnd + 1, now)

        assertEquals(500L, first.financing)
        assertEquals(0L, first.operating)
        assertEquals(300L, second.operating)
        assertEquals(0L, second.financing)
        assertEquals(repo.accountingEngine.cashAt(firstEnd), 500L)
        assertEquals(repo.accountingEngine.cashAt(now), 800L)
    }
}
