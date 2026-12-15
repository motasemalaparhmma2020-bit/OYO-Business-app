package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.engine.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class ConnectPostingTest {
    private class Store : BusinessStore {
        var saved:String?=null
        var fail=false
        override fun load()=saved
        override fun compareAndSet(expected:String?, next:String):Boolean {
            if(fail || expected!=saved)return false
            saved=next
            return true
        }
    }
    private fun record(kind:String, scope:String="shop", owner:String="1"):String {
        val invoice=kind=="sale"||kind=="buy"
        val key=if(invoice)"2" else "3"
        val base="00000000-0000-4000-8000-00000000000"
        return listOf("OYO1",base+owner,base+key,"+967700000001",scope,"+967700000002","طرف",kind,
            if(invoice)"100000" else "25000","YER","1700000000000").joinToString("\t")+
            if(invoice)"\tcredit\t\t1\tأكياس\t2\t50000" else "\tjaib\t12345678\t0"
    }
    private val cash=BusinessRepository.FundsAccount.CASH
    @Test fun bothSidesPostOnceAndKeepBalancesAfterRestart() {
        for(sale in listOf(true,false)){
            val store=Store()
            val r=BusinessRepository(store)
            val type=if(sale)Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
            assertTrue(r.addContact(Contact("c","طرف","700000002",type,0)))
            assertTrue(r.addProduct(Product("p","أكياس","001",3000000,5000000,if(sale)2.0 else 0.0,"عام","كيس")))
            if(!sale)assertTrue(r.postCash("capital",BusinessRepository.CashKind.CAPITAL_DEPOSIT,10000000,"تمويل"))
            val inv=ConnectPosting.parse(record(if(sale)"sale" else "buy"))!!
            val payment=ConnectPosting.parse(record(if(sale)"receive" else "pay"))!!
            assertFalse(payment.postBusiness(r,cash,"c"))
            assertTrue(inv.postBusiness(r,cash,"c"))
            assertFalse(inv.postBusiness(r,cash,"c"))
            assertEquals(if(sale)0.0 else 2.0,r.products.single().stockQuantity)
            val profit=r.accountingEngine.financialReport().netProfit
            val before=store.saved
            store.fail=true
            assertFalse(payment.postBusiness(r,cash,"c"))
            assertEquals(before,store.saved)
            store.fail=false
            assertFalse(payment.postBusiness(r,cash,"wrong"))
            r.selectDemoRole(DemoRole.CASHIER)
            assertFalse(payment.postBusiness(r,cash,"c"))
            r.selectDemoRole(DemoRole.OWNER)
            assertTrue(payment.postBusiness(r,cash,"c"))
            val copy=BusinessRepository(store)
            assertFalse(payment.postBusiness(copy,cash,"c"))
            assertEquals(7500000L,copy.contacts.single().balance)
            assertEquals(profit,copy.accountingEngine.financialReport().netProfit)
            assertTrue(copy.auditBusiness().none { it.severity==AuditSeverity.ERROR })
            assertTrue(BusinessRepository(Store()).restoreBusinessBackupIntoEmpty(copy.exportBusinessBackup()))
        }
    }
    @Test fun personalRepaymentIsNotAnExpense() {
        val store=Store()
        val r=PersonalRepository(store)
        assertTrue(r.post("1",PersonalKind.INCOME,100000,""))
        val buy=ConnectPosting.parse(record("buy","personal"))!!
        assertTrue(buy.postPersonal(r,"","MAIN"))
        assertFalse(ConnectPosting.parse(record("pay","personal","4"))!!.postPersonal(r,buy.id,"MAIN"))
        val pay=ConnectPosting.parse(record("pay","personal"))!!
        assertTrue(pay.postPersonal(r,buy.id,"MAIN"))
        assertFalse(pay.postPersonal(PersonalRepository(store),buy.id,"MAIN"))
        assertEquals(75000L,r.totals.owed)
        assertEquals(75000L,r.totals.cash)
        assertEquals(0L,r.totals.expense)
    }
    @Test fun rejectsBadUnitsTotalsAndAmbiguousMatches(){
        assertNull(ConnectPosting.parse(record("pay").replace("YER","USD")))
        assertNull(ConnectPosting.parse(record("sale").replace("50000","50001")))
        val r=BusinessRepository(Store())
        for(i in 1..2)assertTrue(r.addContact(Contact(i.toString(),"طرف","700000002",Contact.ContactType.CUSTOMER,0)))
        assertNull(ConnectPosting.parse(record("receive"))!!.contact(r))
    }
}
