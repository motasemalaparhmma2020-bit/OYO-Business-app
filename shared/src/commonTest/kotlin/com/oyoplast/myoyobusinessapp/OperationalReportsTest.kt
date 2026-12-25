package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.engine.expensesByAccount
import com.oyoplast.myoyobusinessapp.engine.purchasesBySupplier
import com.oyoplast.myoyobusinessapp.engine.salesByCustomer
import com.oyoplast.myoyobusinessapp.engine.salesByItem
import com.oyoplast.myoyobusinessapp.engine.stockAlerts
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-REPORT-02 (B7): operational reports derived from documents and the journal. */
class OperationalReportsTest {
    private fun seed(repo: BusinessRepository) {
        assertTrue(repo.addProduct(Product("p", "صنف", "1", 100, 300, 10.0, "عام", "قطعة")))
        assertTrue(repo.addProduct(Product("q", "صنف ب", "2", 50, 90, 2.0, "عام", "قطعة")))
        assertTrue(repo.addContact(Contact("c", "عميل", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("c2", "عميل ثان", "", Contact.ContactType.CUSTOMER, 0)))
        assertTrue(repo.addContact(Contact("s", "مورد", "", Contact.ContactType.SUPPLIER, 0)))
    }

    private fun item(id: String, name: String, quantity: Double, price: Long) =
        InvoiceItem(id, name, quantity, price, (quantity * price).toLong())

    @Test
    fun salesReportsNetReturnsOutOfItemsAndCustomers() {
        val repo = BusinessRepository().also(::seed)
        assertTrue(repo.processSale("c", "عميل", listOf(item("p", "صنف", 2.0, 300)), 0, 0))
        assertTrue(repo.processSale("c2", "عميل ثان", listOf(item("q", "صنف ب", 1.0, 90)), 0, 0))
        val first = repo.invoices.first { it.contactId == "c" && it.type == Invoice.InvoiceType.SALE }.id
        assertTrue(repo.returnInvoicePart("1", first, mapOf("p" to 1.0)))

        val items = salesByItem(repo.invoices, 0L, Long.MAX_VALUE / 2)
        val p = items.single { it.productId == "p" }
        assertEquals(1.0, p.quantity)
        assertEquals(300L, p.revenue)
        assertEquals(90L, items.single { it.productId == "q" }.revenue)

        val customers = salesByCustomer(repo.invoices, 0L, Long.MAX_VALUE / 2)
        assertEquals(300L, customers.single { it.contactId == "c" }.total)
        assertEquals(2, customers.single { it.contactId == "c" }.count)
        assertEquals(90L, customers.single { it.contactId == "c2" }.total)
        assertEquals(390L, items.sumOf { it.revenue })
    }

    @Test
    fun purchasesAndExpensesAreReadFromTheRange() {
        val repo = BusinessRepository().also(::seed)
        assertTrue(repo.postCash("cap", CashKind.CAPITAL_DEPOSIT, 1_000, "رأس المال"))
        assertTrue(repo.processPurchase("s", "مورد", listOf(item("p", "صنف", 4.0, 100)), 0))
        assertTrue(repo.postCash("e1", CashKind.EXPENSE, 120, "كهرباء"))
        assertTrue(repo.postCash("e2", CashKind.EXPENSE, 80, "نقل"))

        val suppliers = purchasesBySupplier(repo.invoices, 0L, Long.MAX_VALUE / 2)
        assertEquals(400L, suppliers.single { it.contactId == "s" }.total)

        val expenses = repo.accountingEngine.expensesByAccount(0L, Long.MAX_VALUE / 2)
        assertEquals(200L, expenses.sumOf { it.amount })

        // A window far past every posting must report nothing.
        val later = 90_000_000_000_000L
        assertTrue(repo.accountingEngine.expensesByAccount(later, later + 1).isEmpty())
    }

    @Test
    fun stockAlertsFindShortAndIdleItems() {
        var now = 1_000_000_000L
        val repo = BusinessRepository { now }.also(::seed)
        // صنف ب تحت الحد الأدنى (2 == 2) لا يُعد ناقصًا؛ نضيف صنفًا حده 5 ومخزونه 1.
        assertTrue(repo.addProduct(Product("r", "صنف ناقص", "3", 100, 200, 1.0, "عام", "قطعة", minimumStock = 5.0)))
        now += 70L * 86_400_000L
        assertTrue(repo.processSale("c", "عميل", listOf(item("p", "صنف", 1.0, 300)), 300, 0))

        val alerts = stockAlerts(repo.products, repo.invoices, now)
        assertEquals(listOf("r"), alerts.belowMinimum.map { it.id })
        // صنف ب لم يُبع إطلاقًا ولم يتحرك منذ أكثر من 60 يومًا، أما صنف فبيع اليوم.
        assertEquals(setOf("q", "r"), alerts.idle.map { it.id }.toSet())
    }
}
