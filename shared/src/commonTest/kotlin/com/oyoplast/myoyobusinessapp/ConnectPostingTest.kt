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

    @Test fun netInvoiceAllocatesFreeUnitsWithExactLineTotal(){
        for(sale in listOf(true,false)){
            val store=Store()
            val repo=BusinessRepository(store)
            val type=if(sale)Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
            assertTrue(repo.addContact(Contact("c","طرف","700000002",type,0)))
            assertTrue(repo.addProduct(Product("p","أكياس","001",100,5000000,if(sale)4.0 else 0.0,"عام","كيس")))
            val line=record(if(sale)"sale" else "buy").replace("OYO1","OYO2")
                .replace("100000","99999")+"\t1\t1"
            val doc=assertNotNull(ConnectPosting.parse(line))
            assertTrue(doc.postBusiness(repo,cash,"c"))
            assertEquals(9999900L,repo.contacts.single().balance)
            assertEquals(if(sale)1.0 else 3.0,repo.products.single().stockQuantity)
            assertEquals(repo.exportBusinessBackup(),BusinessRepository(store).exportBusinessBackup())
            assertFalse(doc.postBusiness(repo,cash,"c"))
        }
    }
    @Test fun assignedRoleCannotSelectOwner(){
        val r=BusinessRepository(Store())
        r.applyVerifiedRole(DemoRole.PURCHASER)
        assertFails {r.selectDemoRole(DemoRole.OWNER)}
        assertFalse(r.canPerform(BusinessAction.SALE))
        assertTrue(r.canPerform(BusinessAction.PURCHASE))
        assertFails {r.exportBusinessBackup()}
    }
    @Test fun bothLedgersPostAndReverseOnlyOnce(){
        val id="OC:00000000-0000-4000-8000-000000000001:00000000-0000-4000-8000-000000000003"
        val a=BusinessRepository(Store())
        assertTrue(a.addContact(Contact("c","طرف","700000002",Contact.ContactType.CUSTOMER,10000000L)))
        val receipt=assertNotNull(ConnectPosting.parse(record("receive")))
        assertTrue(receipt.postBusiness(a,cash,"c"))
        assertEquals(7500000L,a.contacts.single().balance)
        assertFalse(a.reverseConnect(id,"reverse",20000))
        assertTrue(a.reverseConnect(id,"reverse",25000))
        assertFalse(a.reverseConnect(id,"reverse",25000))
        assertEquals(10000000L,a.contacts.single().balance)
        assertEquals(0L,a.cashBalance)
        assertTrue(BusinessRepository(Store()).restoreBusinessBackupIntoEmpty("OYO-SYNC-1|business|2|"+a.exportBusinessBackup()))
        val p=PersonalRepository(Store())
        assertTrue(p.post("cash",PersonalKind.INCOME,25000,"راتب"))
        assertTrue(p.addDebt("due","طرف","700000002",true,100000,"","",0,false))
        val pay=assertNotNull(ConnectPosting.parse(record("pay","personal")))
        assertTrue(pay.postPersonal(p,"due","MAIN"))
        assertEquals(75000L,p.debtBalance("due"))
        assertTrue(p.reverseConnect(id,"reverse",25000))
        assertFalse(p.reverseConnect(id,"reverse",25000))
        assertEquals(100000L,p.debtBalance("due"))
        assertEquals(25000L,p.totals.cash)
        assertEquals(100000L,p.debtOriginal("due"))
        assertTrue(PersonalRepository(Store()).restoreEmpty(p.exportBackup()))
    }
}
