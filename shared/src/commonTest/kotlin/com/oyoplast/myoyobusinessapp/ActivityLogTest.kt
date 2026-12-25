package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.recentActivity
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.test.*

/** OYO-AUDIT-01 (B15 step 1): the activity log lists posted movements newest first, bounded by the limit. */
class ActivityLogTest {
    @Test fun recentActivityIsNewestFirstAndBounded() {
        val repo = BusinessRepository()
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 300, 0))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))

        val all = repo.accountingEngine.recentActivity(50)
        assertEquals(repo.accountingEngine.getJournalEntries().size, all.size)
        assertEquals(repo.accountingEngine.getJournalEntries().last().id, all.first().entryId)
        assertTrue(all.any { it.amount == 300L })
        assertTrue(all.any { it.description.startsWith("فاتورة بيع") || it.description.contains("فاتورة") })
        assertEquals(all.map { it.timestamp }.sortedDescending(), all.map { it.timestamp })
        assertEquals(2, repo.accountingEngine.recentActivity(2).size)
        assertTrue(repo.accountingEngine.recentActivity(0).isEmpty())
    }
}
