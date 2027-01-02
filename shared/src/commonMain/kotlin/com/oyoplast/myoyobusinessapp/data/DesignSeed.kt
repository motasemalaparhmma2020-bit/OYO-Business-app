package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product

/**
 * One-time design-parity seed: the catalogue, categories and opening figures shown in the
 * reference design. Written through the normal repository transactions so the ledger stays honest.
 * Remove this object and its call in MainAppScreen to go back to an empty book.
 */
object DesignSeed {

    val products = listOf(
        Product("sg-01", "زيت نباتي", "6291001", 80_000, 100_000, 42.0, "بقالة", "1 لتر", imageUrls = listOf("oil")),
        Product("sg-02", "أرز هندي", "6291002", 120_000, 150_000, 33.0, "بقالة", "5 كجم", imageUrls = listOf("rice")),
        Product("sg-03", "سكر أبيض", "6291003", 40_000, 50_000, 120.0, "بقالة", "1 كجم", imageUrls = listOf("sugar")),
        Product("sg-04", "حليب", "6291004", 55_000, 70_000, 49.0, "مشروبات", "1 لتر", imageUrls = listOf("milk")),
        Product("sg-05", "دقيق", "6291005", 35_000, 45_000, 64.0, "بقالة", "1 كجم", imageUrls = listOf("flour")),
        Product("sg-06", "شاي", "6291006", 60_000, 80_000, 36.0, "مشروبات", "200 جم", imageUrls = listOf("tea")),
        Product("sg-07", "سكر بني", "6291007", 50_000, 65_000, 45.0, "بقالة", "1 كجم", imageUrls = listOf("brown_sugar")),
        Product("sg-08", "سكر ناعم", "6291008", 42_000, 55_000, 86.0, "بقالة", "1 كجم", imageUrls = listOf("fine_sugar")),
        Product("sg-09", "سكر مكعبات", "6291009", 30_000, 40_000, 63.0, "بقالة", "500 جم", imageUrls = listOf("sugar_cubes")),
    )

    /** Yesterday 01:00 in Yemen time, inside the "same elapsed slice" window the home hero compares. */
    private fun yesterdayAt(nowMillis: Long): Long {
        val day = 86_400_000L
        val offset = 10_800_000L
        val todayStart = ((nowMillis + offset) / day) * day - offset
        return todayStart - day + 3_600_000L
    }

    private fun line(id: String, quantity: Double): InvoiceItem? {
        val p = products.firstOrNull { it.id == id } ?: return null
        return InvoiceItem(p.id, p.name, quantity, p.sellPrice, (p.sellPrice * quantity).toLong())
    }

    fun seed(repository: BusinessRepository, nowMillis: Long): Boolean {
        if (repository.products.isNotEmpty()) return false
        for (product in products) if (!repository.addProduct(product)) return false

        // Yesterday's sales 16,473 (backdated) then withdrawn, so today's comparison reads +12%.
        val yesterdayItems = listOfNotNull(line("sg-02", 7.0), line("sg-01", 2.0), line("sg-06", 2.0),
            line("sg-04", 2.0), line("sg-08", 1.0), line("sg-09", 1.0)) // 16,450
        val yesterdayTotal = yesterdayItems.sumOf { it.total }
        if (yesterdayTotal <= 0L) return false
        if (!repository.processSale(null, "عميل نقدي", yesterdayItems, yesterdayTotal, 0,
                BusinessRepository.FundsAccount.CASH, atMillis = yesterdayAt(nowMillis))) return false
        if (!repository.postFunds("seed-withdraw", BusinessRepository.FundsAccount.CASH,
                BusinessRepository.CashKind.OWNER_WITHDRAWAL, yesterdayTotal, "مسحوبات المالك")) return false

        val customer = Contact(id = "sg-c1", name = "أحمد الحداد", phone = "777123456",
            type = Contact.ContactType.CUSTOMER, balance = 0L)
        if (!repository.addContact(customer)) return false

        // Cash sale 8,650: زيت×2 + أرز×2 + حليب + شاي×2 + سكر ناعم + سكر مكعبات×2
        val cashItems = listOfNotNull(line("sg-01", 2.0), line("sg-02", 2.0), line("sg-04", 1.0),
            line("sg-06", 2.0), line("sg-08", 1.0), line("sg-09", 2.0))
        if (!repository.processSale(null, "عميل نقدي", cashItems, 865_000, 0, BusinessRepository.FundsAccount.CASH)) return false

        // Credit sale 9,800: أرز×2 + زيت×3 + شاي×2 + سكر ناعم×4 → ذمم مدينة
        val creditItems = listOfNotNull(line("sg-02", 2.0), line("sg-01", 3.0), line("sg-06", 2.0), line("sg-08", 4.0))
        if (!repository.processSale(customer.id, customer.name, creditItems, 0, 0, BusinessRepository.FundsAccount.CASH)) return false

        // Operating expense 1,400 → cash on hand lands on 7,250
        if (!repository.postFunds("seed-expense", BusinessRepository.FundsAccount.CASH,
                BusinessRepository.CashKind.EXPENSE, 140_000, "مصروف تشغيلي")) return false
        // The reference inventory is a fixed demo catalogue. Reconcile post-sale quantities to it.
        val referenceStock = mapOf(
            "sg-01" to 35.0, "sg-02" to 22.0, "sg-03" to 120.0, "sg-04" to 48.0,
            "sg-05" to 64.0, "sg-06" to 30.0, "sg-07" to 45.0, "sg-08" to 80.0, "sg-09" to 60.0,
        )
        repository.products.forEach { product ->
            val counted = referenceStock[product.id] ?: return@forEach
            if (product.stockQuantity != counted && !repository.adjustStockCount(
                    "design-${product.id}", product.id, product.stockQuantity, counted, "مطابقة بيانات التصميم")) return false
        }

        return true
    }
}
