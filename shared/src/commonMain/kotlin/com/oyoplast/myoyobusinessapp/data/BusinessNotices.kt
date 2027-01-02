package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.JournalEntry
import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.StockTransfer
import com.oyoplast.myoyobusinessapp.model.StoreOrder
import com.oyoplast.myoyobusinessapp.model.Voucher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Categories carried by the notification bell. The first group mirrors the approved
 * Lovable design (stock, sales, sync, backup, expiry); purchases, vouchers and
 * finance are the remaining document/financial types the bell must also receive.
 */
enum class NoticeKind(val label: String) {
    STOCK("مخزون"),
    SALES("مبيعات"),
    PURCHASES("مشتريات"),
    VOUCHERS("سندات"),
    FINANCE("مالية"),
    SYNC("مزامنة"),
    BACKUP("نسخ احتياطي"),
    EXPIRY("صلاحية"),
}

/** One entry inside the bell. [target] is the business tab opened when the entry is tapped. */
data class BusinessNotice(
    val id: String,
    val kind: NoticeKind,
    val title: String,
    val body: String,
    val timestamp: Long,
    val target: Int? = null,
    val event: Boolean = false,
)

internal fun noticeMoney(value: Money): String {
    val negative = value < 0
    val rials = kotlin.math.abs(value) / 100
    val fils = kotlin.math.abs(value % 100)
    val grouped = rials.toString().reversed().chunked(3).joinToString(",").reversed()
    val sign = if (negative) "-" else ""
    return if (fils == 0L) "$sign$grouped ر.ي" else "$sign$grouped.${fils.toString().padStart(2, '0')} ر.ي"
}

internal fun noticeQuantity(value: Double): String {
    val whole = value.toLong()
    return if (value == whole.toDouble()) whole.toString() else ((value * 1000).toLong() / 1000.0).toString()
}

internal fun noticePayment(invoice: Invoice): String = when {
    invoice.paidAmount >= invoice.totalAmount -> "مدفوعة بالكامل."
    invoice.paidAmount <= 0L -> "آجلة — المتبقي ${noticeMoney(invoice.totalAmount - invoice.paidAmount)}."
    else -> "مدفوعة جزئيًا — المتبقي ${noticeMoney(invoice.totalAmount - invoice.paidAmount)}."
}

/**
 * Builds bell entries from the live book: every invoice, voucher, fund movement,
 * stock movement and low-stock product becomes a notice, plus persisted system
 * events (sync / backup) recorded by [NoticeStore]. No hard-coded demo list.
 */
object BusinessNotices {
    private const val INVOICE_LIMIT = 15
    private const val VOUCHER_LIMIT = 15
    private const val JOURNAL_LIMIT = 15
    private const val TRANSFER_LIMIT = 8
    private const val ORDER_LIMIT = 8
    private const val TOTAL_LIMIT = 60

