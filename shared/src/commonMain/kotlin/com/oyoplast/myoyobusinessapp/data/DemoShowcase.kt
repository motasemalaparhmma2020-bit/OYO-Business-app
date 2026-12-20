package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.time.Clock

/**
 * Read-only showcase ledger that reproduces the reference design's numbers exactly:
 * sales today 18,450 · cash 7,250 · receivables 9,800 · +12% versus yesterday.
 *
 * It is built on an in-memory store only ([BusinessRepository] with `storage = null`),
 * so seeding never touches a real account, never writes to the device and disappears on reload.
 * Money is in minor units, so 18,450.00 Riyals is 1_845_000.
 */
object DemoShowcase {

    private const val DAY = 86_400_000L

    /** Twelve grocery products so the POS grid is populated like the reference. */
    private val products = listOf(
        Product("dp-01", "أرز بسمتي 5 كجم", "6281001", 380_000, 450_000, 42.0, "مواد غذائية", "كيس",
            imageUrls = listOf("rice")),
        Product("dp-02", "سكر ناعم كرتون", "6281002", 195_000, 240_000, 28.0, "مواد غذائية", "كرتون",
            imageUrls = listOf("fine_sugar")),
        Product("dp-03", "شاي أحمر 400 جم", "6281003", 130_000, 175_000, 36.0, "مشروبات", "علبة",
            imageUrls = listOf("tea")),
        Product("dp-04", "سكر مكعبات كرتون", "6281004", 240_000, 300_000, 54.0, "مواد غذائية", "كرتون",
            imageUrls = listOf("sugar_cubes")),
        Product("dp-05", "سكر أبيض كرتون", "6281005", 540_000, 680_000, 12.0, "مواد غذائية", "كرتون",
            imageUrls = listOf("sugar")),
        Product("dp-06", "عسل جبلي 1 كجم", "6281006", 520_000, 647_300, 6.0, "مواد غذائية", "علبة",
            imageUrls = listOf("brown_sugar")),
        Product("dp-07", "دقيق فاخر كرتون", "6281007", 780_000, 1_000_000, 9.0, "مواد غذائية", "كرتون",
            imageUrls = listOf("flour")),
        Product("dp-08", "حليب مجفف", "6281008", 70_000, 90_000, 88.0, "ألبان", "علبة",
            imageUrls = listOf("milk")),
        Product("dp-09", "زيت طهي 1.8 لتر", "6281009", 95_000, 115_000, 40.0, "مواد غذائية", "علبة",
            imageUrls = listOf("oil")),
        Product("dp-10", "دقيق أبيض كيس", "6281010", 40_000, 60_000, 120.0, "مواد غذائية", "كيس",
            imageUrls = listOf("flour")),
        Product("dp-11", "منظفات منزلية", "6281011", 170_000, 220_000, 26.0, "منظفات", "علبة",
            imageUrls = listOf("oil")),
        Product("dp-12", "شاي أخضر 200 جم", "6281012", 290_000, 380_000, 18.0, "مشروبات", "علبة",
            imageUrls = listOf("tea")),
    )

    private fun line(productId: String, quantity: Double): InvoiceItem? {
        val p = products.firstOrNull { it.id == productId } ?: return null
        val total = (p.sellPrice * quantity).toLong()
        return InvoiceItem(p.id, p.name, quantity, p.sellPrice, total)
    }

    /**
     * Builds the showcase ledger. Returns null if any step is rejected by the engine,
     * so callers can fall back to the normal empty ledger instead of showing partial numbers.
     */
    fun build(nowMillis: Long = Clock.System.now().toEpochMilliseconds()): BusinessRepository? {
        var clock = nowMillis - DAY
        val repository = BusinessRepository(storage = null, nowMillis = { clock })

        for (product in products) {
            if (!repository.addProduct(product)) return null
        }

        val customer = Contact(
            id = "dc-01",
            name = "أحمد الحداد",
            phone = "777123456",
            type = Contact.ContactType.CUSTOMER,
            balance = 0L,
        )
        if (!repository.addContact(customer)) return null

        // ---- Yesterday: 16,473.00 in cash sales, fully withdrawn so it does not inflate cash ----
        val yesterdayItems = listOfNotNull(line("dp-06", 1.0), line("dp-07", 1.0))
        if (!repository.processSale(null, "عميل نقدي", yesterdayItems, 1_647_300, 0, BusinessRepository.FundsAccount.CASH)) return null
        if (!repository.postFunds("demo-withdraw", BusinessRepository.FundsAccount.CASH,
                BusinessRepository.CashKind.OWNER_WITHDRAWAL, 1_647_300, "مسحوبات المالك")) return null

        // ---- Today ----
        clock = nowMillis

        // Cash sale 8,650.00 → the money that stays in the till.
        val cashItems = listOfNotNull(line("dp-01", 1.0), line("dp-02", 1.0), line("dp-03", 1.0))
        if (!repository.processSale(null, "عميل نقدي", cashItems, 865_000, 0, BusinessRepository.FundsAccount.CASH)) return null

        // Credit sale 9,800.00 → the customer receivable.
        val creditItems = listOfNotNull(line("dp-04", 1.0), line("dp-05", 1.0))
        if (!repository.processSale(customer.id, customer.name, creditItems, 0, 0, BusinessRepository.FundsAccount.CASH)) return null

        // Expense 1,400.00 → cash lands on exactly 7,250.00.
        if (!repository.postFunds("demo-expense", BusinessRepository.FundsAccount.CASH,
                BusinessRepository.CashKind.EXPENSE, 140_000, "مصروف تشغيلي")) return null

        clock = nowMillis
        return repository
    }
}
