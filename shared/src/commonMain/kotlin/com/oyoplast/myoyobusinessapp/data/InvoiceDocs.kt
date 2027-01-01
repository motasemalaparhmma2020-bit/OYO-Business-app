@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock

/**
 * OYO-SYNC-04: credit invoices travel through the single documents path (`docs` → `journal` →
 * `book-feed`), exactly like vouchers. The server only accepts whole YER integers per line and
 * requires `sum(qty × price − discount) == amount`; [buildInvoiceDoc] refuses anything that would
 * need rounding so the caller can fall back to the local save instead of writing wrong numbers.
 */

/** One invoice line on the wire (whole YER, integers only). */
internal data class DocInvoiceLine(
    val name: String,
    val qty: Long,
    val price: Long,
    val discount: Long = 0L
)

/** A credit invoice ready for `send`: [amount] is the net total in whole YER. */
internal data class DocInvoice(val lines: List<DocInvoiceLine>, val amount: Long)

/**
 * Converts locally posted invoice lines (minor units, possibly fractional quantities) into
 * document lines, distributing [discountMinor] over the lines. Returns null when the invoice
 * cannot be written on the wire exactly (fractional quantity, non-whole riyal price, rounding…).
 */
internal fun buildInvoiceDoc(items: List<InvoiceItem>, discountMinor: Long = 0L): DocInvoice? {
    if (items.isEmpty() || items.size > 100) return null
    if (discountMinor < 0L || discountMinor % 100L != 0L) return null
    val gross = LongArray(items.size)
    val lines = ArrayList<DocInvoiceLine>(items.size)
    var subtotal = 0L
    for ((index, item) in items.withIndex()) {
        if (!item.quantity.isFinite() || item.quantity <= 0.0) return null
        val qty = item.quantity.toLong()
        if (qty < 1L || qty.toDouble() != item.quantity || qty > 1_000_000_000L) return null
        if (item.unitPrice <= 0L || item.unitPrice % 100L != 0L) return null
        if (item.total <= 0L || item.total % 100L != 0L) return null
        val price = item.unitPrice / 100L
        if (price < 1L || price > 1_000_000_000_000L / qty) return null
        val total = price * qty
        if (total != item.total / 100L) return null
        val name = item.productName.trim()
        if (name.isEmpty() || name.length > 100) return null
        if (subtotal > Long.MAX_VALUE - total) return null
        subtotal += total
        gross[index] = total
        lines.add(DocInvoiceLine(name, qty, price))
    }
    val discount = discountMinor / 100L
    if (subtotal < 1L || discount >= subtotal) return null
    val shares = LongArray(lines.size)
    if (discount > 0L) {
        val remainder = LongArray(lines.size)
        var assigned = 0L
        for (i in lines.indices) {
            if (discount > Long.MAX_VALUE / gross[i]) return null
            val product = discount * gross[i]
            shares[i] = product / subtotal
            remainder[i] = product % subtotal
            assigned += shares[i]
        }
        var left = discount - assigned
        if (left != 0L) {
            val order = lines.indices.sortedWith(compareByDescending<Int> { remainder[it] }.thenBy { it })
            for (i in order) {
                if (left <= 0L) break
                shares[i] += 1L
                left -= 1L
            }
            if (left != 0L) return null
        }
    }
    val finalLines = ArrayList<DocInvoiceLine>(lines.size)
    for (i in lines.indices) {
        if (shares[i] < 0L || shares[i] >= gross[i]) return null
        finalLines.add(if (shares[i] > 0L) lines[i].copy(discount = shares[i]) else lines[i])
    }
    return DocInvoice(finalLines, subtotal - discount)
}

/** Outcome of handing one credit invoice to the documents path. */
internal sealed class InvoiceSendResult {
    /** Accepted by the server and waiting for the peer's approval. The sender posts nothing locally. */
    data class Sent(val id: String, val peerName: String) : InvoiceSendResult()

    /** The phone is not an OYO account (404): the caller keeps today's local save. */
    object NotSubscriber : InvoiceSendResult()

    /** No connection: the invoice sits in [DocOutbox] with its stable UUID for automatic retry. */
    data class Queued(val id: String) : InvoiceSendResult()

    /** The server refused the document; nothing was saved anywhere. */
    data class Failed(val message: String) : InvoiceSendResult()
}

/**
 * Sends one credit invoice (`kind` = "sale" when this book sells, "buy" when it buys) through
 * `me` → `lookup` → `send`. The sender never posts it locally: `book-feed` imports the invoice
 * (already inverted for the peer) once the peer approves, so both books stay identical.
 */
internal suspend fun sendInvoiceDoc(
    call: suspend (String) -> String,
    outbox: DocOutbox?,
    docId: String,
    toPhone: String,
    kind: String,
    invoice: DocInvoice,
    note: String = "",
    authorScope: String = "business",
    proof: String = ""
): InvoiceSendResult {
    if (kind != "sale" && kind != "buy") return InvoiceSendResult.Failed("نوع الفاتورة غير صالح")
    val memo = note.replace("\n", " ").trim().take(300)
    val proofData = proof.takeIf { it.startsWith("data:image/jpeg;base64,") && it.length <= QueuedDoc.MAX_PROOF_CHARS }.orEmpty()
    fun queue(): InvoiceSendResult {
        val queued = QueuedDoc(
            id = docId, toPhone = toPhone, kind = kind, amount = invoice.amount,
            method = "credit", reference = "", note = memo, authorScope = authorScope,
            createdAt = Clock.System.now().toEpochMilliseconds(), items = invoice.lines, proof = proofData
        )
        return if (outbox != null && outbox.enqueue(queued)) InvoiceSendResult.Queued(docId)
        else InvoiceSendResult.Failed("تعذر الاتصال وحفظ الفاتورة في الطابور؛ أعد المحاولة.")
    }
    return try {
        val account = api(call, req("me")) as JsonObject
        val myId = account.str("id")
        if (myId.isBlank()) return queue()
        val peer = api(call, req("lookup", myId) { put("phone", toPhone) }) as JsonObject
        val peerId = peer.str("id")
        if (peerId.isBlank()) return InvoiceSendResult.Failed("لا يوجد حساب مطابق لهذا الرقم")
        val peerName = peer.str("name").ifBlank { toPhone }
        api(call, req("send", myId) {
            put("id", docId)
            put("peer", peerId)
            put("kind", kind)
            put("amount", invoice.amount)
            put("method", "credit")
            put("reference", "")
            put("note", memo)
            put("authorScope", authorScope)
            if (proofData.isNotBlank()) put("proof", proofData)
            put("items", buildJsonArray {
                for (line in invoice.lines) add(buildJsonObject {
                    put("name", line.name)
                    put("qty", line.qty)
                    put("price", line.price)
                    if (line.discount > 0L) put("discount", line.discount)
                })
            })
        })
        InvoiceSendResult.Sent(docId, peerName)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: ExchangeException) {
        when (e.status) {
            404 -> InvoiceSendResult.NotSubscriber
            400, 403, 409, 410 -> InvoiceSendResult.Failed(e.message ?: "تعذر إرسال الفاتورة")
            else -> queue()
        }
    } catch (_: Exception) {
        queue()
    }
}
