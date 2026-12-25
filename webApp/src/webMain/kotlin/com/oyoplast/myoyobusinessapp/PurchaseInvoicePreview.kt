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
            InvoiceItem("p1", "شاي", 10.0, 50_000L, 500_000L),
            InvoiceItem("p2", "سكر", 4.0, 20_000L, 80_000L)
        )
    }
    fun fmt(minor: Long): String = minor.toFormattedMoney().substringBefore(" ")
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
        discount = "0", tax = "15", otherCosts = "0", paid = "0",
        net = preview?.total?.let { fmt(it) } ?: "—",
        remaining = preview?.total?.let { fmt(it) } ?: "—",
        canSave = lines.isNotEmpty(), error = null
    )
    PurchaseInvoiceScreen(ui = ui, onChange = {}, onAction = {}, onLineClick = {})
}
