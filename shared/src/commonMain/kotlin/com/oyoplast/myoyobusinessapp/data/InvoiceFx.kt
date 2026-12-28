package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import kotlin.math.roundToLong
import kotlin.math.abs

internal data class NativeInvoiceLine(val productId:String,val unitPrice:Long,val total:Long)
internal data class InvoiceFx(val id:String,val code:String,val rate:Long,val lines:List<NativeInvoiceLine>,val discount:Long,val paid:Long) {
    val subtotal get()=lines.fold(0L){n,l->checkedAdd(n,l.total)}
    val total get()=subtotal-discount
    val due get()=total-paid
}
internal data class FxInvoicePlan(val terms:InvoiceFx,val items:List<InvoiceItem>,val total:Long,val paid:Long,val discount:Long)
private fun invoiceUnits(qty:Double):Long {
    require(qty.isFinite()&&qty>0&&qty<=1_000_000_000.0)
    val scaled=qty*1000;val n=scaled.roundToLong()
    require(n>0&&abs(n-scaled)<=0.0001);return n
}
internal fun invoiceNativeTotal(quantity:Double,price:Long):Long?=runCatching {
    val n=invoiceUnits(quantity);require(price>0&&price<=Long.MAX_VALUE/n)
    (price*n/1000).also{require(it>0)}
}.getOrNull()
/** Convert cumulative native subtotals, so invoice total and individual allocated costs reconcile exactly. */
internal fun invoicePlan(id:String,catalog:CurrencyCatalog,code:String,rate:Long,items:List<InvoiceItem>,discount:Long,paid:Long):FxInvoicePlan?=runCatching {
    require(code in listOf("SAR","USD")&&rate in 1..10_000_000_000L&&id.isNotBlank())
    require(items.isNotEmpty()&&items.size<=10000&&items.map{it.productId}.distinct().size==items.size)
    val native=items.map{require(invoiceNativeTotal(it.quantity,it.unitPrice)==it.total);NativeInvoiceLine(it.productId,it.unitPrice,it.total)}
    val terms=InvoiceFx(id,code,rate,native,discount,paid)
    require(discount>=0&&discount<terms.subtotal&&paid in 0..terms.total)
    fun convert(n:Long)=if(n==0L)0L else historicValue(n,code,rate,catalog)
    var nativeRunning=0L;var baseRunning=0L
    val converted=items.map{l->
        nativeRunning=checkedAdd(nativeRunning,l.total)
        val end=convert(nativeRunning);val line=end-baseRunning;baseRunning=end
        require(line>0)
        l.copy(unitPrice=convert(l.unitPrice),total=line,postedCost=null)
    }
    val net=convert(terms.total);val paidBase=convert(paid)
    require(paidBase<=net && (paid==terms.total || paidBase<net))
    FxInvoicePlan(terms,converted,net,paidBase,baseRunning-net)
}.getOrNull()
internal data class NativeDebt(val invoice:Invoice,val terms:InvoiceFx,val native:Long,val carrying:Long)
internal fun nativeDebt(invoice:Invoice,terms:InvoiceFx,moves:List<CurrencyCashMovement>):NativeDebt {
    var n=terms.due;var b=invoice.totalAmount-invoice.paidAmount
    moves.filter{it.settlement?.invoiceRef==invoice.id}.forEach{m->
        require(m.amount in 1..n)
        val expected=if(m.amount==n)b else roundedRatio(listOf(b,m.amount),listOf(n))
        require(expected>0 && expected<=b && (m.amount==n || expected<b))
        require(m.settlement!!.baseAmount==expected)
        n-=m.amount;b-=expected
    }
    return NativeDebt(invoice,terms,n,b)
}
internal fun NativeDebt.release(amount:Long):Long?=runCatching {
    require(amount in 1..native && carrying>0)
    val v=if(amount==native)carrying else roundedRatio(listOf(carrying,amount),listOf(native))
    require(v>0 && v<=carrying && (amount==native || v<carrying));v
}.getOrNull()
/** A foreign invoice's main journal includes its initial cash movement (not a second standalone post). */
internal fun invoiceFxJournal(invoice:Invoice,terms:InvoiceFx,cash:CurrencyCashMovement?):JournalEntry {
    val sale=invoice.type==Invoice.InvoiceType.SALE
    val lines=mutableListOf<JournalLine>()
    val names=AccountingEngine.defaultAccounts().associate{it.id to it.name}
    fun dr(id:String,v:Long){if(v>0)lines.add(JournalLine(id,names.getValue(id),v,0))}
    fun cr(id:String,v:Long){if(v>0)lines.add(JournalLine(id,names.getValue(id),0,v))}
    val paid=invoice.paidAmount;val owed=invoice.totalAmount-paid
    require((cash!=null)==(paid>0))
    if(cash!=null)require(cash.invoiceId==invoice.id&&cash.code==terms.code&&cash.amount==terms.paid&&cash.rate==terms.rate&&cash.yerValue==paid&&cash.at==invoice.timestamp&&cash.kind==if(sale)CurrencyCashKind.SALE_INVOICE else CurrencyCashKind.PURCHASE_INVOICE)
    if(sale){
        if(cash!=null)dr(foreignCashAccount(terms.code),paid)
        dr(AccountingEngine.ACC_CUSTOMERS,owed);cr(AccountingEngine.ACC_SALES,invoice.totalAmount)
    }else{
        dr(AccountingEngine.ACC_INVENTORY,invoice.totalAmount);cr(AccountingEngine.ACC_SUPPLIERS,owed)
        if(cash!=null){
            cr(foreignCashAccount(terms.code),cash.carrying)
            if(paid>cash.carrying)cr(AccountingEngine.ACC_FX_GAIN,paid-cash.carrying)
            else if(cash.carrying>paid)dr(AccountingEngine.ACC_FX_LOSS,cash.carrying-paid)
        }
    }
    return JournalEntry("JE-"+invoice.id,invoice.timestamp,(if(sale)"فاتورة مبيعات رقم " else "فاتورة مشريات رقم ")+invoice.id,lines,currency=terms.code,originalAmount=terms.total)
}
internal fun validateFxInvoices(state:BusinessSnapshot) {
    val docs=state.invoices.associateBy{it.id};val termsById=state.fxInvoices.associateBy{it.id}
    require(termsById.size==state.fxInvoices.size)
    val moves=state.currencyCash.movements;val journal=state.journal.associateBy{it.id}
    val parties=state.contacts.associateBy{it.id};val reserved=mutableMapOf<String,Long>()
    val initial=moves.filter{it.invoiceId!=null}.groupBy{it.invoiceId}
    for(t in state.fxInvoices){
        val d=docs.getValue(t.id)
        require(d.type==Invoice.InvoiceType.SALE||d.type==Invoice.InvoiceType.PURCHASE)
        require(d.status==Invoice.InvoiceStatus.COMPLETED && t.lines.map{it.productId}==d.items.map{it.productId})
        val raw=d.items.zip(t.lines).map{(a,b)->a.copy(unitPrice=b.unitPrice,total=b.total,postedCost=null)}
        val p=requireNotNull(invoicePlan(d.id,state.fx,t.code,t.rate,raw,t.discount,t.paid))
        require(p.terms==t && p.total==d.totalAmount && p.paid==d.paidAmount && p.discount==d.discount)
        require(p.items==d.items.map{it.copy(postedCost=null)})
        require(d.type!=Invoice.InvoiceType.PURCHASE||t.discount==0L)
        require(d.contactId!=null || t.due==0L)
        d.contactId?.let{require(parties.getValue(it).type==if(d.type==Invoice.InvoiceType.SALE)Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER)}
        val first=initial[t.id].orEmpty();require(first.size==if(t.paid>0)1 else 0)
        require(journal.getValue("JE-"+d.id)==invoiceFxJournal(d,t,first.singleOrNull()))
        val debt=nativeDebt(d,t,moves)
        if(debt.native>0){val party=requireNotNull(d.contactId);reserved[party]=checkedAdd(reserved[party]?:0L,debt.carrying)}
    }
    require(initial.keys.all{it in termsById})
    for(m in moves) m.settlement?.invoiceRef?.let{id->
        val d=docs.getValue(id);val t=termsById.getValue(id)
        require(m.code==t.code&&m.settlement.partyId==d.contactId&&m.at>=d.timestamp&&m.kind==if(d.type==Invoice.InvoiceType.SALE)CurrencyCashKind.RECEIPT else CurrencyCashKind.PAYMENT)
    }
    for((id,n) in reserved)require(n<=parties.getValue(id).balance)
}
