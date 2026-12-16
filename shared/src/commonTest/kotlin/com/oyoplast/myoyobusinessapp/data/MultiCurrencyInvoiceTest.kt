package com.oyoplast.myoyobusinessapp.data
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.*
import kotlin.test.*

class MultiCurrencyInvoiceTest {
    private class Store:BusinessStore{
        var raw:String?=null;var write=true
        override fun load()=raw
        override fun compareAndSet(expected:String?,next:String):Boolean{if(!write||raw!=expected)return false;raw=next;return true}
    }
    private fun setup(s:Store):BusinessRepository {
        val r=BusinessRepository(s)
        assertTrue(r.addProduct(Product("p","صنف","",1000_00,5350_00,10.0,"عام","حبة")))
        assertTrue(r.addProduct(Product("q","صنف ثان","",500_00,1400_00,10.0,"عام","حبة")))
        assertTrue(r.addContact(Contact("c","عميل","",Contact.ContactType.CUSTOMER,0)))
        assertTrue(r.addContact(Contact("s","مورد","",Contact.ContactType.SUPPLIER,0)))
        return r
    }
    private fun line(id:String="p",q:Double=2.0,price:Long=10_00)=InvoiceItem(id,id,q,price,invoiceNativeTotal(q,price)!!)
    @Test fun dollarPartialSaleStockDebtCashAndReload(){
        val s=Store();val r=setup(s)
        assertTrue(r.processCurrencyInvoice(true,"c",listOf(line()),5_00,0,"USD",535L*FX_RATE_SCALE))
        val d=r.invoices.last();val t=r.invoiceCurrency(d.id)!!
        assertEquals(20_00L,t.total);assertEquals(5_00L,t.paid);assertEquals(15_00L,r.invoiceDebt(d.id)!!.native)
        assertEquals(10_700_00L,d.totalAmount);assertEquals(2675_00L,d.paidAmount)
        assertEquals(8025_00L,r.contacts.first{it.id=="c"}.balance)
        assertEquals(0L,r.baseContactBalance("c"))
        assertEquals(5_00L,r.currencyCash.balance("USD").amount)
        assertEquals(8.0,r.products.first{it.id=="p"}.stockQuantity)
        assertEquals(8_000_00L,r.products.first{it.id=="p"}.inventoryValue)
        assertEquals(r.invoiceDebt(d.id),BusinessRepository(s).invoiceDebt(d.id))
        assertTrue(r.accountingEngine.financialReport().positionBalanced)
        assertTrue(r.auditBusiness().none{it.severity==AuditSeverity.ERROR})
    }
    @Test fun saudiPurchaseTwoItemsPartialAndPayment(){
        val s=Store();val r=setup(s)
        assertTrue(r.postCurrencyCash("opening","SAR",CurrencyCashKind.OPENING,100_00,""))
        assertTrue(r.processCurrencyInvoice(false,"s",listOf(line(price=20_00),line("q",1.0,10_00)),10_00,0,"SAR",140L*FX_RATE_SCALE))
        val d=r.invoices.last()
        assertEquals(50_00L,r.invoiceCurrency(d.id)!!.total)
        assertEquals(40_00L,r.invoiceDebt(d.id)!!.native)
        assertEquals(5600_00L,r.contacts.first{it.id=="s"}.balance)
        assertEquals(90_00L,r.currencyCash.balance("SAR").amount)
        assertEquals(12.0,r.products.first{it.id=="p"}.stockQuantity)
        assertEquals(15600_00L,r.products.first{it.id=="p"}.inventoryValue)
        assertTrue(r.settleNativeInvoice("later",d.id,40_00,145L*FX_RATE_SCALE,"سداد"))
        assertEquals(0L,r.invoiceDebt(d.id)!!.native);assertEquals(0L,r.contacts.first{it.id=="s"}.balance)
        assertEquals(50_00L,r.currencyCash.balance("SAR").amount)
        assertEquals(r.invoiceDebt(d.id),BusinessRepository(s).invoiceDebt(d.id))
        assertTrue(r.accountingEngine.financialReport().trialBalanced)
    }
    @Test fun creditNativeRateImmutableAndBaseDebtSeparate(){
        val s=Store();val r=setup(s)
        assertTrue(r.processCurrencyInvoice(true,"c",listOf(line()),0,0,"USD",540L*FX_RATE_SCALE))
        val id=r.invoices.last().id
        assertEquals(540L*FX_RATE_SCALE,r.invoiceCurrency(id)!!.rate)
        assertEquals(535L*FX_RATE_SCALE,r.currencyCatalog.rate("USD")!!.scaled)
        assertTrue(r.updateCurrencyRate("USD",550L*FX_RATE_SCALE))
        assertTrue(r.settleNativeInvoice("a",id,5_00,550L*FX_RATE_SCALE,"تحصيل"))
        assertEquals(15_00L,r.invoiceDebt(id)!!.native)
        assertEquals(8100_00L,r.invoiceDebt(id)!!.carrying)
        assertEquals(50_00L,r.accountingEngine.getAccounts().first{it.id==AccountingEngine.ACC_FX_GAIN}.balance)
        assertFalse(r.addVoucher(Voucher("v",Voucher.VoucherType.RECEIPT,"c","عميل",100,0,"")))
        assertFalse(r.postCurrencyVoucher("v","c",true,"USD",100,550L*FX_RATE_SCALE,""))
        assertTrue(r.processCurrencyInvoice(true,"c",listOf(line(q=1.0,price=1000_00)),0,0,"YER",FX_RATE_SCALE))
        assertEquals(1000_00L,r.baseContactBalance("c"))
        assertTrue(r.addVoucher(Voucher("v",Voucher.VoucherType.RECEIPT,"c","عميل",1000_00,0,"")))
        assertEquals(8100_00L,r.contacts.first{it.id=="c"}.balance)
        assertTrue(r.settleNativeInvoice("b",id,15_00,550L*FX_RATE_SCALE,""))
        assertEquals(0L,r.contacts.first{it.id=="c"}.balance)
    }
    @Test fun creditBackupNoCashAndTamperedTermsRejected(){
        val s=Store();val r=setup(s)
        assertTrue(r.processCurrencyInvoice(false,"s",listOf(line()),0,0,"USD",535L*FX_RATE_SCALE))
        assertTrue(r.currencyCash.movements.isEmpty())
        val backup=r.exportBusinessBackup();val snap=BusinessSnapshotCodec.decode(backup)
        assertEquals(1,snap.fxInvoices.size)
        val other=BusinessRepository(Store());assertTrue(other.restoreBusinessBackupIntoEmpty(backup))
        assertEquals(r.invoiceDebt(r.invoices.last().id),other.invoiceDebt(r.invoices.last().id))
        val altered=snap.copy(fxInvoices=listOf(snap.fxInvoices.single().copy(rate=600L*FX_RATE_SCALE)))
        assertFalse(BusinessRepository(Store()).restoreBusinessBackupIntoEmpty(BusinessSnapshotCodec.encode(altered)))
    }
    @Test fun fullCashAndDiscountPlusLegacyYemen(){
        val s=Store();val r=setup(s)
        assertTrue(r.processCurrencyInvoice(true,null,listOf(line(q=1.0),line("q",1.0,5_00)),13_00,2_00,"USD",535L*FX_RATE_SCALE))
        val d=r.invoices.last()
        assertEquals(13_00L,r.currencyCash.balance("USD").amount)
        assertEquals(0L,r.invoiceDebt(d.id)!!.native)
        assertEquals(6955_00L,d.totalAmount)
        assertTrue(r.processCurrencyInvoice(true,null,listOf(line(q=1.0,price=1000_00)),1000_00,0,"YER",FX_RATE_SCALE))
        assertEquals(1000_00L,r.cashBalance)
        assertEquals(null,r.invoiceCurrency(r.invoices.last().id))
    }
    @Test fun invalidCashStockPartyAndStorageFailureAtomic(){
        val s=Store();val r=setup(s);val original=r.exportBusinessBackup()
        assertFalse(r.processCurrencyInvoice(false,"s",listOf(line()),20_00,0,"USD",535L*FX_RATE_SCALE))
        assertFalse(r.processCurrencyInvoice(true,"c",listOf(line(q=11.0)),0,0,"SAR",140L*FX_RATE_SCALE))
        assertFalse(r.processCurrencyInvoice(true,null,listOf(line()),5_00,0,"USD",535L*FX_RATE_SCALE))
        assertFalse(r.processCurrencyInvoice(true,"c",listOf(line()),21_00,0,"USD",535L*FX_RATE_SCALE))
        assertFalse(r.processCurrencyInvoice(true,"c",listOf(line()),0,0,"USD",0))
        assertEquals(original,r.exportBusinessBackup())
        s.write=false
        assertFalse(r.processCurrencyInvoice(true,"c",listOf(line()),5_00,0,"USD",535L*FX_RATE_SCALE))
        assertEquals(original,r.exportBusinessBackup())
    }
    @Test fun roundingAndForeignReturnGuard(){
        val r=setup(Store())
        val raw=listOf(line(q=1.0,price=3),line("q",1.0,3))
        assertTrue(r.processCurrencyInvoice(true,"c",raw,1,1,"USD",535_1234L))
        val d=r.invoices.last()
        assertEquals(5L,r.invoiceCurrency(d.id)!!.total)
        assertEquals(d.totalAmount,d.items.sumOf{it.total}-d.discount)
        assertFalse(r.returnInvoice(d.id))
        assertTrue(r.settleNativeInvoice("a",d.id,4,535_1234L,""))
        assertEquals(0L,r.invoiceDebt(d.id)!!.carrying)
    }
    @Test fun fullCashPurchaseUsesForeignCostAndNoDebt() {
        val store=Store();val r=setup(store)
        assertTrue(r.postCurrencyCash("open","USD",CurrencyCashKind.OPENING,30_00,""))
        assertTrue(r.processCurrencyInvoice(false,"s",listOf(line(q=1.0,price=10_00)),10_00,0,"USD",540L*FX_RATE_SCALE))
        val d=r.invoices.last()
        assertEquals(0L,r.invoiceDebt(d.id)!!.native)
        assertEquals(20_00L,r.currencyCash.balance("USD").amount)
        assertEquals(0L,r.contacts.first{it.id=="s"}.balance)
        assertEquals(15400_00L,r.products.first{it.id=="p"}.inventoryValue)
        assertEquals(50_00L,r.accountingEngine.getAccounts().first{it.id==AccountingEngine.ACC_FX_GAIN}.balance)
        assertTrue(r.accountingEngine.financialReport().positionBalanced)
    }
}
