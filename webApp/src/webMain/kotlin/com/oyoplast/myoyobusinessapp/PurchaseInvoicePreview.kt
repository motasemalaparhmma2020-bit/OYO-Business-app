package com.oyoplast.myoyobusinessapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.screens.PurchaseInvoiceScreen
import com.oyoplast.myoyobusinessapp.ui.screens.PurchaseLine
import com.oyoplast.myoyobusinessapp.ui.screens.PurchaseUi
import com.oyoplast.myoyobusinessapp.ui.theme.OyoTheme

/** OYO-PREVIEW-01: sample data for static screenshots only. Totals come from previewPurchaseTotals. */
@Composable
fun PurchaseInvoicePreview() {
    val repository = remember {
        val store = object : BusinessStore {
            private var value: String? = null
            override fun load(): String? = value
            override fun compareAndSet(expected: String?, next: String): Boolean {
                if (value != expected) return false
                value = next
                return true
            }
        }
        BusinessRepository(store).apply {
            setTax(1500, false)
            addProduct(Product("p1", "شاي", "1", 40_000, 50_000, 0.0, "عام", "كرتون"))
            addProduct(Product("p2", "سكر", "2", 15_000, 20_000, 0.0, "عام", "كيس"))
        }
    }
    val items = remember {
        listOf(
            InvoiceItem("p1", "شاي", 10.0, 500_000L, 5_000_000L),
            InvoiceItem("p2", "سكر", 4.0, 200_000L, 800_000L)
        )
    }
    fun fmt(minor: Long): String {
        val text = minor.toFormattedMoney().substringBefore(" ")
        val whole = text.substringBefore(".")
        val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
        return if (text.contains(".")) grouped + "." + text.substringAfter(".") else grouped
    }
    val preview = repository.previewPurchaseTotals(items)
    val lines = items.mapIndexed { index, item ->
        PurchaseLine(
            id = "l$index",
            name = item.productName,
            qty = if (item.quantity % 1.0 == 0.0) item.quantity.toLong().toString() else item.quantity.toString(),
            price = fmt(item.unitPrice),
            total = fmt(item.total)
        )
    }
    val ui = PurchaseUi(
        credit = false, isReturn = false,
        warehouse = "المخزن الرئيسي", currency = "ريال يمني", rate = null,
        supplier = "صدام الضيفي للطباعة", date = "2026-12-26", number = "252", notes = "لون واحد جهتين ذهبي",
        itemQuery = "", lines = lines,
        discount = "0", tax = "15", otherCosts = "0",
        paid = preview?.total?.let { fmt(it) } ?: "—",
        net = preview?.total?.let { fmt(it) } ?: "—",
        remaining = "0",
        canSave = lines.isNotEmpty(), error = null,
        taxAmount = preview?.tax?.let { fmt(it) } ?: "0",
        discountEnabled = false, otherCostsEnabled = false
    )
    OyoTheme { PurchaseInvoiceScreen(ui = ui, onChange = {}, onAction = {}, onLineClick = {}) }
}
