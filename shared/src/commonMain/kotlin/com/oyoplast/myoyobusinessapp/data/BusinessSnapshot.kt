package com.oyoplast.myoyobusinessapp.data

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
    val fxInvoices: List<InvoiceFx> = emptyList()
)

/** Versioned length-prefixed text. Long values never pass through JS Number.
 * No delimiter ambiguity with Arabic, newlines or arbitrary product names.
 * Unknown schema or malformed data fails closed; no destructive reset.
 */
internal object BusinessSnapshotCodec {
    fun encode(state: BusinessSnapshot): String = Writer().apply {
        put(if(state.fxInvoices.isNotEmpty()) "OYO-BUSINESS-6" else if(state.currencyCash.movements.isNotEmpty()) "OYO-BUSINESS-5" else if(state.fx==CurrencyCatalog()) "OYO-BUSINESS-3" else "OYO-BUSINESS-4")
        list(state.products) { p ->
            put(p.id); put(p.name); put(p.barcode); put(p.buyPrice); put(p.sellPrice)
            put(p.stockQuantity); put(p.category); put(p.unit); put(p.inventoryValue)
        }
        list(state.contacts) { c ->
            put(c.id); put(c.name); put(c.phone); put(c.type.name); put(c.balance)
        }
        list(state.invoices) { i ->
            put(i.id); put(i.type.name); nullable(i.contactId); nullable(i.contactName)
            list(i.items) { item ->
                put(item.productId); put(item.productName); put(item.quantity); put(item.unitPrice); put(item.total); nullable(item.postedCost?.toString())
            }
            put(i.totalAmount); put(i.paidAmount); put(i.discount); put(i.timestamp); put(i.status.name)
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
        if(state.fxInvoices.isNotEmpty()||state.fx!=CurrencyCatalog() || state.currencyCash.movements.isNotEmpty()) put(CurrencyCatalogCodec.encode(state.fx))
        if(state.fxInvoices.isNotEmpty()||state.currencyCash.movements.isNotEmpty()) put(CurrencyCashCodec.encode(state.currencyCash))
        if(state.fxInvoices.isNotEmpty())list(state.fxInvoices){t->put(t.id);put(t.code);put(t.rate);put(t.discount);put(t.paid);list(t.lines){l->put(l.productId);put(l.unitPrice);put(l.total)}}
    }.finish()

    fun decode(text: String): BusinessSnapshot = Reader(text).run {
        val version = get()
        require(version in listOf("OYO-BUSINESS-1", "OYO-BUSINESS-2", "OYO-BUSINESS-3", "OYO-BUSINESS-4", "OYO-BUSINESS-5","OYO-BUSINESS-6")) { "Unsupported business snapshot schema" }
        val products = list { Product(get(), get(), get(), long(), long(), double(), get(), get(), long()) }
        val contacts = list { Contact(get(), get(), get(), Contact.ContactType.valueOf(get()), long()) }
        val invoices = list {
            val id = get(); val type = Invoice.InvoiceType.valueOf(get())
            val contactId = nullable(); val contactName = nullable()
            val items = list { InvoiceItem(get(), get(), double(), long(), long(),
                if (version != "OYO-BUSINESS-1") nullable()?.toLong() else null) }
            Invoice(id, type, contactId, contactName, items, long(), long(), long(), long(), Invoice.InvoiceStatus.valueOf(get()))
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
        val warehouses = if (version in listOf("OYO-BUSINESS-3","OYO-BUSINESS-4","OYO-BUSINESS-5","OYO-BUSINESS-6")) list { Warehouse(get(), get()) } else emptyList()
        val transfers = if (version in listOf("OYO-BUSINESS-3","OYO-BUSINESS-4","OYO-BUSINESS-5","OYO-BUSINESS-6")) list { StockTransfer(get(), get(), get(), get(), long(), long(), get()) } else emptyList()
        val fx=if(version in listOf("OYO-BUSINESS-4","OYO-BUSINESS-5","OYO-BUSINESS-6")) CurrencyCatalogCodec.decode(get()) else CurrencyCatalog()
        val currencyCash=if(version in listOf("OYO-BUSINESS-5","OYO-BUSINESS-6")) CurrencyCashCodec.decode(get()) else CurrencyCashBook()
        val fxInvoices=if(version=="OYO-BUSINESS-6")list{
            val id=get();val code=get();val rate=long();val discount=long();val paid=long()
            InvoiceFx(id,code,rate,list{NativeInvoiceLine(get(),long(),long())},discount,paid)
        }else emptyList()
        require(done()) { "Trailing snapshot data" }
        BusinessSnapshot(products, contacts, invoices, vouchers, journal, closedThrough, warehouses, transfers, fx,currencyCash,fxInvoices)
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

