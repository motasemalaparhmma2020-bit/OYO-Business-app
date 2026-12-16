package com.oyoplast.myoyobusinessapp.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class PersonalSetupTest {
    private class Memory : BusinessStore {
        var payload: String? = null
        var writable = true
        override fun load() = payload
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (!writable || payload != expected) return false
            payload=next
            return true
        }
    }

    @Test fun openingIsNotIncomeAndSurvivesReopen() {
        for (currency in PersonalCurrency.entries) {
            val store = Memory()
            val repo = PersonalRepository(store)
            val other = PersonalRepository(store)
            assertTrue(repo.needsSetup)
            assertTrue(repo.setup("معتصم", currency, parsePersonalMoney("١٠٬٠٠٠٫٥٠")!!))
            assertFalse(other.setup("آخر", currency, 0))
            assertFalse(repo.setup("آخر", currency, 1))
            val reopened = PersonalRepository(store)
            assertFalse(reopened.needsSetup)
            assertEquals(currency, reopened.currency)
            assertEquals("معتصم",reopened.profile.name)
            assertEquals("10,000.50",reopened.displayAmount(reopened.totals.cash))
            assertEquals(0L,reopened.totals.income)
            assertTrue(reopened.entries.isEmpty())
            assertTrue(reopened.post("1",PersonalKind.EXPENSE,reopened.parseAmount("2500.50")!!,""))
            assertEquals("7,500",reopened.displayAmount(reopened.totals.cash))
            val restored = PersonalRepository(Memory())
            assertTrue(restored.restoreEmpty(reopened.exportBackup()))
            assertEquals(reopened.totals,restored.totals)
            assertEquals(currency,restored.currency)
        }
    }

    @Test fun failedWriteAndLegacySnapshot() {
        val store=Memory()
        val repo=PersonalRepository(store)
        store.writable=false
        assertFalse(repo.setup("سليم",PersonalCurrency.USD,500))
        assertTrue(repo.needsSetup)
        store.writable=true
        assertTrue(repo.post("1",PersonalKind.INCOME,1234,""))
        val legacy=PersonalRepository(store)
        assertFalse(legacy.needsSetup)
        assertFalse(legacy.setup("سليم",PersonalCurrency.USD,500))
        assertEquals("1,234 ر.ي",legacy.money(legacy.totals.cash))
        assertEquals(1234L,legacy.parseAmount("1234"))
    }

    @Test fun zeroAndInvalidInput() {
        val repo=PersonalRepository(Memory())
        assertFalse(repo.setup(" ",PersonalCurrency.YER,0))
        assertFalse(repo.setup("اسم",PersonalCurrency.YER,-1))
        listOf("1,2","١٢٫٣٤٥","-5","1e3","9999999999999999999").forEach {
            assertTrue(parsePersonalMoney(it)==null)
        }
        assertTrue(repo.setup("اسم",PersonalCurrency.YER,0))
        assertFalse(repo.needsSetup)
        assertEquals(0L,repo.totals.cash)
    }
}
