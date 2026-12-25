package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-STORE-01 (B14 step 1): the encoded book size is observable and a small book is nowhere near the cap. */
class StorageSizeTest {
    @Test fun sizeGrowsWithTheBookAndSmallBooksAreWellUnderTheCap() {
        val repo = BusinessRepository()
        val empty = repo.snapshotSize()
        assertTrue(empty > 0)
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        val afterMaster = repo.snapshotSize()
        assertTrue(afterMaster > empty)
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))
        val afterSale = repo.snapshotSize()
        assertTrue(afterSale > afterMaster)
        assertTrue(afterSale < 3_500_000)
        assertTrue(repo.auditBusiness().none { it.code == "SIZE" })
        assertTrue(repo.auditBusiness().none { it.severity == AuditSeverity.ERROR })
    }
}
