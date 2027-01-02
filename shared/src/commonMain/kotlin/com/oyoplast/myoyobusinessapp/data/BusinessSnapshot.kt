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
    val taxInclusive: Boolean = false,
    val employees: List<Employee> = emptyList(),
    val payrollRuns: List<PayrollRun> = emptyList(),
    val assets: List<FixedAsset> = emptyList(),
    val cheques: List<Cheque> = emptyList(),
    val branches: List<Branch> = emptyList(),
    val quotes: List<Quote> = emptyList(),
    val costCenters: List<CostCenter> = emptyList(),
    val journalActors: List<ActorMark> = emptyList(),
    val chats: List<ChatSession> = emptyList()
)

/** Versioned length-prefixed text. Long values never pass through JS Number.
 * No delimiter ambiguity with Arabic, newlines or arbitrary product names.
 * Unknown schema or malformed data fails closed; no destructive reset.
 */
internal object BusinessSnapshotCodec {
    private const val CURRENT_SCHEMA = 25
    private const val HEADER = "OYO-BUSINESS-$CURRENT_SCHEMA"

    fun encode(state: BusinessSnapshot): String = Writer().apply {
        put(HEADER)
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
            put(i.cancelReason); nullable(i.cancelledAt?.toString())
            put(i.branchId); nullable(i.costCenterId); put(i.warehouseId)
        }
        list(state.vouchers) { v ->
            put(v.id); put(v.type.name); nullable(v.contactId); nullable(v.contactName)
            put(v.amount); put(v.timestamp); put(v.notes); put(v.branchId); nullable(v.costCenterId)
        }
        list(state.journal) { e ->
            put(e.id); put(e.timestamp); put(e.description)
            // OYO-CUR-01 (v24): currency + original amount.
            put(e.currency); put(e.originalAmount)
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
        list(state.employees) { e ->
            put(e.id); put(e.name); put(e.phone); put(e.baseSalary); put(e.allowances); put(e.deductions)
            put(if (e.active) 1L else 0L)
        }
        list(state.payrollRuns) { r ->
            put(r.id); put(r.employeeId); put(r.employeeName); put(r.month); put(r.gross); put(r.deductions)
            put(r.net); put(r.timestamp); put(if (r.paid) 1L else 0L); put(r.paidAt)
        }
        list(state.assets) { a ->
            put(a.id); put(a.name); put(a.cost); put(a.purchaseDate); put(a.lifeMonths.toLong()); put(a.salvage)
            nullable(a.disposedAt?.toString()); put(a.proceeds)
        }
        list(state.cheques) { c ->
            put(c.id); put(if (c.incoming) 1L else 0L); nullable(c.contactId); nullable(c.contactName); put(c.amount)
            put(c.number); put(c.dueDate); put(c.bankAccount); put(c.timestamp)
            nullable(c.clearedAt?.toString()); nullable(c.returnedAt?.toString()); put(c.returnReason)
        }
        list(state.branches) { b -> put(b.id); put(b.name); put(b.accountType); put(if (b.verified) 1L else 0L) }
        list(state.costCenters) { k -> put(k.id); put(k.name) }
        list(state.journalActors) { m -> put(m.entryId); put(m.actor) }
        list(state.chats) { ch ->
            put(ch.id); put(ch.title); put(ch.createdAt); put(ch.updatedAt)
            list(ch.messages) { msg -> put(msg.at); put(if (msg.fromUser) 1L else 0L); put(msg.text) }
        }
        list(state.quotes) { q ->
            put(q.id); put(if (q.purchase) 1L else 0L); nullable(q.contactId); nullable(q.contactName)
            list(q.items) { it -> put(it.productId); put(it.productName); put(it.quantity); put(it.unitPrice); put(it.total) }
            put(q.totalAmount); put(q.notes); put(q.timestamp); put(q.branchId)
            nullable(q.acceptedAt?.toString()); put(q.cancelledReason)
        }
    }.finish()

