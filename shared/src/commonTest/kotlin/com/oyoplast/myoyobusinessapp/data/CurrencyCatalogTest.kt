package com.oyoplast.myoyobusinessapp.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNull

class CurrencyCatalogTest {
    private class Memory : BusinessStore {
        var payload:String?=null
        var writable=true
        override fun load()=payload
        override fun compareAndSet(expected:String?,next:String):Boolean {
            if(!writable || payload!=expected)return false
            payload=next;return true
        }
    }

    @Test fun exactConversionAndHistory() {
        val c=CurrencyCatalog()
        assertTrue(c.valid())
        assertEquals(53_500_00L,c.quote(100_00,"USD","YER")!!.targetMinor)
        assertEquals(140_00L,c.quote(100,"SAR","YER")!!.targetMinor)
        assertEquals(100L,c.quote(535_00,"YER","USD")!!.targetMinor)
        assertEquals(2617L,c.quote(100_00,"SAR","USD")!!.targetMinor)
        assertEquals(12345L,parseFxDecimal("١٫٢٣٤٥",4))
        assertNull(parseFxDecimal("1.23456",4))
        val old=c.quote(100,"USD","YER")!!
        val next=c.setRate("USD",540L*FX_RATE_SCALE,123)!!
        assertEquals(535_00L,old.targetMinor)
        assertEquals(540_00L,next.quote(100,"USD","YER")!!.targetMinor)
        assertEquals(2,next.rate("USD")!!.revision)
        assertTrue(next.extends(c))
        assertFalse(c.extends(next))
        assertEquals(next,CurrencyCatalogCodec.decode(CurrencyCatalogCodec.encode(next)))
        assertNull(next.setRate("YER",500L,1))
        assertNull(next.setRate("USD",0,1))
        assertNull(next.quote(Long.MAX_VALUE,"USD","YER"))
        assertNull(next.quote(0,"USD","YER"))
    }

    @Test fun customCurrencyAndRejectDuplicate() {
        val c=CurrencyCatalog()
        val eur=CurrencyDefinition("EUR","يورو","€","سنت",100)
        val custom=c.add(eur)!!
        assertNull(custom.add(eur))
        assertNull(custom.quote(100,"EUR","YER"))
        val updated=custom.setRate("EUR",600_0000,1)!!
        assertEquals(60_000L,updated.quote(100,"EUR","YER")!!.targetMinor)
        assertEquals(updated,CurrencyCatalogCodec.decode(CurrencyCatalogCodec.encode(updated)))
        assertNull(custom.add(eur.copy(code="ABC",minorPerMajor=3)))
    }

    @Test fun personalDurableAndLegacyUnits() {
        val store=Memory()
        val repo=PersonalRepository(store)
        assertTrue(repo.post("income",PersonalKind.INCOME,1000,""))
        val original=repo.totals
        val old=repo.exportBackup()
        store.writable=false
        assertFalse(repo.updateCurrencyRate("SAR",145L*FX_RATE_SCALE))
        assertEquals(140L*FX_RATE_SCALE,repo.currencyCatalog.rate("SAR")!!.scaled)
        store.writable=true
        assertTrue(repo.updateCurrencyRate("SAR",145L*FX_RATE_SCALE))
        val reopened=PersonalRepository(store)
        assertEquals(original,reopened.totals)
        assertEquals(1000L,reopened.parseAmount("1000"))
        assertEquals(145L*FX_RATE_SCALE,reopened.currencyCatalog.rate("SAR")!!.scaled)
        assertFalse(reopened.acceptSync(reopened.exportBackup(),old,false))
        val restored=PersonalRepository(Memory())
        assertTrue(restored.restoreEmpty(reopened.exportBackup()))
        assertEquals(reopened.currencyCatalog,restored.currencyCatalog)
        assertEquals(original,restored.totals)
        val modern=PersonalRepository(Memory())
        val identity=PersonalIdentity("أحمد","محمد","علي","سالم",PersonalOccupation.WORKER)
        assertTrue(modern.setup(identity,"770000000",PersonalCurrency.USD,15050))
        assertTrue(modern.updateCurrencyRate("USD",540L*FX_RATE_SCALE))
        val modernRestored=PersonalRepository(Memory())
        assertTrue(modernRestored.restoreEmpty(modern.exportBackup()))
        assertEquals(modern.profile,modernRestored.profile)
        assertEquals(PersonalCurrency.USD,modernRestored.currency)
        assertEquals(15050L,modernRestored.totals.cash)
        assertEquals(0L,modernRestored.totals.income)
    }

    @Test fun asyncCurrencySave() = kotlinx.coroutines.test.runTest {
        var raw:String?=null
        var writable=true
        val store=object:PersonalAsyncStore {
            override suspend fun compareAndSet(expected:String?,next:String):Boolean {
                if(!writable || expected!=raw)return false
                raw=next;return true
            }
        }
        val repo=PersonalRepository.openAsync(PersonalStoreSession(store,null))
        assertTrue(repo.perform { setup("مستخدم",PersonalCurrency.YER,100_00) })
        writable=false
        assertFalse(repo.perform { updateCurrencyRate("USD",540L*FX_RATE_SCALE) })
        assertEquals(535L*FX_RATE_SCALE,repo.currencyCatalog.rate("USD")!!.scaled)
        writable=true
        assertTrue(repo.perform { updateCurrencyRate("USD",540L*FX_RATE_SCALE) })
        val new=PersonalRepository.openAsync(PersonalStoreSession(store,raw))
        assertEquals(540L*FX_RATE_SCALE,new.currencyCatalog.rate("USD")!!.scaled)
        assertEquals(100_00L,new.totals.cash)
    }

    @Test fun businessBalancesPermissionsAndRestore() {
        val store=Memory()
        val repo=BusinessRepository(store)
        assertTrue(repo.postCash("opening",BusinessRepository.CashKind.CAPITAL_DEPOSIT,100_00,"رصيد"))
        val old=repo.exportBusinessBackup()
        val journal=repo.cashJournal()
        store.writable=false
        assertFalse(repo.updateCurrencyRate("USD",540L*FX_RATE_SCALE))
        store.writable=true
        repo.selectDemoRole(DemoRole.CASHIER)
        assertFalse(repo.updateCurrencyRate("USD",540L*FX_RATE_SCALE))
        repo.selectDemoRole(DemoRole.OWNER)
        assertTrue(repo.updateCurrencyRate("USD",540L*FX_RATE_SCALE))
        val reopened=BusinessRepository(store)
        assertEquals(100_00L,reopened.cashBalance)
        assertEquals(journal,reopened.cashJournal())
        assertEquals(540L*FX_RATE_SCALE,reopened.currencyCatalog.rate("USD")!!.scaled)
        assertFalse(reopened.acceptSync(reopened.exportBusinessBackup(),old,false))
        val restored=BusinessRepository(Memory())
        assertTrue(restored.restoreBusinessBackupIntoEmpty(reopened.exportBusinessBackup()))
        assertEquals(reopened.currencyCatalog,restored.currencyCatalog)
        assertEquals(reopened.cashBalance,restored.cashBalance)
        assertEquals(5,restored.currencyLinks().size)
    }
}
