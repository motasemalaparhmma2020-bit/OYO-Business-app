package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import kotlin.test.*

class CurrencyVoucherTest {
    private class Store:BusinessStore {
        var raw:String?=null
        var writable=true
        override fun load()=raw
        override fun compareAndSet(expected:String?,next:String):Boolean {
            if(!writable||raw!=expected)return false
            raw=next;return true
        }
    }
    @Test fun personalReceiptAndPaymentNoIncomeExpense() {
        val store=Store();val r=PersonalRepository(store)
        assertTrue(r.setup("مثال",PersonalCurrency.YER,1_000_00))
        assertTrue(r.addDebt("1","أحمد","",false,50_000_00,"","",0,false))
        assertTrue(r.addDebt("2","محمد","",true,50_000_00,"","",0,false))
        assertTrue(r.postCurrencyCash("1","SAR",CurrencyCashKind.OPENING,100_00,""))
        assertTrue(r.settleCurrencyDebt("2","1","USD",20_00,535L*FX_RATE_SCALE,"تحصيل"))
        assertTrue(r.settleCurrencyDebt("3","2","SAR",25_00,140L*FX_RATE_SCALE,"سداد"))
        assertEquals(39_300_00L,r.debtBalance("1"))
        assertEquals(46_500_00L,r.debtBalance("2"))
        assertEquals(20_00L,r.currencyCash.balance("USD").amount)
        assertEquals(75_00L,r.currencyCash.balance("SAR").amount)
        assertEquals(0L,r.totals.income);assertEquals(0L,r.totals.expense)
        assertEquals(1_000_00L,r.totals.cash)
        assertEquals(0L,r.currencyCash.balance("USD").income)
        assertEquals(0L,r.currencyCash.balance("SAR").expense)
        assertTrue(r.settleDebt("3","2",100_00,"MAIN","سداد محلي"))
        assertEquals(46_400_00L,r.debtBalance("2"))
        val reopened=PersonalRepository(store)
        assertEquals(r.totals,reopened.totals)
        assertEquals(r.currencyCash,reopened.currencyCash)
        val restored=PersonalRepository(Store())
        assertTrue(restored.restoreEmpty(r.exportBackup()))
        assertEquals(r.currencyCash,restored.currencyCash)
    }
    @Test fun customRateUnchangedAndDuplicateBlocked() {
        val store=Store();val r=PersonalRepository(store)
        assertTrue(r.setup("مثال",PersonalCurrency.YER,0))
        assertTrue(r.addDebt("1","أحمد","",false,60_000_00,"","",0,false))
        assertTrue(r.settleCurrencyDebt("1","1","USD",100_00,540L*FX_RATE_SCALE,""))
        assertEquals(6_000_00L,r.debtBalance("1"))
        assertEquals(535L*FX_RATE_SCALE,r.currencyCatalog.rate("USD")!!.scaled)
        assertFalse(r.settleCurrencyDebt("1","1","USD",1_00,535L*FX_RATE_SCALE,"مكرر"))
        assertFalse(r.settleCurrencyDebt("2","1","USD",12_00,535L*FX_RATE_SCALE,"زيادة"))
        assertTrue(r.updateCurrencyRate("USD",550L*FX_RATE_SCALE))
        assertEquals(540L*FX_RATE_SCALE,r.currencyCash.movements.single().rate)
        assertEquals(6_000_00L,PersonalRepository(store).debtBalance("1"))
        val stale=PersonalRepository(store)
        assertTrue(r.settleCurrencyDebt("2","1","USD",1_00,550L*FX_RATE_SCALE,""))
        assertFalse(stale.settleCurrencyDebt("3","1","USD",1_00,550L*FX_RATE_SCALE,""))
    }
    @Test fun legacyUnitsAndNonYemeniBase() {
        val legacy=PersonalRepository(Store())
        assertTrue(legacy.addDebt("1","أحمد","",false,1000,"","",0,false))
        assertTrue(legacy.settleCurrencyDebt("1","1","SAR",100,140L*FX_RATE_SCALE,""))
        assertEquals(860L,legacy.debtBalance("1"))
        assertFalse(legacy.settleCurrencyDebt("2","1","SAR",1,140L*FX_RATE_SCALE,"كسور غير مدعومة"))
        val p=PersonalRepository(Store())
        assertTrue(p.setup("مثال",PersonalCurrency.SAR,0))
        assertTrue(p.addDebt("d","محمد","",false,100_00,"","",0,false))
        assertTrue(p.settleCurrencyDebt("1","d","YER",1400_00,FX_RATE_SCALE,""))
        assertEquals(90_00L,p.debtBalance("d"))
        assertTrue(p.updateCurrencyRate("SAR",150L*FX_RATE_SCALE))
        assertEquals(90_00L,p.debtBalance("d"))
    }
    @Test fun businessReceiptAndPaymentDoubleEntry() {
        val store=Store();val r=BusinessRepository(store)
        assertTrue(r.addContact(Contact("c","عميل","",Contact.ContactType.CUSTOMER,100_000_00)))
        assertTrue(r.addContact(Contact("s","مورد","",Contact.ContactType.SUPPLIER,100_000_00)))
        assertTrue(r.postCurrencyCash("1","USD",CurrencyCashKind.OPENING,100_00,""))
        assertTrue(r.postCurrencyVoucher("2","c",true,"SAR",100_00,140L*FX_RATE_SCALE,"تحصيل"))
        assertTrue(r.postCurrencyVoucher("3","s",false,"USD",25_00,540L*FX_RATE_SCALE,"سداد"))
        assertEquals(86_000_00L,r.contacts.first{it.id=="c"}.balance)
        assertEquals(86_500_00L,r.contacts.first{it.id=="s"}.balance)
        assertEquals(75_00L,r.currencyCash.balance("USD").amount)
        assertEquals(100_00L,r.currencyCash.balance("SAR").amount)
        assertEquals(0L,r.cashBalance)
        val ac=r.accountingEngine.getAccounts().associateBy{it.id}
        assertEquals(125_00L,ac.getValue(AccountingEngine.ACC_FX_GAIN).balance)
        assertEquals(86_000_00L,ac.getValue(AccountingEngine.ACC_CUSTOMERS).balance)
        assertEquals(86_500_00L,ac.getValue(AccountingEngine.ACC_SUPPLIERS).balance)
        assertTrue(r.accountingEngine.financialReport().trialBalanced)
        assertTrue(r.accountingEngine.financialReport().positionBalanced)
        assertEquals(r.currencyCash,BusinessRepository(store).currencyCash)
        val restored=BusinessRepository(Store())
        assertTrue(restored.restoreBusinessBackupIntoEmpty(r.exportBusinessBackup()))
        assertEquals(r.contacts,restored.contacts)
        assertEquals(r.accountingEngine.financialReport(),restored.accountingEngine.financialReport())
    }
    @Test fun rejectedOverpaymentInsufficientCashWrongPartyAndStoreFailure() {
        val store=Store();val r=BusinessRepository(store)
        assertTrue(r.addContact(Contact("s","مورد","",Contact.ContactType.SUPPLIER,20_000_00)))
        assertTrue(r.postCurrencyCash("1","SAR",CurrencyCashKind.OPENING,50_00,""))
        val before=r.exportBusinessBackup()
        assertFalse(r.postCurrencyVoucher("2","s",false,"SAR",51_00,140L*FX_RATE_SCALE,"نقد غير كاف"))
        assertFalse(r.postCurrencyVoucher("2","s",true,"SAR",1_00,140L*FX_RATE_SCALE,"طرف غير صحيح"))
        assertFalse(r.postCurrencyVoucher("2","s",false,"SAR",10_00,0L,"سعر غير صحيح"))
        assertFalse(r.postCurrencyVoucher("2","s",false,"SAR",10_00,10_000L*FX_RATE_SCALE,"تجاوز الدين"))
        store.writable=false
        assertFalse(r.postCurrencyVoucher("2","s",false,"SAR",10_00,140L*FX_RATE_SCALE,"فشل التخزين"))
        assertEquals(before,r.exportBusinessBackup())
        store.writable=true
        assertTrue(r.postCurrencyVoucher("2","s",false,"SAR",10_00,140L*FX_RATE_SCALE,""))
        assertFalse(r.postCurrencyVoucher("2","s",false,"SAR",10_00,140L*FX_RATE_SCALE,"مكرر"))
    }
    @Test fun asyncOfflineCommitAndFailure()=kotlinx.coroutines.test.runTest {
        var raw:String?=null;var writable=true
        val store=object:PersonalAsyncStore {
            override suspend fun compareAndSet(expected:String?,next:String):Boolean {
                if(!writable||raw!=expected)return false
                raw=next;return true
            }
        }
        val r=PersonalRepository.openAsync(PersonalStoreSession(store,null))
        assertTrue(r.perform{setup("مثال",PersonalCurrency.YER,0)})
        assertTrue(r.perform{addDebt("1","أحمد","",false,20_000_00,"","",0,false)})
        writable=false
        assertFalse(r.perform{settleCurrencyDebt("1","1","SAR",10_00,140L*FX_RATE_SCALE,"")})
        assertEquals(20_000_00L,r.debtBalance("1"))
        writable=true
        assertTrue(r.perform{settleCurrencyDebt("1","1","SAR",10_00,140L*FX_RATE_SCALE,"")})
        val reopened=PersonalRepository.openAsync(PersonalStoreSession(store,raw))
        assertEquals(18_600_00L,reopened.debtBalance("1"))
        assertEquals(10_00L,reopened.currencyCash.balance("SAR").amount)
    }
    @Test fun historicalCodecAndTamperedEquivalentRejected() {
        val store=Store();val r=BusinessRepository(store)
        assertTrue(r.addContact(Contact("c","عميل","",Contact.ContactType.CUSTOMER,20_000_00)))
        assertTrue(r.postCurrencyCash("1","USD",CurrencyCashKind.OPENING,10_00,""))
        val old=r.exportBusinessBackup()
        assertTrue(BusinessSnapshotCodec.decode(old).currencyCash.movements.single().settlement==null)
        assertTrue(r.postCurrencyVoucher("2","c",true,"SAR",10_00,140L*FX_RATE_SCALE,""))
        val snap=BusinessSnapshotCodec.decode(r.exportBusinessBackup())
        val m=snap.currencyCash.movements.last()
        val bad=m.copy(settlement=m.settlement!!.copy(baseAmount=1))
        val corrupted=snap.copy(currencyCash=CurrencyCashBook(snap.currencyCash.movements.dropLast(1)+bad))
        assertFalse(BusinessRepository(Store()).restoreBusinessBackupIntoEmpty(BusinessSnapshotCodec.encode(corrupted)))
    }
    @Test fun permissionsAndClosedPeriod() {
        var now=1_800_000_000_000L
        val r=BusinessRepository(Store()){now}
        assertTrue(r.addContact(Contact("c","عميل","",Contact.ContactType.CUSTOMER,30_000_00)))
        assertTrue(r.addContact(Contact("s","مورد","",Contact.ContactType.SUPPLIER,30_000_00)))
        assertTrue(r.postCurrencyCash("1","SAR",CurrencyCashKind.OPENING,50_00,""))
        r.selectDemoRole(DemoRole.CASHIER)
        assertFalse(r.postCurrencyVoucher("2","s",false,"SAR",10_00,140L*FX_RATE_SCALE,""))
        assertTrue(r.postCurrencyVoucher("2","c",true,"SAR",10_00,140L*FX_RATE_SCALE,""))
        r.selectDemoRole(DemoRole.OWNER)
        assertTrue(r.postCurrencyCash("income","USD",CurrencyCashKind.INCOME,100,"دخل فعلي"))
        assertTrue(r.closeFinancialPeriod(now))
        assertFalse(r.postCurrencyVoucher("3","s",false,"SAR",10_00,140L*FX_RATE_SCALE,""))
        now++
        assertTrue(r.postCurrencyVoucher("3","s",false,"SAR",10_00,140L*FX_RATE_SCALE,""))
        assertTrue(r.accountingEngine.financialReport().trialBalanced)
    }
}
