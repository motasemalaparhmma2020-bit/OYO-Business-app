package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.engine.ChartAccount
import com.oyoplast.myoyobusinessapp.model.*

internal data class BusinessSnapshot(
    val products: List<Product>,
    val contacts: List<Contact>,
    val invoices: List<Invoice>,
    val vouchers: List<Voucher>,
    val journal: List<JournalEntry>,
    val closedThrough: Long = -1L,
    val warehouses: List<Warehouse> = emptyList(),
    val stockTransfers: List<StockTransfer> = emptyList(),
    val fx: CurrencyCatalog = CurrencyCatalog(),
    val currencyCash: CurrencyCashBook = CurrencyCashBook(),
    val fxInvoices: List<InvoiceFx> = emptyList(),
    val storeOrders: List<StoreOrder> = emptyList(),
    val accounts: List<ChartAccount> = emptyList(),
    val taxRateBp: Long = 0L,
    val taxInclusive: Boolean = false
)

/** Versioned length-prefixed text. Long values never pass through JS Number.
 * No delimiter ambiguity with Arabic, newlines or arbitrary product names.
 * Unknown schema or malformed data fails closed; no destructive reset.
 */
internal object BusinessSnapshotCodec {
    fun encode(state: BusinessSnapshot): String = Writer().apply {
        put("OYO-BUSINESS-12")
        list(state.products) { p ->
            put(p.id); put(p.name); put(p.barcode); put(p.buyPrice); put(p.sellPrice)
            put(p.stockQuantity); put(p.category); put(p.unit); put(p.inventoryValue)
            put(p.description); list(p.imageUrls) { put(it) }
            put(p.packageUnit); put(p.unitsPerPackage.toLong())
            put(p.cartonUnit); put(p.unitsPerCarton.toLong())
            put(p.wholesalePrice); put(p.semiWholesalePrice)
            put(p.minimumStock); put(if (p.published) 1L else 0L)
            nullable(p.expiryDate?.toString())
        }
        list(state.contacts) { c ->
            put(c.id); put(c.name); put(c.phone); put(c.type.name); put(c.balance)
        }
        list(state.invoices) { i ->
            put(i.id); put(i.type.name); nullable(i.contactId); nullable(i.contactName)
            list(i.items) { item ->
                put(item.productId); put(item.productName); put(item.quantity); put(item.unitPrice); put(item.total); nullable(item.postedCost?.toString())
            }
            put(i.totalAmount); put(i.paidAmount); put(i.discount); put(i.timestamp); put(i.status.name); put(i.taxAmount); put(i.notes); nullable(i.dueDate?.toString())
        }
        list(state.vouchers) { v ->
            put(v.id); put(v.type.name); nullable(v.contactId); nullable(v.contactName)
            put(v.amount); put(v.timestamp); put(v.notes)
        }
        list(state.journal) { e ->
            put(e.id); put(e.timestamp); put(e.description)
            list(e.lines) { l -> put(l.accountId); put(l.accountName); put(l.debit); put(l.credit) }
        }
        put(state.closedThrough)
        list(state.warehouses) { w -> put(w.id); put(w.name) }
        list(state.stockTransfers) { t -> put(t.id); put(t.productId); put(t.fromId); put(t.toId); put(t.quantityMilli); put(t.timestamp); put(t.reason) }
        put(CurrencyCatalogCodec.encode(state.fx))
        put(CurrencyCashCodec.encode(state.currencyCash))
        list(state.fxInvoices){t->put(t.id);put(t.code);put(t.rate);put(t.discount);put(t.paid);list(t.lines){l->put(l.productId);put(l.unitPrice);put(l.total)}}
        list(state.storeOrders) { order ->
            put(order.id); put(order.customerName); put(order.customerPhone)
            list(order.lines) { line ->
                put(line.productId); put(line.productName); put(line.quantity.toLong())
                put(line.unitPrice); put(line.total)
            }
            put(order.totalAmount); put(order.timestamp); put(order.note); put(order.status.name)
            nullable(order.invoiceId)
        }
        list(state.accounts) { a ->
            put(a.code); put(a.name); put(a.type.name); put(a.parent.orEmpty()); put(if (a.postable) 1L else 0L)
        }
        put(state.taxRateBp); put(if (state.taxInclusive) 1L else 0L)
    }.finish()

