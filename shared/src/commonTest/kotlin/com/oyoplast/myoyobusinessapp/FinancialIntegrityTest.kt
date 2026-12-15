package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.engine.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class FinancialIntegrityTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load() = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (expected != data) return false
            data = next
            return true
        }
    }

    @Test fun savingsRemainTransfersAcrossAdenMonthBoundaryAndRestore() {
        var now = 1767225600000L - 10800000L - 1
        val repo = PersonalRepository(Store()) { now }
        assertTrue(repo.post("1", PersonalKind.INCOME, 100000, "راتب"))
        assertTrue(repo.addGoal("2", "دراسة", 50000))
        assertTrue(repo.transfer("3", "MAIN", "GOAL-2", 25000))
        now++
        assertTrue(repo.setBudget("2026-01", "طعام", 10000))
        assertTrue(repo.post("4", PersonalKind.EXPENSE, 10000, "", category = "طعام"))
        assertTrue(repo.transfer("5", "GOAL-2", "MAIN", 5000))
        assertFalse(repo.transfer("5", "GOAL-2", "MAIN", 5000))
        assertFalse(repo.transfer("6", "GOAL-2", "MAIN", 20001))
        val copy = PersonalRepository(Store()) { now }
        assertTrue(copy.restoreEmpty(repo.exportBackup()))
        assertEquals(70000L, copy.walletBalance("MAIN"))
        assertEquals(20000L, copy.walletBalance("GOAL-2"))
        assertEquals(PersonalTotals(90000, 100000, 10000), copy.totals)
        assertEquals(100000L, copy.monthAmount("2025-12", PersonalKind.INCOME))
        assertEquals(0L, copy.monthAmount("2026-01", PersonalKind.INCOME))
        assertEquals(10000L, copy.monthAmount("2026-01", PersonalKind.EXPENSE, "طعام"))
        assertEquals(1, copy.alerts().size)
    }

    @Test fun goalCannotClaimUnrelatedWalletDuringRestore() {
        val repo = PersonalRepository()
        assertTrue(repo.addWallet("normal", "محفظة"))
        assertTrue(repo.addGoal("2", "دراسة", 50000))
        val altered = repo.exportBackup().replace("5:500006:GOAL-2", "5:500006:normal")
        assertNotEquals(repo.exportBackup(), altered)
        val store = Store()
        assertFalse(PersonalRepository(store).restoreEmpty(altered))
        assertNull(store.data)
    }

    @Test fun rejectSignedBudgetMonthAndDueDay() {
        val repo = PersonalRepository()
        assertFalse(repo.setBudget("2026-+1", "طعام", 500))
        assertFalse(repo.addDebt("d", "محمد", "", true, 500, "2026-01-+1", "", 0, false))
        assertTrue(repo.budgets.isEmpty() && repo.debts.isEmpty())
    }

    private fun source(): BusinessSnapshot {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "صنف", "123", 6_000_000, 10_000_000, 1.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "محمد", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.processSale("c", "محمد", listOf(InvoiceItem("p", "صنف", 1.0, 10_000_000, 10_000_000)), 0, 0))
        assertTrue(repo.addVoucher(Voucher("v", Voucher.VoucherType.RECEIPT, "c", "محمد", 2_500_000, 0, ""), BusinessRepository.FundsAccount.WALLET))
        return BusinessSnapshotCodec.decode(repo.exportBusinessBackup())
    }

    @Test fun rejectInconsistentVouchersBeforeWriting() {
        val state = source()
        val v = state.vouchers.single()
        val store = Store()
        val repo = BusinessRepository(store)
        for (bad in listOf(v.copy(amount = 2_500_100), v.copy(timestamp = 0), v.copy(contactId = "missing"),
            v.copy(type = Voucher.VoucherType.PAYMENT), v.copy(id = "other"))) {
            assertFalse(repo.restoreBusinessBackupIntoEmpty(BusinessSnapshotCodec.encode(state.copy(vouchers = listOf(bad)))))
            assertNull(store.data)
            assertTrue(repo.vouchers.isEmpty())
        }
        assertFalse(repo.restoreBusinessBackupIntoEmpty(BusinessSnapshotCodec.encode(state.copy(vouchers = emptyList()))))
        assertNull(store.data)
    }

    @Test fun receiptReducesDebtWithoutIncreasingProfitOnRestore() {
        val payload = BusinessSnapshotCodec.encode(source())
        val store = Store()
        val repo = BusinessRepository(store)
        repo.selectDemoRole(DemoRole.CASHIER)
        assertFalse(repo.restoreBusinessBackupIntoEmpty(payload))
        assertNull(store.data)
        repo.selectDemoRole(DemoRole.OWNER)
        assertTrue(repo.restoreBusinessBackupIntoEmpty(payload))
        val copy = BusinessRepository(store)
        assertEquals(7_500_000L, copy.contacts.single().balance)
        assertEquals(2_500_000L, copy.fundsBalance(BusinessRepository.FundsAccount.WALLET))
        assertEquals(4_000_000L, copy.accountingEngine.financialReport().netProfit)
        assertTrue(copy.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test fun supplierPaymentSurvivesRestoreAndStaleWriterCannotDuplicateIt() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", BusinessRepository.CashKind.CAPITAL_DEPOSIT, 10_000_000, "رأس المال"))
        assertTrue(repo.addProduct(Product("p", "صنف", "123", 10_000_000, 12_000_000, 0.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
        assertTrue(repo.processPurchase("s", "مورد", listOf(InvoiceItem("p", "صنف", 1.0, 10_000_000, 10_000_000)), 0))
        val payment = Voucher("pay", Voucher.VoucherType.PAYMENT, "s", "مورد", 2_500_000, 0, "")
        assertTrue(repo.addVoucher(payment))
        val store = Store()
        val stale = BusinessRepository(store)
        assertTrue(BusinessRepository(store).restoreBusinessBackupIntoEmpty(repo.exportBusinessBackup()))
        assertFalse(stale.restoreBusinessBackupIntoEmpty(repo.exportBusinessBackup()))
        val restored = BusinessRepository(store)
        assertFalse(restored.addVoucher(payment))
        assertEquals(7_500_000L, restored.contacts.single().balance)
        assertEquals(7_500_000L, restored.fundsBalance(BusinessRepository.FundsAccount.CASH))
        assertEquals(0L, restored.accountingEngine.financialReport().netProfit)
    }
}
