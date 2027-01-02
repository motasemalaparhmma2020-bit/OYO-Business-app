package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.receivableAging
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-ADV-01 (B8): money paid before any document becomes an advance, and later documents draw on it. */
class AdvanceTest {
    private fun seed(repo: BusinessRepository) {
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    private fun seeded(): BusinessRepository = BusinessRepository().also(::seed)

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "صنف", quantity, price, (quantity * price).toLong())

    private fun BusinessRepository.account(id: String) =
        accountingEngine.getAccounts().single { it.id == id }.balance

    @Test
    fun customerAdvanceIsUsedByTheNextCreditSale() {
        val repo = seeded()
        // 500 received from a customer who owes nothing: the whole amount is an advance.
        assertTrue(repo.addVoucher(Voucher("9001", Voucher.VoucherType.RECEIPT, "c", "عميل", 500, 0, "")))
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(500L, repo.account(AccountingEngine.ACC_ADVANCE_CUSTOMER))
        assertEquals(500L, repo.fundsBalance(FundsAccount.CASH))

        assertTrue(repo.processSale("c", "عميل", listOf(item(2.0, 150)), 0, 0))   // 300 on credit
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(200L, repo.account(AccountingEngine.ACC_ADVANCE_CUSTOMER))
        assertEquals(0L, repo.account(AccountingEngine.ACC_CUSTOMERS))
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
        // Nothing left to age: the sale was covered by the advance.
        val now = repo.invoices.maxOf { it.timestamp } + 1
        assertTrue(receivableAging(repo.invoices, repo.vouchers, now,
            repo.accountingEngine.getJournalEntries()).isEmpty())
    }

    @Test
    fun supplierAdvanceIsUsedByTheNextCreditPurchase() {
        val repo = seeded()
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 1_000, "رأس المال"))
        assertTrue(repo.addVoucher(Voucher("9002", Voucher.VoucherType.PAYMENT, "s", "مورد", 600, 0, "")))
        assertEquals(600L, repo.account(AccountingEngine.ACC_ADVANCE_SUPPLIER))
        assertEquals(400L, repo.fundsBalance(FundsAccount.CASH))

        assertTrue(repo.processPurchase("s", "مورد", listOf(item(4.0, 100)), 0))   // 400 on credit
        assertEquals(0L, repo.contacts.single { it.id == "s" }.balance)
        assertEquals(200L, repo.account(AccountingEngine.ACC_ADVANCE_SUPPLIER))
        assertEquals(0L, repo.account(AccountingEngine.ACC_SUPPLIERS))
        assertEquals(14.0, repo.products.single().stockQuantity)
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun aVoucherLargerThanTheDebtSplitsBetweenDebtAndAdvance() {
        val repo = seeded()
        assertTrue(repo.processSale("c", "عميل", listOf(item(1.0, 300)), 0, 0))       // owes 300
        assertEquals(300L, repo.contacts.single { it.id == "c" }.balance)
        assertTrue(repo.addVoucher(Voucher("9003", Voucher.VoucherType.RECEIPT, "c", "عميل", 500, 0, "")))
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(0L, repo.account(AccountingEngine.ACC_CUSTOMERS))
        assertEquals(200L, repo.account(AccountingEngine.ACC_ADVANCE_CUSTOMER))
        val entry = repo.accountingEngine.getJournalEntries().single { it.id == "JE-VCH-9003" }
        assertEquals(300L, entry.lines.single { it.accountId == AccountingEngine.ACC_CUSTOMERS }.credit)
        assertEquals(200L, entry.lines.single { it.accountId == AccountingEngine.ACC_ADVANCE_CUSTOMER }.credit)
        assertEquals(500L, entry.lines.single { it.accountId == FundsAccount.CASH.accountId }.debit)
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
    }

    @Test
    fun aPaymentStillCannotExceedTheDrawer() {
        val repo = seeded()
        assertFalse(repo.addVoucher(Voucher("9004", Voucher.VoucherType.PAYMENT, "s", "مورد", 100, 0, "")))
        assertTrue(repo.vouchers.isEmpty())
    }
}