    /** OYO-STORE-05: opens a stored book, and if the text cannot be read as a whole it drops the
     *  damaged trailing segment instead of refusing to open the book at all. */
    fun open(text: String): Pair<String, BusinessSnapshot> {
        try { return text to decode(text) } catch (e: Exception) {
            // OYO-STORE-07: a segment starts with its length prefix (`13:OYO-SEGMENT-1`). Walking back
            // over the digits alone is not enough: the value before the prefix often ends with a
            // digit too (a number or a chat text), so the cut landed inside the previous value and
            // the book could not be opened at all. Match the whole prefix, not just its digits.
            val prefix = SEGMENT.length.toString() + ":"
            var end = text.lastIndexOf(SEGMENT)
            while (end > 0) {
                if (end >= prefix.length && text.regionMatches(end - prefix.length, prefix, 0, prefix.length)) {
                    val candidate = text.substring(0, end - prefix.length)
                    try { return candidate to decode(candidate) } catch (_: Exception) {}
                }
                end = text.lastIndexOf(SEGMENT, end - 1)
            }
            throw e
        }
    }

    /** OYO-STORE-04: one build wrote v21 with the actor inside each journal row, then the field
     *  moved to a side table. Books saved by that build must still open, so a failed strict read is
     *  retried once with the old row layout; the next write stores them in the current layout. */
    fun decode(text: String): BusinessSnapshot =
        try { decodeCore(text, false) } catch (_: Exception) { decodeCore(text, true) }

    private fun decodeCore(text: String, legacyActor: Boolean): BusinessSnapshot = Reader(text).run {
        val version = get()
        // Schema numbers are sequential, so a field added in schema N reads as `v >= N`.
        val v = version.removePrefix("OYO-BUSINESS-").toIntOrNull()
        require(v != null) { "Unsupported business snapshot schema" }
        require(v in 1..CURRENT_SCHEMA) { "Unsupported business snapshot schema" }
        val products = list {
            val base = Product(get(), get(), get(), long(), long(), double(), get(), get(), long())
            if (v >= 7) base.copy(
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
                expiryDate = if (v >= 9) nullable()?.toLong() else null
            ) else base
        }
        val contacts = list { Contact(get(), get(), get(), Contact.ContactType.valueOf(get()), long()) }
        val invoices = list { invoiceRow(v) }
        val vouchers = list { voucherRow(v) }
        val journal = list { journalRow(legacyActor, v) }
        val closedThrough = if (v > 1) long() else -1L
        require(closedThrough >= -1L)
        val warehouses = if (v >= 3) list { Warehouse(get(), get()) } else emptyList()
        val transfers = if (v >= 3) list { StockTransfer(get(), get(), get(), get(), long(), long(), get()) } else emptyList()
        val fx = if (v >= 4) CurrencyCatalogCodec.decode(get()) else CurrencyCatalog()
        val currencyCash = if (v >= 5) CurrencyCashCodec.decode(get()) else CurrencyCashBook()
        val fxInvoices = if (v >= 6) list {
            val id = get(); val code = get(); val rate = long(); val discount = long(); val paid = long()
            InvoiceFx(id, code, rate, list { NativeInvoiceLine(get(), long(), long()) }, discount, paid)
        } else emptyList()
        val storeOrders = if (v >= 8) list {
            val id = get(); val customerName = get(); val customerPhone = get()
            val lines = list { StoreOrderLine(get(), get(), long().toInt(), long(), long()) }
            StoreOrder(id, customerName, customerPhone, lines, long(), long(), get(),
                StoreOrder.Status.valueOf(get()), nullable())
        } else emptyList()
        val accounts = if (v >= 10) list {
            ChartAccount(get(), get(), Account.AccountType.valueOf(get()), get().ifBlank { null }, long() == 1L)
        } else emptyList()
        val taxRate = if (v >= 11) long() else 0L
        val taxIncl = if (v >= 11) long() == 1L else false
        val employees = if (v >= 14) list {
            Employee(get(), get(), get(), long(), long(), long(), long() == 1L)
        } else emptyList()
        val payrollRuns = if (v >= 14) list {
            PayrollRun(get(), get(), get(), get(), long(), long(), long(), long(), long() == 1L, long())
        } else emptyList()
        val assets = if (v >= 15) list {
            FixedAsset(get(), get(), long(), long(), long().toInt(), long(), nullable()?.toLongOrNull(), long())
        } else emptyList()
        val cheques = if (v >= 16) list {
            Cheque(get(), long() == 1L, nullable(), nullable(), long(), get(), long(), get(), long(),
                nullable()?.toLongOrNull(), nullable()?.toLongOrNull(), get())
        } else emptyList()
        val branches = if (v >= 25) list { Branch(get(), get(), get(), long() == 1L) }
            else if (v >= 18) list { Branch(get(), get()) } else emptyList()
        val costCenters = if (v >= 20) list { CostCenter(get(), get()) } else emptyList()
        val journalActors = if (v >= 21 && !legacyActor) list { ActorMark(get(), get()) } else emptyList()
        val chats = if (v >= 23) list {
            ChatSession(get(), get(), long(), long(), list { ChatMessage(long(), long() == 1L, get()) })
        } else emptyList()
        val quotes = if (v >= 19) list {
            Quote(get(), long() == 1L, nullable(), nullable(),
                list { InvoiceItem(get(), get(), double(), long(), long(), null) },
                long(), get(), long(), get(), nullable()?.toLongOrNull(), get())
        } else emptyList()
        var merged = BusinessSnapshot(products, contacts, invoices, vouchers, journal, closedThrough, warehouses, transfers, fx,currencyCash,fxInvoices,storeOrders,accounts,taxRate,taxIncl,employees,payrollRuns,assets,cheques,branches,quotes,costCenters,journalActors,chats)
        while (more()) merged = applySegment(merged, legacyActor, v)
        require(done()) { "Trailing snapshot data" }
        upgradeCurrency(merged)
    }

