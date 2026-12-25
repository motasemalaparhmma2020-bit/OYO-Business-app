package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.costCenterResults
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-COST-01/02 (B13): cost centres are registered, documents carry them, results are derived. */
class CostCenterTest {
    private class Store : BusinessStore {
        var data: String? = null
        override fun load(): String? = data
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (data != expected) return false
            data = next
            return true
        }
    }

    private fun seeded(store: BusinessStore = Store()): BusinessRepository = BusinessRepository(store).apply {
        assertTrue(addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
    }

    @Test fun documentsCarryTheCostCentreAndResultsFollowIt() {
        val store = Store()
        val repo = seeded(store)
        assertTrue(repo.addCostCenter("قسم التوصيل"))
        assertTrue(repo.addCostCenter("القسم العام"))
        assertFalse(repo.addCostCenter("قسم التوصيل"))
        assertFalse(repo.addCostCenter("  "))
        val delivery = repo.costCenters.first()
        assertEquals("CC1", delivery.id)

        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 2.0, 300, 600)), 600, 0, costCenterId = "CC1"))
        assertTrue(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0))
        assertFalse(repo.processSale("c", "عميل", listOf(InvoiceItem("p", "صنف", 1.0, 300, 300)), 0, 0, costCenterId = "CC9"))

        val results = costCenterResults(repo.invoices, repo.costCenters)
        val first = results.single { it.id == "CC1" }
        assertEquals(600L, first.revenue)
        assertEquals(200L, first.cost)
        assertEquals(400L, first.margin)
        assertEquals(0L, results.single { it.id == "CC2" }.revenue)

        val reopened = BusinessRepository(store)
        assertEquals(listOf("قسم التوصيل", "القسم العام"), reopened.costCenters.map { it.name })
        assertEquals("CC1", reopened.invoices.first { it.type == Invoice.InvoiceType.SALE && it.paidAmount == 600L }.costCenterId)
        assertTrue(store.data!!.startsWith("15:OYO-BUSINESS-20"))
    }
}
