package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.*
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
    @Test fun invoiceAndVoucherPaymentsUseSelectedAccount() {
        val store = Store()
        val repo = BusinessRepository(store)
        assertTrue(repo.postFunds("1", FundsAccount.WALLET, CashKind.CAPITAL_DEPOSIT, 1000, "opening"))
        assertTrue(repo.addProduct(Product("p", "product", "", 100, 200, 0.0, "general", "piece")))
        assertTrue(repo.addContact(Contact("s", "supplier", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.addContact(Contact("c", "customer", "", Contact.ContactType.CUSTOMER, 0)))
        val purchase = listOf(InvoiceItem("p", "product", 10.0, 100, 1000))
        assertFalse(repo.processPurchase("s", "supplier", purchase, 1, FundsAccount.BANK))
        assertTrue(repo.processPurchase("s", "supplier", purchase, 400, FundsAccount.WALLET))
        assertTrue(repo.processSale("c", "customer", listOf(InvoiceItem("p", "product", 2.0, 200, 400)), 100, 0, FundsAccount.BANK))
        val payment = Voucher("10000", Voucher.VoucherType.PAYMENT, "s", "supplier", 200, 0, "payment")
        assertFalse(repo.addVoucher(payment, FundsAccount.BANK))
        assertTrue(repo.addVoucher(payment, FundsAccount.WALLET))
        assertTrue(repo.addVoucher(Voucher("10001", Voucher.VoucherType.RECEIPT, "c", "customer", 300, 0, "receipt"), FundsAccount.BANK))
        val restored = BusinessRepository(store)
        assertEquals(400L, restored.fundsBalance(FundsAccount.WALLET))
        assertEquals(400L, restored.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, restored.cashBalance)
        assertEquals(400L, restored.contacts.single { it.id == "s" }.balance)
        assertEquals(0L, restored.contacts.single { it.id == "c" }.balance)
        assertEquals(200L, restored.accountingEngine.calculateNetProfit())
    }
}