    /** OYO-CUR-01: books written before v24 carry no currency on journal rows. Re-derive it from the
     *  currency cash book and the FX invoice terms so old books open and validate without a reset. */
    private fun upgradeCurrency(state: BusinessSnapshot): BusinessSnapshot {
        val cash = state.currencyCash.movements.associateBy { "FXCASH-" + it.id }
        val fx = state.fxInvoices.associateBy { "JE-" + it.id }
        if (state.journal.none { it.currency == "YER" && it.originalAmount == 0L && (cash.containsKey(it.id) || fx.containsKey(it.id)) }) return state
        return state.copy(journal = state.journal.map { e ->
            if (e.currency != "YER" || e.originalAmount != 0L) e
            else {
                val movement = cash[e.id]; val terms = fx[e.id]
                when {
                    movement != null -> e.copy(currency = movement.code, originalAmount = movement.amount)
                    terms != null -> e.copy(currency = terms.code, originalAmount = terms.total)
                    else -> e
                }
            }
        })
    }

    private const val SEGMENT = "OYO-SEGMENT-1"

    /** OYO-STORE-02 (B14 step 2): apply one incremental segment on top of the base book. */
    /** OYO-STORE-06: segments written by the old build carry the actor inside each journal row.
     *  A segment is read strictly first and, if that misreads, the reader rewinds and retries it
     *  with the old row layout. */
    /** OYO-STORE-06: a segment may have been written under any schema the book lived through, and
     *  journal rows may carry the actor of the old layout. Read it strictly, then try every layout. */
    private fun Reader.applySegment(state: BusinessSnapshot, legacyActor: Boolean, version: Int): BusinessSnapshot {
        val start = mark()
        var last: Exception? = null
        val versions = (listOf(version) + (CURRENT_SCHEMA - 1 downTo 1)).distinct()
        for (ver in versions) for (legacy in listOf(false, true)) {
            reset(start)
            try { return applySegmentOnce(state, legacy, ver) } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException("Unknown storage segment")
    }

    private fun Reader.applySegmentOnce(state: BusinessSnapshot, legacyActor: Boolean, version: Int): BusinessSnapshot {
        require(get() == SEGMENT) { "Unknown storage segment" }
        val stock = list { Triple(get(), double(), long()) }
        val balances = list { get() to long() }
        val newInvoices = list { invoiceRow(version) }
        val newVouchers = list { voucherRow(version) }
        val newJournal = list { journalRow(legacyActor, version) }
        val newActors = if (legacyActor) emptyList() else list { ActorMark(get(), get()) }
        val newProducts = if (legacyActor) emptyList() else list { productRow() }
        val newContacts = if (legacyActor) emptyList() else list { contactRow() }
        val products = state.products.map { p ->
            val row = stock.firstOrNull { it.first == p.id }
            if (row == null) p else p.copy(stockQuantity = row.second, inventoryValue = row.third)
        } + newProducts
        val contacts = state.contacts.map { c ->
            val row = balances.firstOrNull { it.first == c.id }
            if (row == null) c else c.copy(balance = row.second)
        } + newContacts
        return state.copy(products = products, contacts = contacts, invoices = state.invoices + newInvoices,
            vouchers = state.vouchers + newVouchers, journal = state.journal + newJournal,
            journalActors = state.journalActors + newActors)
    }

    /** Writes only what changed since the base text: stock, balances, new invoices, vouchers and
     *  journal entries. Returns null when anything else moved (new product, closing, etc.) or when
     *  the result does not decode back to exactly the same state, so the caller falls back to a full write. */
    fun appendSegment(base: String?, prev: BusinessSnapshot, next: BusinessSnapshot): String? {
        if (base.isNullOrEmpty()) return null
        // An upgraded book is rewritten in full once, so the base text always carries the current header.
        if (!base.startsWith("${HEADER.length}:$HEADER")) return null
        // Rows may change in place (stock, balances); only their identity and order must be stable.
        if (next.products.size < prev.products.size || next.products.take(prev.products.size).map { it.id } != prev.products.map { it.id }) return null
        if (next.contacts.size < prev.contacts.size || next.contacts.take(prev.contacts.size).map { it.id } != prev.contacts.map { it.id }) return null
        if (next.invoices.size < prev.invoices.size || next.vouchers.size < prev.vouchers.size || next.journal.size < prev.journal.size) return null
        if (next.invoices.take(prev.invoices.size) != prev.invoices) return null
        if (next.vouchers.take(prev.vouchers.size) != prev.vouchers) return null
        if (next.journal.take(prev.journal.size) != prev.journal) return null
        if (next.journalActors.size < prev.journalActors.size || next.journalActors.take(prev.journalActors.size) != prev.journalActors) return null
        if (prev.copy(products = next.products, contacts = next.contacts, invoices = next.invoices,
                vouchers = next.vouchers, journal = next.journal, journalActors = next.journalActors) != next) return null
        val w = Writer()
        w.put(SEGMENT)
        val stock = next.products.take(prev.products.size).filter { p ->
            val old = prev.products.first { it.id == p.id }
            old.stockQuantity != p.stockQuantity || old.inventoryValue != p.inventoryValue
        }
        w.list(stock) { p -> put(p.id); put(p.stockQuantity); put(p.inventoryValue) }
        val balances = next.contacts.take(prev.contacts.size).filter { c -> prev.contacts.first { it.id == c.id }.balance != c.balance }
        w.list(balances) { c -> put(c.id); put(c.balance) }
        w.list(next.invoices.drop(prev.invoices.size)) { invoiceRow(it) }
        w.list(next.vouchers.drop(prev.vouchers.size)) { voucherRow(it) }
        w.list(next.journal.drop(prev.journal.size)) { journalRow(it) }
        w.list(next.journalActors.drop(prev.journalActors.size)) { m -> put(m.entryId); put(m.actor) }
        w.list(next.products.drop(prev.products.size)) { productRow(it) }
        w.list(next.contacts.drop(prev.contacts.size)) { contactRow(it) }
        val candidate = base + w.finish()
        return if (runCatching { decode(candidate) }.getOrNull() == next) candidate else null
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
        fun productRow(p: Product) {
            put(p.id); put(p.name); put(p.barcode); put(p.buyPrice); put(p.sellPrice)
            put(p.stockQuantity); put(p.category); put(p.unit); put(p.inventoryValue)
            put(p.description); list(p.imageUrls) { put(it) }
            put(p.packageUnit); put(p.unitsPerPackage.toLong())
            put(p.cartonUnit); put(p.unitsPerCarton.toLong())
            put(p.wholesalePrice); put(p.semiWholesalePrice)
            put(p.minimumStock); put(if (p.published) 1L else 0L)
            nullable(p.expiryDate?.toString())
        }
        fun contactRow(c: Contact) {
            put(c.id); put(c.name); put(c.phone); put(c.type.name); put(c.balance)
        }
        fun invoiceRow(i: Invoice) {
            put(i.id); put(i.type.name); nullable(i.contactId); nullable(i.contactName)
            list(i.items) { item ->
                put(item.productId); put(item.productName); put(item.quantity); put(item.unitPrice); put(item.total); nullable(item.postedCost?.toString())
            }
            put(i.totalAmount); put(i.paidAmount); put(i.discount); put(i.timestamp); put(i.status.name); put(i.taxAmount); put(i.notes); nullable(i.dueDate?.toString())
            put(i.cancelReason); nullable(i.cancelledAt?.toString())
            put(i.branchId); nullable(i.costCenterId); put(i.warehouseId)
        }
        fun voucherRow(v: Voucher) {
            put(v.id); put(v.type.name); nullable(v.contactId); nullable(v.contactName)
            put(v.amount); put(v.timestamp); put(v.notes); put(v.branchId); nullable(v.costCenterId)
        }
        fun journalRow(e: JournalEntry) {
            put(e.id); put(e.timestamp); put(e.description)
            put(e.currency); put(e.originalAmount)
            list(e.lines) { l -> put(l.accountId); put(l.accountName); put(l.debit); put(l.credit) }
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
        /** Reads a full product row in the current (v21) shape; segments never carry legacy rows. */
        fun productRow(): Product {
            val id = get(); val name = get(); val barcode = get(); val buyPrice = long(); val sellPrice = long()
            val stockQuantity = double(); val category = get(); val unit = get(); val inventoryValue = long()
            val description = get(); val imageUrls = list { get() }
            val packageUnit = get(); val unitsPerPackage = long().toInt()
            val cartonUnit = get(); val unitsPerCarton = long().toInt()
            val wholesalePrice = long(); val semiWholesalePrice = long()
            val minimumStock = double(); val published = long() == 1L
            val expiryDate = nullable()?.toLong()
            return Product(id, name, barcode, buyPrice, sellPrice, stockQuantity, category, unit, inventoryValue,
                description, imageUrls, packageUnit, unitsPerPackage, cartonUnit, unitsPerCarton,
                wholesalePrice, semiWholesalePrice, minimumStock, published, expiryDate)
        }
        fun contactRow(): Contact = Contact(get(), get(), get(), Contact.ContactType.valueOf(get()), long())
        fun invoiceRow(v: Int): Invoice {
            val id = get(); val type = Invoice.InvoiceType.valueOf(get())
            val contactId = nullable(); val contactName = nullable()
            val items = list { InvoiceItem(get(), get(), double(), long(), long(), if (v > 1) nullable()?.toLong() else null) }
            var created = Invoice(id, type, contactId, contactName, items, long(), long(), long(), long(), Invoice.InvoiceStatus.valueOf(get()))
            if (v >= 11) created = created.copy(taxAmount = long())
            if (v >= 12) { val note = get(); created = created.copy(notes = note, dueDate = nullable()?.toLongOrNull()) }
            if (v >= 13) { val reason = get(); created = created.copy(cancelReason = reason, cancelledAt = nullable()?.toLongOrNull()) }
            if (v >= 17) created = created.copy(branchId = get())
            if (v >= 20) created = created.copy(costCenterId = nullable())
            if (v >= 22) created = created.copy(warehouseId = get())
            return created
        }
        fun voucherRow(v: Int): Voucher {
            var vch = Voucher(get(), Voucher.VoucherType.valueOf(get()), nullable(), nullable(), long(), long(), get())
            if (v >= 17) vch = vch.copy(branchId = get())
            if (v >= 20) vch = vch.copy(costCenterId = nullable())
            return vch
        }
        fun journalRow(legacyActor: Boolean = false, v: Int = 24): JournalEntry {
            val id = get(); val timestamp = long(); val description = get()
            // OYO-CUR-01 (v24): currency + original amount follow the description.
            val currency = if (v >= 24) get() else "YER"
            val original = if (v >= 24) long() else 0L
            val lines = list { JournalLine(get(), get(), long(), long()) }
            if (legacyActor) get()
            return JournalEntry(id, timestamp, description, lines, currency, original)
        }
        fun mark() = offset
        fun reset(value: Int) { offset = value }
        fun more() = offset < text.length
        fun done() = offset == text.length
    }
}


