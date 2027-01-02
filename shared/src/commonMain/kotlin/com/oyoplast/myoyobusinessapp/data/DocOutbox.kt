@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.random.Random

/**
 * OYO-SYNC-03: unified helpers + offline outbox for sending vouchers through the single
 * documents path (`docs` → `journal` → `book-feed`), replacing the retired `notices` table.
 */
internal fun normalizeYemeniPhone(raw: String): String? {
    val ascii = raw.filterNot { it in " ()-" }.map { ch ->
        when (ch) {
            in '٠'..'٩' -> '0' + (ch - '٠')
            in '۰'..'۹' -> '0' + (ch - '۰')
            else -> ch
        }
    }.joinToString("")
    return when {
        Regex("\\+9677[0-9]{8}").matches(ascii) -> ascii
        Regex("009677[0-9]{8}").matches(ascii) -> "+" + ascii.drop(2)
        Regex("9677[0-9]{8}").matches(ascii) -> "+$ascii"
        Regex("7[0-9]{8}").matches(ascii) -> "+967$ascii"
        else -> null
    }
}

internal fun voucherDocMethod(funds: BusinessRepository.FundsAccount): String = when (funds) {
    BusinessRepository.FundsAccount.CASH -> "cash"
    BusinessRepository.FundsAccount.WALLET -> "jaib"
    BusinessRepository.FundsAccount.BANK -> "bank"
}

internal fun cleanDocReference(raw: String): String =
    raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' || it == '-' }.take(60)

/** Pure multiplatform UUID v4 generator matching the server's `[0-9a-f]{8}-...` validator. */
internal fun newDocUuid(random: Random = Random.Default): String {
    val bytes = random.nextBytes(16)
    bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
    val hex = buildString(32) {
        for (b in bytes) {
            val v = b.toInt() and 0xff
            append("0123456789abcdef"[v ushr 4])
            append("0123456789abcdef"[v and 0x0f])
        }
    }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
}

internal data class QueuedDoc(
    val id: String,
    val toPhone: String,
    val kind: String,          // "pay" | "receive" (voucher) or "sale" | "buy" (credit invoice)
    val amount: Long,          // whole YER
    val method: String,        // "cash" | "jaib" | "bank" for vouchers, "credit" for invoices
    val reference: String,     // "" for cash, 5..60 chars otherwise
    val note: String,
    val authorScope: String = "business",
    val proof: String = "",    // optional JPEG data URL (kept only if <= 250 KB)
    val createdAt: Long = 0L,
    val lastError: String = "",
    val items: List<DocInvoiceLine> = emptyList()  // OYO-SYNC-04: invoice lines, empty for vouchers
) {
    val invoice: Boolean get() = kind == "sale" || kind == "buy"

    /**
     * Client-side sync state of a queued doc:
     *  - PENDING_SEND: waiting for a connection (or the next scheduled job) — retried automatically.
     *  - FAILED: the server refused it (missing account, duplicate reference…) — needs the user.
     * Once sent, the doc leaves this queue and its state comes from the server:
     * SENT_WAITING_APPROVAL → APPROVED / REJECTED.
     */
    val status: String get() = if (lastError.isBlank()) "PENDING_SEND" else "FAILED"

    fun toJson(): JsonObject = buildJsonObject {
        put("id", id)
        put("toPhone", toPhone)
        put("kind", kind)
        put("amount", amount)
        put("method", method)
        put("reference", reference)
        put("note", note)
        put("authorScope", authorScope)
        if (proof.startsWith("data:image/jpeg;base64,") && proof.length <= MAX_PROOF_CHARS) {
            put("proof", proof)
        }
        if (items.isNotEmpty()) put("items", buildJsonArray {
            for (line in items) add(buildJsonObject {
                put("name", line.name)
                put("qty", line.qty)
                put("price", line.price)
                if (line.discount > 0L) put("discount", line.discount)
            })
        })
        put("createdAt", createdAt)
        if (lastError.isNotBlank()) put("lastError", lastError)
    }

    companion object {
        const val MAX_PROOF_CHARS = 250_000

        private fun parseItems(obj: JsonObject): List<DocInvoiceLine>? {
            val raw = obj["items"] ?: return emptyList()
            val array = raw as? JsonArray ?: return null
            if (array.size > 100) return null
            val rows = ArrayList<DocInvoiceLine>(array.size)
            for (element in array) {
                val row = element as? JsonObject ?: return null
                val name = row.str("name").trim()
                val qty = row["qty"]?.jsonPrimitive?.longOrNull ?: return null
                val price = row["price"]?.jsonPrimitive?.longOrNull ?: return null
                val discount = row["discount"]?.jsonPrimitive?.longOrNull ?: 0L
                if (name.isEmpty() || name.length > 100 || qty !in 1L..1_000_000_000L) return null
                if (price !in 1L..1_000_000_000_000L || qty > 1_000_000_000_000L / price) return null
                if (discount < 0L || discount >= qty * price) return null
                rows.add(DocInvoiceLine(name, qty, price, discount))
            }
            return rows
        }

        fun fromJson(obj: JsonObject): QueuedDoc? = runCatching {
            val id = obj.str("id")
            val toPhone = obj.str("toPhone")
            val kind = obj.str("kind")
            val amount = obj["amount"]?.jsonPrimitive?.longOrNull ?: return null
            val method = obj.str("method")
            if (id.isBlank() || toPhone.isBlank() || amount <= 0L) return null
            if (kind !in listOf("pay", "receive", "sale", "buy")) return null
            val items = parseItems(obj) ?: return null
            val invoice = kind == "sale" || kind == "buy"
            if (invoice) {
                if (method != "credit" || items.isEmpty()) return null
                if (items.sumOf { it.qty * it.price - it.discount } != amount) return null
            } else {
                if (method !in listOf("cash", "jaib", "bank") || items.isNotEmpty()) return null
            }
            QueuedDoc(
                id = id,
                toPhone = toPhone,
                kind = kind,
                amount = amount,
                method = method,
                reference = obj.str("reference"),
                note = obj.str("note"),
                authorScope = obj.str("authorScope").ifBlank { "business" },
                proof = obj.str("proof"),
                createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                lastError = obj.str("lastError"),
                items = items
            )
        }.getOrNull()
    }
}