    fun derive(
        invoices: List<Invoice>,
        vouchers: List<Voucher>,
        products: List<Product>,
        transfers: List<StockTransfer>,
        storeOrders: List<StoreOrder>,
        journal: List<JournalEntry>,
        events: List<BusinessNotice>,
        stockNow: Long,
        exclude: Set<String> = emptySet(),
    ): List<BusinessNotice> {
        val out = ArrayList<BusinessNotice>()

        invoices.filter { it.id !in exclude && it.status == Invoice.InvoiceStatus.COMPLETED }
            .sortedByDescending { it.timestamp }.take(INVOICE_LIMIT).forEach { invoice ->
            val party = invoice.contactName?.takeIf { it.isNotBlank() }
                ?: if (invoice.type == Invoice.InvoiceType.SALE || invoice.type == Invoice.InvoiceType.SALE_RETURN) "عميل نقدي" else "مورد"
            val paid = noticePayment(invoice)
            val kind: NoticeKind
            val target: Int
            val title: String
            val body: String
            when (invoice.type) {
                Invoice.InvoiceType.SALE -> {
                    kind = NoticeKind.SALES; target = 11
                    title = "فاتورة مبيعات جديدة"
                    body = "تم إنشاء فاتورة رقم ${invoice.id} بمبلغ ${noticeMoney(invoice.totalAmount)} للعميل: $party. $paid"
                }
                Invoice.InvoiceType.PURCHASE -> {
                    kind = NoticeKind.PURCHASES; target = 12
                    title = "فاتورة مشتريات جديدة"
                    body = "تم إنشاء فاتورة شراء رقم ${invoice.id} بمبلغ ${noticeMoney(invoice.totalAmount)} من المورد: $party. $paid"
                }
                Invoice.InvoiceType.SALE_RETURN -> {
                    kind = NoticeKind.SALES; target = 8
                    title = "مرتجع مبيعات"
                    body = "تم إرجاع أصناف من فاتورة بمبلغ ${noticeMoney(invoice.totalAmount)} للعميل: $party."
                }
                Invoice.InvoiceType.PURCHASE_RETURN -> {
                    kind = NoticeKind.PURCHASES; target = 8
                    title = "مرتجع مشتريات"
                    body = "تم إرجاع أصناف إلى المورد $party بمبلغ ${noticeMoney(invoice.totalAmount)}."
                }
            }
            out += BusinessNotice(
                id = "invoice:${invoice.id}:${invoice.type.name}",
                kind = kind, title = title, body = body, timestamp = invoice.timestamp, target = target,
            )
        }

        vouchers.filter { it.id !in exclude }.sortedByDescending { it.timestamp }.take(VOUCHER_LIMIT).forEach { voucher ->
            val receipt = voucher.type == Voucher.VoucherType.RECEIPT
            val party = voucher.contactName?.takeIf { it.isNotBlank() } ?: if (receipt) "عميل" else "مورد"
            val note = voucher.notes.trim()
            val body = buildString {
                append(if (receipt) "تم استلام مبلغ ${noticeMoney(voucher.amount)} من $party." else "تم صرف مبلغ ${noticeMoney(voucher.amount)} إلى $party.")
                if (note.isNotBlank()) append(" $note")
            }
            out += BusinessNotice(
                id = "voucher:${voucher.id}:${voucher.type.name}",
                kind = NoticeKind.VOUCHERS,
                title = if (receipt) "سند قبض جديد" else "سند صرف جديد",
                body = body, timestamp = voucher.timestamp, target = if (receipt) 13 else 14,
            )
        }

        journal.filter { entry ->
            listOf("CASH-", "TRF-", "FXCASH-", "COUNT-", "REV-").any { entry.id.startsWith(it) }
        }.sortedByDescending { it.timestamp }.take(JOURNAL_LIMIT).forEach { entry ->
            val amount = entry.lines.sumOf { it.debit }.takeIf { it > 0L } ?: entry.lines.sumOf { it.credit }
            val notice: BusinessNotice? = when {
                entry.id.startsWith("CASH-") -> {
                    val label = entry.description.substringBefore(" — ").trim().ifBlank { "حركة نقدية" }
                    val note = entry.description.substringAfter(" — ", "").trim()
                    val detail = if (note.isBlank()) "تم تسجيل $label بمبلغ ${noticeMoney(amount)}."
                        else "تم تسجيل $label بمبلغ ${noticeMoney(amount)} — $note."
                    BusinessNotice("journal:${entry.id}", NoticeKind.FINANCE, label, detail, entry.timestamp, 7)
                }
                entry.id.startsWith("TRF-") -> BusinessNotice("journal:${entry.id}", NoticeKind.FINANCE,
                    "تحويل بين الصناديق", entry.description.trim().ifBlank { "تم تحويل مبلغ ${noticeMoney(amount)}." }, entry.timestamp, 7)
                entry.id.startsWith("FXCASH-") -> BusinessNotice("journal:${entry.id}", NoticeKind.FINANCE,
                    "حركة عملة", entry.description.trim().ifBlank { "تم تسجيل حركة عملة بمبلغ ${noticeMoney(amount)}." }, entry.timestamp, 16)
                entry.id.startsWith("COUNT-") -> BusinessNotice("journal:${entry.id}", NoticeKind.STOCK,
                    "جرد مخزون", entry.description.trim().ifBlank { "تم تسجيل جرد بمبلغ ${noticeMoney(amount)}." }, entry.timestamp, 27)
                entry.id.startsWith("REV-") -> BusinessNotice("journal:${entry.id}", NoticeKind.FINANCE,
                    "عكس مستند", entry.description.trim().ifBlank { "تم عكس مستند بمبلغ ${noticeMoney(amount)}." }, entry.timestamp, 8)
                else -> null
            }
            notice?.let { out += it }
        }

        transfers.sortedByDescending { it.timestamp }.take(TRANSFER_LIMIT).forEach { transfer ->
            val name = products.firstOrNull { it.id == transfer.productId }?.name ?: transfer.productId
            out += BusinessNotice(
                id = "transfer:${transfer.id}",
                kind = NoticeKind.STOCK,
                title = "تحويل مخزون",
                body = "تم تحويل ${noticeQuantity(transfer.quantityMilli / 1000.0)} من $name بين المخازن.",
                timestamp = transfer.timestamp, target = 2,
            )
        }

        storeOrders.sortedByDescending { it.timestamp }.take(ORDER_LIMIT).forEach { order ->
            if (order.status != StoreOrder.Status.PENDING) return@forEach
            out += BusinessNotice(
                id = "order:${order.id}",
                kind = NoticeKind.SALES,
                title = "طلب متجر جديد",
                body = "طلب جديد من ${order.customerName} بمبلغ ${noticeMoney(order.totalAmount)} بانتظار المراجعة.",
                timestamp = order.timestamp, target = null,
            )
        }

        products.filter { it.stockQuantity <= it.minimumStock }.forEach { product ->
            val outOfStock = product.stockQuantity <= 0.0
            out += BusinessNotice(
                id = if (outOfStock) "stock:out:${product.id}" else "stock:low:${product.id}",
                kind = NoticeKind.STOCK,
                title = if (outOfStock) "نفد المخزون: ${product.name}" else "مخزون منخفض: ${product.name}",
                body = if (outOfStock) "الكمية الحالية 0 · الحد الأدنى ${noticeQuantity(product.minimumStock)} — أعد التزويد."
                    else "الكمية الحالية ${noticeQuantity(product.stockQuantity)} · الحد الأدنى ${noticeQuantity(product.minimumStock)}.",
                timestamp = stockNow, target = 2,
            )
        }

        products.forEach { product ->
            val expiry = product.expiryDate ?: return@forEach
            val expired = expiry < stockNow
            val daysLeft = ((expiry - stockNow) / 86_400_000L).toInt()
            if (!expired && daysLeft > 30) return@forEach
            out += BusinessNotice(
                id = "expiry:${product.id}:$expiry",
                kind = NoticeKind.EXPIRY,
                title = if (expired) "انتهت صلاحية: ${product.name}" else "قرب انتهاء الصلاحية: ${product.name}",
                body = if (expired) "انتهت الصلاحية بتاريخ ${personalDate(expiry)}."
                    else "تنتهي الصلاحية بتاريخ ${personalDate(expiry)} (خلال ${daysLeft + 1} يوم).",
                timestamp = stockNow, target = 2,
            )
        }

        out += events
        return out.sortedWith(compareByDescending<BusinessNotice> { it.timestamp }.thenBy { it.id }).take(TOTAL_LIMIT)
    }
}

