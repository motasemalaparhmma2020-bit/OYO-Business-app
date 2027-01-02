package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import kotlin.test.*

/** OYO-CUR-01: a manual entry keeps the currency the user typed and posts the YER equivalent. */
class ManualEntryCurrencyTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    @Test fun foreignCurrencyConvertsToBookCurrencyAndKeepsOriginal() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.postManualEntry(1_700_000_000_000L, "إيداع دولار",
            AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 100, "USD"))
        val entry = repo.accountingEngine.getJournalEntries().single { it.id.startsWith("JV-") }
        assertEquals("USD", entry.currency)
        assertEquals(100L, entry.originalAmount)
        assertEquals(53_500L, entry.lines.sumOf { it.debit })
        assertEquals(53_500L, entry.lines.sumOf { it.credit })

        assertTrue(repo.postManualEntry(1_700_000_001_000L, "قيد عادي",
            AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 5000))
        val second = repo.accountingEngine.getJournalEntries().last { it.id.startsWith("JV-") }
        assertEquals("YER", second.currency)
        assertEquals(0L, second.originalAmount)
        assertEquals(5000L, second.lines.sumOf { it.debit })

        assertTrue(repo.postManualEntry(1_700_000_002_000L, "إيداع سعودي",
            AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 10, "SAR"))
        val third = repo.accountingEngine.getJournalEntries().last { it.id.startsWith("JV-") }
        assertEquals("SAR", third.currency)
        assertEquals(10L, third.originalAmount)
        assertEquals(1_400L, third.lines.sumOf { it.debit })

        // A currency with no rate is refused instead of being posted as if it were riyals.
        assertFalse(repo.postManualEntry(1_700_000_003_000L, "عملة مجهولة",
            AccountingEngine.ACC_CASH, AccountingEngine.ACC_CAPITAL, 10, "EUR"))
    }
}
