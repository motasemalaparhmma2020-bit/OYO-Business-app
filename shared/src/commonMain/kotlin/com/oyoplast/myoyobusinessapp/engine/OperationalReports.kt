package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.*

/**
 * OYO-REPORT-02 (B7): operational reports over an inclusive range.
 *
 * Everything here is derived from documents and the journal: sales are net of sale returns, and
 * expenses come from a replay of the range so a closed period keeps its own numbers. Nothing is
 * stored, so a report can never disagree with the ledger it is read from.
 */
data class ItemSales(val productId: String, val name: String, val quantity: Double, val revenue: Money)
data class PartyTotal(val contactId: String, val name: String, val total: Money, val count: Int)
data class ExpenseLine(val accountId: String, val name: String, val amount: Money)
data class StockAlerts(val belowMinimum: List<Product>, val idle: List<Product>)

private const val IDLE_DAYS = 60L
private const val IDLE_MILLIS = IDLE_DAYS * 86_400_000L

fun salesByItem(invoices: List<Invoice>, fromMillis: Long, throughMillis: Long): List<ItemSales> {
    val quantity = LinkedHashMap<String, Double>()
    val revenue = LinkedHashMap<String, Long>()
    val names = HashMap<String, String>()
    for (invoice in invoices) {
        if (invoice.timestamp !in fromMillis..throughMillis) continue
        if (invoice.type != Invoice.InvoiceType.SALE && invoice.type != Invoice.InvoiceType.SALE_RETURN) continue
        if (invoice.status != Invoice.InvoiceStatus.COMPLETED) continue
        val sign = if (invoice.type == Invoice.InvoiceType.SALE) 1 else -1
        for (item in invoice.items) {
            quantity[item.productId] = (quantity[item.productId] ?: 0.0) + sign * item.quantity
            revenue[item.productId] = checkedAdd(revenue[item.productId] ?: 0L,
                if (sign > 0) item.total else checkedSubtract(0L, item.total))
            if (item.productName.isNotBlank() && item.productId !in names) names[item.productId] = item.productName
        }
    }
    return quantity.keys.map { id -> ItemSales(id, names[id] ?: id, quantity.getValue(id), revenue.getValue(id)) }
        .filter { kotlin.math.abs(it.quantity) > 0.0001 || it.revenue != 0L }
        .sortedByDescending { it.revenue }
}

private fun partyTotals(invoices: List<Invoice>, fromMillis: Long, throughMillis: Long,
                        primary: Invoice.InvoiceType, mirrored: Invoice.InvoiceType): List<PartyTotal> {
    val totals = LinkedHashMap<String, Long>()
    val counts = HashMap<String, Int>()
    val names = HashMap<String, String>()
    for (invoice in invoices) {
        if (invoice.timestamp !in fromMillis..throughMillis) continue
        if (invoice.status != Invoice.InvoiceStatus.COMPLETED) continue
        if (invoice.type != primary && invoice.type != mirrored) continue
        val key = invoice.contactId ?: continue
        val sign = if (invoice.type == primary) 1 else -1
        totals[key] = checkedAdd(totals[key] ?: 0L,
            if (sign > 0) invoice.totalAmount else checkedSubtract(0L, invoice.totalAmount))
        counts[key] = (counts[key] ?: 0) + 1
        if (!invoice.contactName.isNullOrBlank() && key !in names) names[key] = invoice.contactName
    }
    return totals.keys.map { PartyTotal(it, names[it] ?: it, totals.getValue(it), counts[it] ?: 0) }
        .filter { it.total != 0L }
        .sortedByDescending { it.total }
}

fun salesByCustomer(invoices: List<Invoice>, fromMillis: Long, throughMillis: Long): List<PartyTotal> =
    partyTotals(invoices, fromMillis, throughMillis, Invoice.InvoiceType.SALE, Invoice.InvoiceType.SALE_RETURN)

fun purchasesBySupplier(invoices: List<Invoice>, fromMillis: Long, throughMillis: Long): List<PartyTotal> =
    partyTotals(invoices, fromMillis, throughMillis, Invoice.InvoiceType.PURCHASE, Invoice.InvoiceType.PURCHASE_RETURN)