/**
 * Device-scoped storage for bell state: read ids and the system event feed
 * (sync and backup results). Financial notices are derived from the book itself,
 * so they stay in sync with the ledger after any reload or restore.
 */
object NoticeStore {
    private const val EVENTS = "notices.events."
    private const val READ = "notices.read."
    private const val EVENT_LIMIT = 40
    private const val READ_LIMIT = 400

    private fun JsonObject.text(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    fun events(books: DeviceBooks?, scope: String): List<BusinessNotice> {
        if (books == null || scope.isBlank()) return emptyList()
        val raw = runCatching { books.setting(EVENTS + scope) }.getOrNull().orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonArray).mapNotNull { element ->
                val row = element as? JsonObject ?: return@mapNotNull null
                val kind = NoticeKind.entries.firstOrNull { it.name == row.text("kind") } ?: return@mapNotNull null
                val id = row.text("id")
                if (id.isBlank()) return@mapNotNull null
                BusinessNotice(
                    id = id, kind = kind, title = row.text("title"), body = row.text("body"),
                    timestamp = row.text("at").toLongOrNull() ?: 0L,
                    target = row.text("target").toIntOrNull(), event = true,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun record(books: DeviceBooks?, scope: String, notice: BusinessNotice): Boolean {
        if (books == null || scope.isBlank() || notice.id.isBlank()) return false
        val existing = events(books, scope)
        if (existing.any { it.id == notice.id }) return false
        val next = (existing + notice.copy(event = true))
            .sortedByDescending { it.timestamp }.take(EVENT_LIMIT)
        val payload = JsonArray(next.map { item ->
            buildJsonObject {
                put("id", item.id); put("kind", item.kind.name); put("title", item.title)
                put("body", item.body); put("at", item.timestamp.toString())
                item.target?.let { put("target", it.toString()) }
            }
        }).toString()
        return runCatching { books.saveSetting(EVENTS + scope, payload) }.getOrDefault(false)
    }

    fun clearEvents(books: DeviceBooks?, scope: String): Boolean {
        if (books == null || scope.isBlank()) return false
        return runCatching { books.saveSetting(EVENTS + scope, "[]") }.getOrDefault(false)
    }

    /** Clears bell state for a book that was reset to an empty ledger. */
    fun reset(books: DeviceBooks?, scope: String): Boolean {
        if (books == null || scope.isBlank()) return false
        val clearedEvents = runCatching { books.saveSetting(EVENTS + scope, "[]") }.getOrDefault(false)
        val clearedRead = runCatching { books.saveSetting(READ + scope, "[]") }.getOrDefault(false)
        return clearedEvents && clearedRead
    }

    fun readIds(books: DeviceBooks?, scope: String): Set<String> {
        if (books == null || scope.isBlank()) return emptySet()
        val raw = runCatching { books.setting(READ + scope) }.getOrNull().orEmpty()
        if (raw.isBlank()) return emptySet()
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonArray)
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
        }.getOrDefault(emptySet())
    }

    fun saveReadIds(books: DeviceBooks?, scope: String, ids: Set<String>): Boolean {
        if (books == null || scope.isBlank()) return false
        val payload = JsonArray(ids.toList().takeLast(READ_LIMIT).map { JsonPrimitive(it) }).toString()
        return runCatching { books.saveSetting(READ + scope, payload) }.getOrDefault(false)
    }
}
