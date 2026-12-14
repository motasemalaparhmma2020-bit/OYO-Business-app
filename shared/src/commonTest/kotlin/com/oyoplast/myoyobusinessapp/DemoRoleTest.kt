package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class DemoRoleTest {
    @Test fun cashierCanSellButCannotChangeStockOrClose() {
        val repo = BusinessRepository(nowMillis = { 1000L })
        val product = Product("p", "product", "", 100, 200, 5.0, "general", "piece")
        assertTrue(repo.addProduct(product))
        val before = repo.exportBusinessBackup()
        repo.selectDemoRole(DemoRole.CASHIER)
        assertFalse(repo.editProduct("p", "changed", "", 300, "general"))
        assertFalse(repo.adjustStockCount("1", "p", 5.0, 4.0, "count"))
        assertFalse(repo.closeFinancialPeriod(1000))
        assertFalse(repo.restoreBusinessBackupIntoEmpty(before))
        assertFails { repo.exportBusinessBackup() }
        assertTrue(repo.processSale(null, null, listOf(InvoiceItem("p", "product", 1.0, 200, 200)), 200, 0))
        assertEquals(4.0, repo.products.single().stockQuantity)
        assertFalse(repo.returnInvoice(repo.invoices.single().id))
    }

    @Test fun observerCannotMutateAndOwnerSelectionIsExplicitDemo() {
        val repo = BusinessRepository()
        val before = repo.exportBusinessBackup()
        repo.selectDemoRole(DemoRole.OBSERVER)
        assertFalse(repo.addWarehouse("A", "warehouse"))
        assertFalse(repo.postCash("1", BusinessRepository.CashKind.CAPITAL_DEPOSIT, 100, "capital"))
        assertFalse(repo.addContact(Contact("c", "customer", "", Contact.ContactType.CUSTOMER, 0)))
        repo.selectDemoRole(DemoRole.OWNER)
        assertEquals(before, repo.exportBusinessBackup())
        assertTrue(repo.postCash("1", BusinessRepository.CashKind.CAPITAL_DEPOSIT, 100, "capital"))
    }

    @Test fun receiptAndPaymentPermissionsAreDistinct() {
        assertTrue(DemoRole.CASHIER.allows(BusinessAction.RECEIPT))
        assertFalse(DemoRole.CASHIER.allows(BusinessAction.PAYMENT))
        assertTrue(DemoRole.STOCKKEEPER.allows(BusinessAction.STOCK_TRANSFER))
        assertFalse(DemoRole.STOCKKEEPER.allows(BusinessAction.FUNDS_TRANSFER))
        assertTrue(DemoRole.ACCOUNTANT.allows(BusinessAction.PAYMENT))
        assertFalse(DemoRole.ACCOUNTANT.allows(BusinessAction.CLOSE))
    }
}
