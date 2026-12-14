package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.JournalEntry
import com.oyoplast.myoyobusinessapp.model.JournalLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountingEngineTest {
    private fun line(account: String, debit: Long = 0, credit: Long = 0) =
        JournalLine(account, "test", debit, credit)

    private fun entry(id: String, vararg lines: JournalLine) =
        JournalEntry(id, 1L, "test", lines.toList())

    private fun capital(id: String, amount: Long) = entry(id,
        line(AccountingEngine.ACC_CASH, debit = amount),
        line(AccountingEngine.ACC_CAPITAL, credit = amount))

    @Test fun balancedEntryAndDuplicate() {
        val engine = AccountingEngine()
        assertTrue(engine.postEntry(capital("a", 1000)))
        assertFalse(engine.postEntry(capital("a", 1000)))
        assertEquals(1000L, engine.getTotalAssets())
        assertEquals(1, engine.getJournalEntries().size)
    }

    @Test fun invalidLinesDoNotChangeState() {
        val engine = AccountingEngine()
        val initial = engine.getAccounts()
        val bad = listOf(
            entry("a", line("101", 100), line("301", credit = 99)),
            entry("b", line("101", -100), line("301", credit = -100)),
            entry("c", line("101", 100, 100), line("301")),
            entry("d", line("101"), line("301")),
            entry("e", line("missing", 100), line("301", credit = 100)),
            capital("", 100),
            entry("f", line("101", Long.MAX_VALUE), line("101", 1), line("301", credit = Long.MAX_VALUE))
        )
        bad.forEach { assertFalse(engine.postEntry(it)) }
        assertEquals(initial, engine.getAccounts())
        assertTrue(engine.getJournalEntries().isEmpty())
    }

    @Test fun invalidSecondEntryRollsBackEntireBatch() {
        val engine = AccountingEngine()
        val initial = engine.getAccounts()
        assertFalse(engine.postEntries(listOf(capital("a", 100),
            entry("b", line("101", 10), line("301", credit = 11)))))
        assertEquals(initial, engine.getAccounts())
        assertTrue(engine.getJournalEntries().isEmpty())
        assertTrue(engine.postEntry(capital("a", 100)))
    }

    @Test fun overflowAndDuplicateWithinBatchAreRejected() {
        val engine = AccountingEngine()
        assertFalse(engine.postEntries(listOf(capital("a", 10), capital("a", 20))))
        assertTrue(engine.postEntry(capital("max", Long.MAX_VALUE)))
        assertFalse(engine.postEntry(capital("overflow", 1)))
        assertEquals(Long.MAX_VALUE, engine.getTotalAssets())
        assertEquals(1, engine.getJournalEntries().size)
    }

    @Test fun saleAndCostPostTogether() {
        val engine = AccountingEngine()
        assertTrue(engine.postEntry(capital("opening", 1000)))
        assertTrue(engine.postEntry(entry("buy", line("102", 400), line("101", credit = 400))))
        assertTrue(engine.postEntries(listOf(
            entry("sale", line("101", 600), line("401", credit = 600)),
            entry("cost", line("501", 400), line("102", credit = 400))
        )))
        assertEquals(200L, engine.calculateNetProfit())
        assertEquals(1200L, engine.getTotalAssets())
    }
}
