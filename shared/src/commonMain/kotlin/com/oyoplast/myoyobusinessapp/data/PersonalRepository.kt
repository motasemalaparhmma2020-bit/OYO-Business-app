package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateOf
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.engine.checkedSubtract
import kotlin.time.Clock

enum class PersonalKind(val title: String) {
    INCOME("إضافة دخل"), EXPENSE("إضافة مصروف"), BORROW("اقتراض (دين عليّ)"),
    LEND("إقراض (دين لي)"), REPAY("سداد دين عليّ"), RECEIVE("استلام دين لي")
}

data class PersonalEntry(val id: String, val kind: PersonalKind, val amount: Long, val note: String, val timestamp: Long)
data class PersonalTotals(val cash: Long = 0, val income: Long = 0, val expense: Long = 0,
    val owed: Long = 0, val receivable: Long = 0)

/** Whole rials, no implicit conversion to the commercial minor-unit ledger. */
@OptIn(kotlin.time.ExperimentalTime::class)
class PersonalRepository(private val store: BusinessStore? = null,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    private var persisted = store?.load()
    private val rows = mutableStateOf(persisted?.let { decode(it) } ?: emptyList())
    val entries: List<PersonalEntry> get() = rows.value.toList()
    val totals: PersonalTotals get() = calculate(rows.value)
    val durable: Boolean get() = store != null

    init { calculate(rows.value) }

    fun post(id: String, kind: PersonalKind, amount: Long, note: String): Boolean {
        if (id.isBlank() || id.length > 80 || amount <= 0 || note.length > 240 || rows.value.any { it.id == id }) return false
        return try {
            val entry = PersonalEntry(id, kind, amount, note.trim(), nowMillis())
            if (entry.timestamp < 0) return false
            val next = rows.value + entry
            calculate(next)
            val encoded = encode(next)
            if (store != null && !store.compareAndSet(persisted, encoded)) return false
            persisted = encoded
            rows.value = next
            true
        } catch (_: Exception) { false }
    }

    private fun calculate(entries: List<PersonalEntry>): PersonalTotals {
        var t = PersonalTotals()
        for (e in entries) {
            require(e.amount > 0 && e.id.isNotBlank() && e.timestamp >= 0)
            val a = e.amount
            t = when (e.kind) {
                PersonalKind.INCOME -> t.copy(cash = checkedAdd(t.cash, a), income = checkedAdd(t.income, a))
                PersonalKind.EXPENSE -> t.copy(cash = checkedSubtract(t.cash, a), expense = checkedAdd(t.expense, a))
                PersonalKind.BORROW -> t.copy(cash = checkedAdd(t.cash, a), owed = checkedAdd(t.owed, a))
                PersonalKind.LEND -> t.copy(cash = checkedSubtract(t.cash, a), receivable = checkedAdd(t.receivable, a))
                PersonalKind.REPAY -> t.copy(cash = checkedSubtract(t.cash, a), owed = checkedSubtract(t.owed, a))
                PersonalKind.RECEIVE -> t.copy(cash = checkedAdd(t.cash, a), receivable = checkedSubtract(t.receivable, a))
            }
            require(t.cash >= 0 && t.owed >= 0 && t.receivable >= 0) { "Insufficient balance" }
        }
        return t
    }

    private fun encode(entries: List<PersonalEntry>): String = buildString {
        fun field(s: String) { append(s.length).append(':').append(s) }
        require(entries.size <= 100000)
        field("OYO-PERSONAL-1"); field(entries.size.toString())
        entries.forEach { e ->
            field(e.id); field(e.kind.name); field(e.amount.toString()); field(e.note); field(e.timestamp.toString())
        }
    }

    private fun decode(payload: String): List<PersonalEntry> {
        var offset = 0
        fun field(): String {
            val colon = payload.indexOf(':', offset)
            require(colon >= offset && colon - offset in 1..10)
            val length = payload.substring(offset, colon).toInt()
            require(length >= 0 && length <= payload.length - colon - 1)
            offset = colon + 1
            return payload.substring(offset, offset + length).also { offset += length }
        }
        require(field() == "OYO-PERSONAL-1")
        val count = field().toInt()
        require(count in 0..100000 && count <= payload.length - offset)
        val result = List(count) {
            PersonalEntry(field(), PersonalKind.valueOf(field()), field().toLong(), field(), field().toLong())
        }
        require(offset == payload.length && result.map { it.id }.distinct().size == result.size)
        return result
    }
}
