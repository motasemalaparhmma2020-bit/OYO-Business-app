package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/**
 * OYO-ALLOC-01 (B5b): receipts and payments are allocated to the oldest open document — derived
 * from the documents themselves, never stored — so returning a settled invoice refunds the till
 * that actually received the money instead of being refused as ambiguous.
 */
class SettlementReturnTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    private fun seed(repo: BusinessRepository) {
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
    }

    private fun seeded(): BusinessRepository = BusinessRepository().also(::seed)

    private fun item(quantity: Double, price: Long) =
        InvoiceItem("p", "صنف", quantity, price, (quantity * price).toLong())

    private fun creditSale(repo: BusinessRepository, quantity: Double, price: Long): String {
        assertTrue(repo.processSale("c", "عميل", listOf(item(quantity, price)), 0, 0))
        return repo.invoices.last { it.type == Invoice.InvoiceType.SALE }.id
    }

    private fun BusinessRepository.entry(id: String) =
        accountingEngine.getJournalEntries().single { it.id == id }

    private fun debit(entry: JournalEntry, account: String) =
        entry.lines.filter { it.accountId == account }.sumOf { it.debit }

    private fun credit(entry: JournalEntry, account: String) =
        entry.lines.filter { it.accountId == account }.sumOf { it.credit }

    private fun BusinessRepository.balanceOf(id: String) =
        accountingEngine.getAccounts().single { it.id == id }.balance

    @Test
    fun settledCreditSaleRefundsTheTillThatReceivedTheMoney() {
        val repo = seeded()
        val id = creditSale(repo, 2.0, 300)
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 600, 0, ""),
            FundsAccount.BANK))
        assertEquals(600L, repo.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)

        assertTrue(repo.returnInvoice(id))

        val returned = repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(600L, returned.totalAmount)
        assertEquals(600L, returned.paidAmount)                       // refunded, not credited
        assertEquals(0L, repo.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        val entry = repo.entry("JE-RET-" + id)
        assertEquals(600L, credit(entry, FundsAccount.BANK.accountId))
        assertEquals(600L, debit(entry, AccountingEngine.ACC_SALES))
        assertTrue(entry.lines.none { it.accountId == AccountingEngine.ACC_CUSTOMERS })
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(1000L, repo.products.single().inventoryValue)
        assertEquals(0L, repo.accountingEngine.calculateNetProfit())
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun receiptInAnotherTillRefundsThatSameTill() {
        val repo = seeded()
        val id = creditSale(repo, 1.0, 300)
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 300, 0, ""),
            FundsAccount.WALLET))

        assertTrue(repo.returnInvoice(id))

        assertEquals(0L, repo.fundsBalance(FundsAccount.WALLET))
        assertEquals(0L, repo.fundsBalance(FundsAccount.CASH))
        val entry = repo.entry("JE-RET-" + id)
        assertEquals(300L, credit(entry, FundsAccount.WALLET.accountId))
        assertEquals(300L, repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }.paidAmount)
    }

    @Test
    fun receiptSettlesTheOldestDocumentAndTheNewerReturnStaysCredit() {
        val repo = seeded()
        val older = creditSale(repo, 1.0, 300)
        val newer = creditSale(repo, 1.0, 200)
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 300, 0, "")))
        assertEquals(200L, repo.contacts.single { it.id == "c" }.balance)

        // The receipt belongs to the older document, so this return can only reduce the debt.
        assertTrue(repo.returnInvoice(newer))
        val credit = repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(200L, credit.totalAmount)
        assertEquals(0L, credit.paidAmount)
        assertEquals(300L, repo.fundsBalance(FundsAccount.CASH))
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)

        // The settled document refunds the receipt.
        assertTrue(repo.returnInvoice(older))
        assertEquals(300L, repo.invoices.last { it.id == "RET-" + older }.paidAmount)
        assertEquals(0L, repo.fundsBalance(FundsAccount.CASH))
        assertEquals(0L, repo.balanceOf(AccountingEngine.ACC_CUSTOMERS))
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
    }

    @Test
    fun partialReturnsOfASettledInvoiceRefundOnlyTheMoneyHeld() {
        val repo = seeded()
        val id = creditSale(repo, 4.0, 300)
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 600, 0, "")))
        assertEquals(600L, repo.contacts.single { it.id == "c" }.balance)

        assertTrue(repo.returnInvoicePart("1", id, mapOf("p" to 2.0)))
        val first = repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(600L, first.totalAmount)
        assertEquals(300L, first.paidAmount)                          // half of the money held
        assertEquals(300L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(300L, repo.fundsBalance(FundsAccount.CASH))

        assertTrue(repo.returnInvoicePart("2", id, mapOf("p" to 2.0)))
        val second = repo.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }
        assertEquals(300L, second.paidAmount)
        assertEquals(0L, repo.contacts.single { it.id == "c" }.balance)
        assertEquals(0L, repo.fundsBalance(FundsAccount.CASH))
        assertEquals(10.0, repo.products.single().stockQuantity)
        assertEquals(1000L, repo.products.single().inventoryValue)
        assertTrue(repo.isFullyReturned(id))
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
    }

    @Test
    fun purchaseReturnRefundsThePaymentThatSettledIt() {
        val repo = BusinessRepository().also {
            assertTrue(it.addProduct(Product("p", "صنف", "1", 200, 300, 0.0, "عام", "قطعة")))
            assertTrue(it.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
            assertTrue(it.postFunds("a", FundsAccount.BANK, BusinessRepository.CashKind.CAPITAL_DEPOSIT,
                1_000, "رصيد افتتاحي بالبنك"))
        }
        assertTrue(repo.processPurchase("s", "مورد", listOf(item(2.0, 200)), 0))
        val id = repo.invoices.last { it.type == Invoice.InvoiceType.PURCHASE }.id
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.PAYMENT, "s", "مورد", 400, 0, ""),
            FundsAccount.BANK))
        assertEquals(0L, repo.contacts.single { it.id == "s" }.balance)
        assertEquals(600L, repo.fundsBalance(FundsAccount.BANK))

        assertTrue(repo.returnInvoice(id))

        val returned = repo.invoices.last { it.type == Invoice.InvoiceType.PURCHASE_RETURN }
        assertEquals(400L, returned.totalAmount)
        assertEquals(400L, returned.paidAmount)                       // cash back to the payer
        assertEquals(0L, returned.discount)
        assertEquals(1_000L, repo.fundsBalance(FundsAccount.BANK))
        assertEquals(0.0, repo.products.single().stockQuantity)
        assertEquals(0L, repo.products.single().inventoryValue)
        assertEquals(0L, repo.balanceOf(AccountingEngine.ACC_SUPPLIERS))
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }

    @Test
    fun allocationIsDerivedFromDocumentsAfterARestore() {
        val store = Store()
        val repo = BusinessRepository(store).also(::seed)
        val id = creditSale(repo, 1.0, 300)
        assertTrue(repo.addVoucher(Voucher("10000", Voucher.VoucherType.RECEIPT, "c", "عميل", 300, 0, ""),
            FundsAccount.BANK))

        val restored = BusinessRepository(store)
        assertEquals(repo.exportBusinessBackup(), restored.exportBusinessBackup())
        assertTrue(restored.returnInvoice(id))
        assertEquals(300L, restored.invoices.last { it.type == Invoice.InvoiceType.SALE_RETURN }.paidAmount)
        assertEquals(0L, restored.fundsBalance(FundsAccount.BANK))
        assertEquals(0L, restored.contacts.single { it.id == "c" }.balance)
    }

    @Test
    fun anUntraceableReceiptIsNeverPromisedAsRefund() {
        val invoices = listOf(Invoice("A", Invoice.InvoiceType.SALE, "c", "عميل", emptyList(), 300, 0, 0, 10L,
            Invoice.InvoiceStatus.COMPLETED))
        val receipt = Voucher("v1", Voucher.VoucherType.RECEIPT, "c", "عميل", 300, 20L, "")
        // No journal entry means no identifiable till: allocation stays empty rather than guessing.
        val allocated = com.oyoplast.myoyobusinessapp.engine.SettlementAllocation
            .byInvoice(invoices, listOf(receipt), sale = true, fundsOf = { _ -> null })
        assertTrue(allocated.isEmpty())
        val traced = com.oyoplast.myoyobusinessapp.engine.SettlementAllocation
            .byInvoice(invoices, listOf(receipt), sale = true, fundsOf = { FundsAccount.CASH.accountId })
        assertEquals(listOf(300L), traced.getValue("A").map { it.amount })
        assertEquals(FundsAccount.CASH.accountId, traced.getValue("A").single().fundsAccountId)
    }
}
