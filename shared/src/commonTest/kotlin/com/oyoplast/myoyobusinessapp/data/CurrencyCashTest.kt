package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.reportAt
import com.oyoplast.myoyobusinessapp.engine.periodIncome
import kotlin.test.*

class CurrencyCashTest {
    private class Memory : BusinessStore {
        var raw:String?=null
        var writable=true
        override fun load()=raw
        override fun compareAndSet(expected:String?,next:String):Boolean {
            if(!writable || raw!=expected)return false
            raw=next;return true
        }
    }
    @Test fun personalDefaultAccountsAndIndependentBalances() {
        val store=Memory()
        val repo=PersonalRepository(store)
        assertTrue(repo.setup("أحمد",PersonalCurrency.YER,1_000_00))
        assertEquals(setOf("YER","SAR","USD"),repo.currencyLinks().map{it.code}.toSet())
        assertEquals(0L,repo.currencyCash.balance("USD").amount)
        assertTrue(repo.postCurrencyCash("1","USD",CurrencyCashKind.OPENING,100_00,"رصيد"))
        assertFalse(repo.postCurrencyCash("2","USD",CurrencyCashKind.OPENING,1_00,"تكرار"))
        assertTrue(repo.postCurrencyCash("2","USD",CurrencyCashKind.INCOME,20_00,"دخل"))
        assertTrue(repo.postCurrencyCash("3","USD",CurrencyCashKind.EXPENSE,10_00,"مصروف"))
        assertTrue(repo.postCurrencyCash("4","SAR",CurrencyCashKind.OPENING,50_00,"رصيد"))
        assertFalse(repo.postCurrencyCash("5","SAR",CurrencyCashKind.EXPENSE,51_00,"تجاوز"))
        assertFalse(repo.postCurrencyCash("4","SAR",CurrencyCashKind.INCOME,100,"مكرر"))
        assertFalse(repo.postCurrencyCash("5","YER",CurrencyCashKind.INCOME,100,"تكرار الدفتر"))
        assertEquals(110_00L,repo.currencyCash.balance("USD").amount)
        assertEquals(20_00L,repo.currencyCash.balance("USD").income)
        assertEquals(10_00L,repo.currencyCash.balance("USD").expense)
        assertEquals(50_00L,repo.currencyCash.balance("SAR").amount)
        assertEquals(1_000_00L,repo.totals.cash)
        assertEquals(0L,repo.totals.income)
        val original=repo.currencyCash.movements.toList()
        assertTrue(repo.updateCurrencyRate("USD",540L*FX_RATE_SCALE))
        assertEquals(original,repo.currencyCash.movements)
        assertEquals(535L*FX_RATE_SCALE,repo.currencyCash.movements.first().rate)
        val reopened=PersonalRepository(store)
        assertEquals(repo.currencyCash,reopened.currencyCash)
        val restored=PersonalRepository(Memory())
        assertTrue(restored.restoreEmpty(repo.exportBackup()))
        assertEquals(repo.currencyCash,restored.currencyCash)
        assertEquals(repo.totals,restored.totals)
    }
    @Test fun legacyAndNonYemeniBase() {
        val legacyStore=Memory()
        val legacy=PersonalRepository(legacyStore)
        assertTrue(legacy.post("1",PersonalKind.INCOME,5000,"دخل قديم"))
        val snapshot=legacy.exportBackup()
        assertTrue(legacy.postCurrencyCash("1","SAR",CurrencyCashKind.OPENING,10_00,"رصيد"))
        assertEquals(5000L,legacy.totals.cash)
        assertEquals("5,000 ر.ي",legacy.money(legacy.totals.cash))
        val reopened=PersonalRepository(legacyStore)
        assertEquals(5000L,reopened.totals.cash)
        assertFalse(reopened.acceptSync(reopened.exportBackup(),snapshot,false))
        val sar=PersonalRepository(Memory())
        assertTrue(sar.setup("مالك",PersonalCurrency.SAR,12_50))
        assertTrue(sar.postCurrencyCash("a","YER",CurrencyCashKind.OPENING,200_00,""))
        assertFalse(sar.postCurrencyCash("b","SAR",CurrencyCashKind.INCOME,100,""))
        assertEquals(setOf("YER","SAR","USD"),sar.currencyLinks().map{it.code}.toSet())
        assertEquals(12_50L,sar.totals.cash)
        assertEquals(200_00L,sar.currencyCash.balance("YER").amount)
    }
    @Test fun businessDoubleEntryAndHistoricalCost() {
        var now=1_800_000_000_000L
        val store=Memory()
        val repo=BusinessRepository(store){now}
        assertTrue(repo.postCash("old",BusinessRepository.CashKind.CAPITAL_DEPOSIT,1000_00,"رصيد"))
        assertEquals(setOf("YER","SAR","USD"),repo.currencyLinks().map{it.code}.toSet())
        assertTrue(repo.postCurrencyCash("1","USD",CurrencyCashKind.OPENING,100_00,"رصيد"))
        val before=repo.accountingEngine.financialReport()
        assertEquals(5_450_000L,before.assets)
        assertEquals(0L,before.netProfit)
        now++
        assertTrue(repo.updateCurrencyRate("USD",540L*FX_RATE_SCALE))
        assertEquals(before,repo.accountingEngine.financialReport())
        now++
        assertTrue(repo.postCurrencyCash("2","USD",CurrencyCashKind.EXPENSE,25_00,"مصروف"))
        val b=repo.currencyCash.balance("USD")
        assertEquals(75_00L,b.amount)
        assertEquals(4_012_500L,b.carrying)
        val accounts=repo.accountingEngine.getAccounts().associateBy{it.id}
        assertEquals(b.carrying,accounts.getValue(AccountingEngine.ACC_CASH_USD).balance)
        assertEquals(12_500L,accounts.getValue(AccountingEngine.ACC_FX_GAIN).balance)
        assertEquals(1_350_000L,accounts.getValue(AccountingEngine.ACC_EXPENSES).balance)
        assertEquals(-1_337_500L,repo.accountingEngine.financialReport().netProfit)
        assertEquals(1000_00L,repo.cashBalance)
        assertTrue(repo.accountingEngine.financialReport().trialBalanced)
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertTrue(repo.accountingEngine.reportAt(now).positionBalanced)
        assertEquals(-1_337_500L,repo.accountingEngine.periodIncome(now,now).netProfit)
        assertFalse(repo.postCurrencyCash("3","USD",CurrencyCashKind.EXPENSE,76_00,"تجاوز"))
        assertFalse(repo.postCurrencyCash("2","USD",CurrencyCashKind.INCOME,100,"تكرار"))
        assertTrue(repo.auditBusiness().none{it.severity==AuditSeverity.ERROR})
        val snapshot=repo.exportBusinessBackup()
        val restored=BusinessRepository(Memory())
        assertTrue(restored.restoreBusinessBackupIntoEmpty(snapshot))
        assertEquals(repo.currencyCash,restored.currencyCash)
        assertEquals(repo.accountingEngine.financialReport(),restored.accountingEngine.financialReport())
        now++
        assertTrue(repo.closeFinancialPeriod(now))
        assertEquals(0L,repo.accountingEngine.financialReport().netProfit)
        assertFalse(repo.postCurrencyCash("3","USD",CurrencyCashKind.INCOME,100,"فترة مغلقة"))
        now++
        assertTrue(repo.postCurrencyCash("3","SAR",CurrencyCashKind.CAPITAL,10_00,"رأس مال"))
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
    }
    @Test fun realizedLossAndCompleteWithdrawal() {
        val repo=BusinessRepository(Memory())
        assertTrue(repo.postCurrencyCash("1","USD",CurrencyCashKind.OPENING,100_00,""))
        assertTrue(repo.updateCurrencyRate("USD",530L*FX_RATE_SCALE))
        assertTrue(repo.postCurrencyCash("2","USD",CurrencyCashKind.WITHDRAWAL,100_00,""))
        assertEquals(0L,repo.currencyCash.balance("USD").amount)
        assertEquals(0L,repo.currencyCash.balance("USD").carrying)
        val accounts=repo.accountingEngine.getAccounts().associateBy{it.id}
        assertEquals(0L,accounts.getValue(AccountingEngine.ACC_CASH_USD).balance)
        assertEquals(500_00L,accounts.getValue(AccountingEngine.ACC_FX_LOSS).balance)
        assertTrue(repo.accountingEngine.financialReport().positionBalanced)
        assertFalse(repo.postCurrencyCash("3","USD",CurrencyCashKind.OPENING,100,""))
    }
    @Test fun failedAndStaleWritesAndTamper() {
        val store=Memory()
        val repo=BusinessRepository(store)
        val stale=BusinessRepository(store)
        store.writable=false
        assertFalse(repo.postCurrencyCash("1","SAR",CurrencyCashKind.OPENING,10_00,""))
        assertTrue(repo.currencyCash.movements.isEmpty())
        store.writable=true
        assertTrue(repo.postCurrencyCash("1","SAR",CurrencyCashKind.OPENING,10_00,""))
        assertFalse(stale.postCurrencyCash("2","SAR",CurrencyCashKind.OPENING,10_00,""))
        val snapshot=BusinessSnapshotCodec.decode(repo.exportBusinessBackup())
        val forged=snapshot.copy(currencyCash=snapshot.currencyCash.copy(movements=snapshot.currencyCash.movements.map{it.copy(amount=20_00)}))
        val target=BusinessRepository(Memory())
        assertFalse(target.restoreBusinessBackupIntoEmpty(BusinessSnapshotCodec.encode(forged)))
        val missing=snapshot.copy(journal=emptyList())
        assertFalse(target.restoreBusinessBackupIntoEmpty(BusinessSnapshotCodec.encode(missing)))
        repo.selectDemoRole(DemoRole.CASHIER)
        assertFalse(repo.postCurrencyCash("3","SAR",CurrencyCashKind.INCOME,100,""))
    }
    @Test fun asyncDurableAndOpeningOnlyOnce() = kotlinx.coroutines.test.runTest {
        var raw:String?=null
        var writable=true
        val store=object:PersonalAsyncStore {
            override suspend fun compareAndSet(expected:String?,next:String):Boolean {
                if(!writable || raw!=expected)return false
                raw=next;return true
            }
        }
        val repo=PersonalRepository.openAsync(PersonalStoreSession(store,null))
        assertTrue(repo.perform{setup("أحمد",PersonalCurrency.YER,0)})
        writable=false
        assertFalse(repo.perform{postCurrencyCash("1","USD",CurrencyCashKind.OPENING,100_00,"")})
        assertTrue(repo.currencyCash.movements.isEmpty())
        writable=true
        assertTrue(repo.perform{postCurrencyCash("1","USD",CurrencyCashKind.OPENING,100_00,"")})
        assertFalse(repo.perform{postCurrencyCash("2","USD",CurrencyCashKind.OPENING,100_00,"")})
        val reopened=PersonalRepository.openAsync(PersonalStoreSession(store,raw))
        assertEquals(100_00L,reopened.currencyCash.balance("USD").amount)
    }
}