/** Operating expenses by account for the range, excluding cost of sales and closing transfers. */
fun LedgerReadView.expensesByAccount(fromMillis: Long, throughMillis: Long): List<ExpenseLine> {
    val replay = AccountingEngine()
    val entries = getJournalEntries().filter {
        it.timestamp in fromMillis..throughMillis && !it.id.startsWith("CLOSE-")
    }
    require(entries.isEmpty() || replay.postEntries(entries)) { "Invalid expense range" }
    val accounts = replay.getAccounts()
    val expense = accounts.filter { it.type == Account.AccountType.EXPENSE && it.id != AccountingEngine.ACC_PURCHASES }
        .map { it.id to it.name }.toMap()
    val totals = LinkedHashMap<String, Long>()
    for (entry in entries) for (line in entry.lines) {
        if (line.accountId !in expense) continue
        totals[line.accountId] = checkedAdd(totals[line.accountId] ?: 0L,
            checkedSubtract(line.debit, line.credit))
    }
    return totals.filter { it.value != 0L }
        .map { ExpenseLine(it.key, expense.getValue(it.key), it.value) }
        .sortedByDescending { it.amount }
}

/** Items under their minimum level, and items holding stock that has not sold for 60 days. */
fun stockAlerts(products: List<Product>, invoices: List<Invoice>, asOfMillis: Long): StockAlerts {
    val lastSale = HashMap<String, Long>()
    for (invoice in invoices) {
        if (invoice.type != Invoice.InvoiceType.SALE || invoice.status != Invoice.InvoiceStatus.COMPLETED) continue
        for (item in invoice.items) {
            val previous = lastSale[item.productId] ?: 0L
            if (invoice.timestamp > previous) lastSale[item.productId] = invoice.timestamp
        }
    }
    val belowMinimum = products.filter { it.minimumStock > 0.0 && it.stockQuantity < it.minimumStock }
        .sortedBy { it.stockQuantity - it.minimumStock }
    val idle = products.filter {
        it.stockQuantity > 0.0001 && (lastSale[it.id] ?: 0L) <= asOfMillis - IDLE_MILLIS
    }.sortedByDescending { it.inventoryValue }
    return StockAlerts(belowMinimum, idle)
}

/** OYO-COST-02 (B13): revenue, cost and margin for each cost centre, from its own documents. */
data class CostCenterResult(val id: String, val name: String, val revenue: Money, val cost: Money) {
    val margin: Money get() = revenue - cost
}

fun costCenterResults(invoices: List<Invoice>, centers: List<CostCenter>): List<CostCenterResult> {
    val revenue = HashMap<String, Long>()
    val cost = HashMap<String, Long>()
    for (invoice in invoices) {
        val key = invoice.costCenterId ?: continue
        if (invoice.status != Invoice.InvoiceStatus.COMPLETED) continue
        when (invoice.type) {
            Invoice.InvoiceType.SALE -> {
                revenue[key] = (revenue[key] ?: 0L) + invoice.totalAmount
                cost[key] = (cost[key] ?: 0L) + invoice.items.fold(0L) { s, it -> s + (it.postedCost ?: 0L) }
            }
            Invoice.InvoiceType.SALE_RETURN -> {
                revenue[key] = (revenue[key] ?: 0L) - invoice.totalAmount
                cost[key] = (cost[key] ?: 0L) - invoice.items.fold(0L) { s, it -> s + (it.postedCost ?: 0L) }
            }
            Invoice.InvoiceType.PURCHASE -> cost[key] = (cost[key] ?: 0L) + invoice.totalAmount
            Invoice.InvoiceType.PURCHASE_RETURN -> cost[key] = (cost[key] ?: 0L) - invoice.totalAmount
        }
    }
    return centers.map { c -> CostCenterResult(c.id, c.name, revenue[c.id] ?: 0L, cost[c.id] ?: 0L) }
}

/** OYO-AUDIT-01 (B15 step 1): the most recent posted movements, newest first. */
data class ActivityLine(val timestamp: Long, val entryId: String, val description: String, val amount: Money, val actor: String = "")

fun LedgerReadView.recentActivity(limit: Int = 50, actorOf: (String) -> String = { "" }): List<ActivityLine> {
    if (limit <= 0) return emptyList()
    return getJournalEntries().asReversed().take(limit).map { entry ->
        val amount = entry.lines.fold(0L) { sum, line -> sum + line.debit }
        ActivityLine(entry.timestamp, entry.id, entry.description, amount, actorOf(entry.id))
    }
}