    fun decode(text: String): BusinessSnapshot = Reader(text).run {
        val version = get()
        require(version in listOf("OYO-BUSINESS-1", "OYO-BUSINESS-2", "OYO-BUSINESS-3", "OYO-BUSINESS-4", "OYO-BUSINESS-5","OYO-BUSINESS-6","OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) { "Unsupported business snapshot schema" }
        val products = list {
            val base = Product(get(), get(), get(), long(), long(), double(), get(), get(), long())
            if (version in listOf("OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) base.copy(
                description = get(),
                imageUrls = list { get() },
                packageUnit = get(),
                unitsPerPackage = long().toInt(),
                cartonUnit = get(),
                unitsPerCarton = long().toInt(),
                wholesalePrice = long(),
                semiWholesalePrice = long(),
                minimumStock = double(),
                published = long() == 1L,
                expiryDate = if (version in listOf("OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) nullable()?.toLong() else null
            ) else base
        }
        val contacts = list { Contact(get(), get(), get(), Contact.ContactType.valueOf(get()), long()) }
        val invoices = list {
            val id = get(); val type = Invoice.InvoiceType.valueOf(get())
            val contactId = nullable(); val contactName = nullable()
            val items = list { InvoiceItem(get(), get(), double(), long(), long(),
                if (version != "OYO-BUSINESS-1") nullable()?.toLong() else null) }
            var created = Invoice(id, type, contactId, contactName, items, long(), long(), long(), long(), Invoice.InvoiceStatus.valueOf(get()))
            if (version in listOf("OYO-BUSINESS-11","OYO-BUSINESS-12")) created = created.copy(taxAmount = long())
            if (version == "OYO-BUSINESS-12") { val note = get(); created = created.copy(notes = note, dueDate = nullable()?.toLongOrNull()) }
            created
        }
        val vouchers = list {
            Voucher(get(), Voucher.VoucherType.valueOf(get()), nullable(), nullable(), long(), long(), get())
        }
        val journal = list {
            val id = get(); val timestamp = long(); val description = get()
            JournalEntry(id, timestamp, description, list { JournalLine(get(), get(), long(), long()) })
        }
        val closedThrough = if (version != "OYO-BUSINESS-1") long() else -1L
        require(closedThrough >= -1L)
        val warehouses = if (version in listOf("OYO-BUSINESS-3","OYO-BUSINESS-4","OYO-BUSINESS-5","OYO-BUSINESS-6","OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) list { Warehouse(get(), get()) } else emptyList()
        val transfers = if (version in listOf("OYO-BUSINESS-3","OYO-BUSINESS-4","OYO-BUSINESS-5","OYO-BUSINESS-6","OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) list { StockTransfer(get(), get(), get(), get(), long(), long(), get()) } else emptyList()
        val fx=if(version in listOf("OYO-BUSINESS-4","OYO-BUSINESS-5","OYO-BUSINESS-6","OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) CurrencyCatalogCodec.decode(get()) else CurrencyCatalog()
        val currencyCash=if(version in listOf("OYO-BUSINESS-5","OYO-BUSINESS-6","OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) CurrencyCashCodec.decode(get()) else CurrencyCashBook()
        val fxInvoices=if(version in listOf("OYO-BUSINESS-6","OYO-BUSINESS-7","OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12"))list{
            val id=get();val code=get();val rate=long();val discount=long();val paid=long()
            InvoiceFx(id,code,rate,list{NativeInvoiceLine(get(),long(),long())},discount,paid)
        }else emptyList()
        val storeOrders = if (version in listOf("OYO-BUSINESS-8","OYO-BUSINESS-9","OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) list {
            val id = get(); val customerName = get(); val customerPhone = get()
            val lines = list { StoreOrderLine(get(), get(), long().toInt(), long(), long()) }
            StoreOrder(id, customerName, customerPhone, lines, long(), long(), get(),
                StoreOrder.Status.valueOf(get()), nullable())
        } else emptyList()
        val accounts = if (version in listOf("OYO-BUSINESS-10","OYO-BUSINESS-11","OYO-BUSINESS-12")) list {
            ChartAccount(get(), get(), Account.AccountType.valueOf(get()), get().ifBlank { null }, long() == 1L)
        } else emptyList()
        val taxRate = if (version in listOf("OYO-BUSINESS-11","OYO-BUSINESS-12")) long() else 0L
        val taxIncl = if (version in listOf("OYO-BUSINESS-11","OYO-BUSINESS-12")) long() == 1L else false
        require(done()) { "Trailing snapshot data" }
        BusinessSnapshot(products, contacts, invoices, vouchers, journal, closedThrough, warehouses, transfers, fx,currencyCash,fxInvoices,storeOrders,accounts,taxRate,taxIncl)
    }

    private class Writer {
        private val out = StringBuilder()
        fun put(value: String) { out.append(value.length).append(':').append(value) }
        fun put(value: Long) = put(value.toString())
        fun put(value: Double) = put(value.toString())
        fun nullable(value: String?) { put(if (value == null) "0" else "1"); if (value != null) put(value) }
        fun <T> list(values: List<T>, write: Writer.(T) -> Unit) {
            require(values.size <= 100_000) { "Snapshot record limit" }
            put(values.size.toString())
            values.forEach { write(it) }
        }
        fun finish(): String = out.toString()
    }

    private class Reader(private val text: String) {
        private var offset = 0
        fun get(): String {
            val colon = text.indexOf(':', offset)
            require(colon >= offset && colon - offset in 1..10) { "Malformed snapshot field" }
            val length = text.substring(offset, colon).toInt()
            require(length >= 0 && length <= text.length - colon - 1) { "Malformed snapshot length" }
            offset = colon + 1
            return text.substring(offset, offset + length).also { offset += length }
        }
        fun long(): Long = get().toLong()
        fun double(): Double = get().toDouble().also { require(it.isFinite()) }
        fun nullable(): String? = when (get()) { "0" -> null; "1" -> get(); else -> error("Invalid nullable field") }
        fun <T> list(read: Reader.() -> T): List<T> {
            val count = get().toInt()
            require(count in 0..100_000 && count <= text.length - offset) { "Invalid snapshot count" }
            return List(count) { read() }
        }
        fun done() = offset == text.length
    }
}