internal data class OutboxFlushResult(
    val sent: Int = 0,
    val failedPermanent: Int = 0,
    val retryLater: Int = 0
)

/**
 * Offline send queue stored under `docs.outbox` in [DeviceBooks] settings.
 * Each item keeps its original UUID so retries across dropped connections are strictly idempotent.
 */
internal class DocOutbox(private val books: DeviceBooks) {
    companion object {
        const val KEY = "docs.outbox"
        private val PERMANENT_STATUSES = setOf(400, 403, 404, 409, 410)
    }

    fun list(): List<QueuedDoc> {
        val raw = runCatching { books.setting(KEY) }.getOrNull().orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.mapNotNull {
                runCatching { QueuedDoc.fromJson(it.jsonObject) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun save(items: List<QueuedDoc>): Boolean {
        val encoded = JsonArray(items.map { it.toJson() }).toString().replace("\n", " ")
        return runCatching { books.saveSetting(KEY, encoded) }.getOrDefault(false)
    }

    fun enqueue(doc: QueuedDoc): Boolean {
        val current = list()
        if (current.any { it.id == doc.id }) return true
        return save(current + doc.copy(lastError = ""))
    }

    fun remove(id: String): Boolean {
        val current = list()
        val next = current.filterNot { it.id == id }
        return next.size == current.size || save(next)
    }

    fun markError(id: String, error: String): Boolean {
        val clean = error.replace("\n", " ").take(200)
        val current = list()
        val next = current.map { if (it.id == id) it.copy(lastError = clean) else it }
        return save(next)
    }

    fun resetError(id: String): Boolean = markError(id, "")

    /**
     * Tries to deliver every pending (non-permanently-failed) item through `me` → `lookup` → `send`.
     * Network / 5xx / 401 errors leave the item queued for the next cycle.
     */
    suspend fun flush(call: suspend (String) -> String): OutboxFlushResult {
        val pending = list().filter { it.lastError.isBlank() }
        if (pending.isEmpty()) return OutboxFlushResult()
        val account = try {
            api(call, req("me")) as JsonObject
        } catch (_: Exception) {
            return OutboxFlushResult(retryLater = pending.size)
        }
        val myId = account.str("id")
        val myPhone = account.str("phone")
        if (myId.isBlank()) return OutboxFlushResult(retryLater = pending.size)

        var sent = 0
        var failed = 0
        var retry = 0
        for (doc in pending) {
            try {
                val peerId = try {
                    (api(call, req("lookup", myId) { put("phone", doc.toPhone) }) as JsonObject).str("id")
                } catch (e: ExchangeException) {
                    // 404: the number has no OYO account yet. Park it on the server by phone so it is
                    // waiting the moment that person signs up, instead of failing the send.
                    if (e.status != 404) throw e
                    ""
                }
                if (peerId.isBlank()) {
                    api(call, req("sendPending", myId) {
                        put("id", doc.id)
                        put("toPhone", doc.toPhone)
                        put("kind", doc.kind)
                        put("amount", doc.amount)
                        put("method", if (doc.invoice) "credit" else doc.method)
                        put("reference", if (doc.invoice || doc.method == "cash") "" else doc.reference)
                        put("note", doc.note)
                        put("authorScope", doc.authorScope)
                        if (doc.proof.startsWith("data:image/jpeg;base64,")) put("proof", doc.proof)
                        if (doc.invoice) put("items", buildJsonArray {
                            for (line in doc.items) add(buildJsonObject {
                                put("name", line.name)
                                put("qty", line.qty)
                                put("price", line.price)
                                if (line.discount > 0L) put("discount", line.discount)
                            })
                        })
                    })
                    remove(doc.id)
                    sent++
                    continue
                }
                val beneficiary = if (!doc.invoice && doc.method == "jaib") {
                    if (doc.kind == "pay") doc.toPhone else myPhone
                } else ""
                api(call, req("send", myId) {
                    put("id", doc.id)
                    put("peer", peerId)
                    put("kind", doc.kind)
                    put("amount", doc.amount)
                    put("method", if (doc.invoice) "credit" else doc.method)
                    put("reference", if (doc.invoice || doc.method == "cash") "" else doc.reference)
                    put("note", doc.note)
                    put("authorScope", doc.authorScope)
                    if (beneficiary.isNotBlank()) put("beneficiary", beneficiary)
                    if (doc.proof.startsWith("data:image/jpeg;base64,")) put("proof", doc.proof)
                    if (doc.invoice) put("items", buildJsonArray {
                        for (line in doc.items) add(buildJsonObject {
                            put("name", line.name)
                            put("qty", line.qty)
                            put("price", line.price)
                            if (line.discount > 0L) put("discount", line.discount)
                        })
                    })
                })
                remove(doc.id)
                sent++
            } catch (e: ExchangeException) {
                if (e.status in PERMANENT_STATUSES) {
                    markError(doc.id, e.message ?: "تعذر إرسال السند")
                    failed++
                } else {
                    retry++
                }
            } catch (_: Exception) {
                retry++
            }
        }
        return OutboxFlushResult(sent = sent, failedPermanent = failed, retryLater = retry)
    }
}
