package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.Cheque
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.Contact
import kotlin.test.*

/** OYO-BANK-01 (B11): cheques move money only when cleared, and reconcile the statement. */
class BankChequeTest {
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
        assertTrue(repo.postFunds("cap", FundsAccount.BANK, CashKind.CAPITAL_DEPOSIT, 1_000_000, "رأس المال بالبنك"))
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 2.0, 300, 600)), 0, 0))
    }

    private fun cheque(id: String, incoming: Boolean, party: String, amount: Long, number: String) =
        Cheque(id, incoming, party, null, amount, number, 0L, FundsAccount.BANK.accountId, 1L)

    @Test
    fun chequeMovesMoneyOnlyWhenCleared() {
        val repo = BusinessRepository()
        book(repo)
        assertEquals(1_000_000L, repo.fundsBalance(FundsAccount.BANK))

        assertTrue(repo.registerCheque(cheque("k1", true, "c", 300, "1001")))
        assertEquals(1_000_000L, repo.fundsBalance(FundsAccount.BANK))     // registered, not yet money
        assertTrue(repo.clearCheque("k1"))
        assertEquals(1_300_000L, repo.fundsBalance(FundsAccount.BANK))
        assertEquals(300L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(1, repo.cheques.count { !it.open })
        assertFalse(repo.clearCheque("k1"))
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun outgoingChequeCreditsTheBankAndReturnedChequeLeavesNoTrace() {
        val repo = BusinessRepository()
        book(repo)
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "صنف", 1.0, 100, 100)), 0))
        assertTrue(repo.registerCheque(cheque("k2", false, "s", 100, "2002")))
        assertTrue(repo.clearCheque("k2"))
        assertEquals(999_900L, repo.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, repo.contacts.single { it.id == "s" }.balance)

        assertTrue(repo.registerCheque(cheque("k3", true, "c", 300, "1003")))
        val before = repo.exportBusinessBackup()
        assertTrue(repo.returnCheque("k3", "رصيد غير كافٍ"))
        assertFalse(repo.clearCheque("k3"))
        assertEquals(999_900L, repo.fundsBalance(FundsAccount.BANK))      // no cash moved
        assertTrue(repo.cheques.single { it.id == "k3" }.returnedAt != null)
        assertTrue(repo.exportBusinessBackup() != before)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun openChequesExplainTheGapToTheStatement() {
        val repo = BusinessRepository()
        book(repo)
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "صنف", 1.0, 100, 100)), 0))
        assertTrue(repo.registerCheque(cheque("k4", false, "s", 100, "3004")))       // issued, not cleared
        assertTrue(repo.registerCheque(cheque("k5", true, "c", 300, "3005")))        // deposited, not cleared

        val check = repo.reconcileBank(FundsAccount.BANK.accountId, 1_000_100L)!!
        assertEquals(1_000_000L, check.bookBalance)
        assertEquals(100L, check.pendingOutgoing)
        assertEquals(300L, check.pendingIncoming)
        assertEquals(-200L, check.explainedByCheques)
        assertTrue(check.balanced)
        assertNull(repo.reconcileBank(FundsAccount.CASH.accountId, 1L))
    }

    @Test
    fun chequesSurviveReloadAndValidateTheirParty() {
        val store = Store()
        val repo = BusinessRepository(store)
        book(repo)
        assertFalse(repo.registerCheque(cheque("k6", true, "s", 100, "4006")))     // supplier cannot pay a customer cheque
        assertFalse(repo.registerCheque(cheque("k7", true, "c", 0, "4007")))
        assertTrue(repo.registerCheque(cheque("k8", true, "c", 300, "4008")))
        assertTrue(repo.clearCheque("k8"))

        val reopened = BusinessRepository(store)
        assertEquals("4008", reopened.cheques.single().number)
        assertFalse(reopened.cheques.single().open)
        assertEquals(1_300_000L, reopened.fundsBalance(FundsAccount.BANK))
        assertTrue(reopened.accountingEngine.financialReport().positionBalanced)
    }
}
