package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.engine.checkedAdd

internal val defaultCashCodes = listOf("YER","SAR","USD")
internal enum class CurrencyCashKind(val title:String,val incoming:Boolean) {
    OPENING("رصيد افتتاحي",true), CAPITAL("إيداع رأس مال",true),
    INCOME("دخل",true), EXPENSE("مصروف",false), WITHDRAWAL("مسحوبات المالك",false),
    RECEIPT("سند قبض",true), PAYMENT("سند صرف",false),
    SALE_INVOICE("دفعة فاتورة بيع",true), PURCHASE_INVOICE("دفعة فاتورة شراء",false)
}

/** Native minor units and immutable valuation at the recorded exchange rate.
 * The carrying value released on an outgoing transaction uses weighted average.
 */
internal data class CurrencySettlement(val partyId:String,val baseAmount:Long,val targetRevision:Int,val targetRate:Long,val invoiceRef:String?=null)
internal data class CurrencyCashMovement(
    val id:String,val code:String,val kind:CurrencyCashKind,val amount:Long,
    val revision:Int,val rate:Long,val yerValue:Long,val carrying:Long,
    val at:Long,val note:String,val settlement:CurrencySettlement?=null,val invoiceId:String?=null
)
internal data class CurrencyCashBalance(val amount:Long=0,val carrying:Long=0,val income:Long=0,val expense:Long=0)
internal data class CurrencyCashBook(val movements:List<CurrencyCashMovement> = emptyList()) {
    fun extends(previous:CurrencyCashBook)=movements.take(previous.movements.size)==previous.movements
    fun nextId():String="FC-"+(movements.size+1)
    fun balance(code:String):CurrencyCashBalance=movements.filter{it.code==code}.fold(CurrencyCashBalance()) { b,m ->
        apply(b,m)
    }
    fun canOpen(code:String)=movements.none{it.code==code}
    fun append(catalog:CurrencyCatalog,base:String,id:String,code:String,kind:CurrencyCashKind,amount:Long,at:Long,note:String,
        business:Boolean, settlement:CurrencySettlement?=null, voucherRate:Long?=null, invoiceId:String?=null):CurrencyCashBook?=runCatching {
        require(code in defaultCashCodes && code!=base && id.isNotBlank() && id.length<=80 && movements.none{it.id==id})
        require(amount>0 && at in 0..253402289999999L && note.trim().length<=240)
        require(kind!=CurrencyCashKind.OPENING || canOpen(code))
        require(business || kind !in setOf(CurrencyCashKind.CAPITAL,CurrencyCashKind.WITHDRAWAL))
        val configured=requireNotNull(catalog.rate(code))
        val rate=voucherRate?:configured.scaled
        val revision=if(rate==configured.scaled)configured.revision else 0
        val yer=historicValue(amount,code,rate,catalog)
        val before=balance(code)
        val carry=if(kind.incoming)yer else released(before,amount)
        val next=copy(movements=movements+CurrencyCashMovement(id,code,kind,amount,revision,rate,yer,carry,at,note.trim(),settlement,invoiceId))
        next.validate(catalog,base,business)
        next
    }.getOrNull()
    fun validate(catalog:CurrencyCatalog,base:String,business:Boolean):Map<String,CurrencyCashBalance> {
        require(movements.size<=100_000)
        val ids=mutableSetOf<String>()
        val state=mutableMapOf<String,CurrencyCashBalance>()
        val rates=catalog.history.associateBy{it.code to it.revision}
        for(m in movements) {
            require(m.code in defaultCashCodes && m.code!=base && ids.add(m.id) && m.id.isNotBlank() && m.id.length<=80)
            require(m.amount>0 && m.at in 0..253402289999999L && m.note.length<=240 && m.carrying>=0)
            require(business || m.kind !in setOf(CurrencyCashKind.CAPITAL,CurrencyCashKind.WITHDRAWAL))
            require(m.kind!=CurrencyCashKind.OPENING || m.code !in state)
            val isVoucher=m.kind==CurrencyCashKind.RECEIPT || m.kind==CurrencyCashKind.PAYMENT
            require(isVoucher==(m.settlement!=null))
            val initial=m.kind==CurrencyCashKind.SALE_INVOICE || m.kind==CurrencyCashKind.PURCHASE_INVOICE
            require(initial==(m.invoiceId!=null))
            if(initial)require(business&&m.invoiceId!!.isNotBlank()&&m.invoiceId.length<=80)
            require(m.rate in 1..10_000_000_000L && (m.code!="YER" || m.rate==FX_RATE_SCALE))
            if(m.revision==0)require((isVoucher||initial) && m.code!="YER")
            else require(rates[m.code to m.revision]?.scaled==m.rate)
            require(m.yerValue==historicValue(m.amount,m.code,m.rate,catalog))
            m.settlement?.let { v ->
                require(v.partyId.isNotBlank() && v.partyId.length<=120 && v.baseAmount>0)
                require(rates[base to v.targetRevision]?.scaled==v.targetRate)
                if(v.invoiceRef==null)require(v.baseAmount==settlementValue(catalog,m.code,base,m.amount,m.rate,v.targetRate))
                else require(business&&base=="YER"&&v.invoiceRef.isNotBlank()&&v.invoiceRef.length<=80)
            }
            val before=state[m.code]?:CurrencyCashBalance()
            require(m.carrying==if(m.kind.incoming)m.yerValue else released(before,m.amount))
            state[m.code]=apply(before,m)
        }
        return state
    }
    fun settle(catalog:CurrencyCatalog,base:String,id:String,code:String,receipt:Boolean,amount:Long,rate:Long,party:String,at:Long,note:String,business:Boolean):CurrencyCashBook? = runCatching {
        val target=requireNotNull(catalog.rate(base))
        val equivalent=settlementValue(catalog,code,base,amount,rate,target.scaled)
        val v=CurrencySettlement(party,equivalent,target.revision,target.scaled)
        requireNotNull(append(catalog,base,id,code,if(receipt)CurrencyCashKind.RECEIPT else CurrencyCashKind.PAYMENT,
            amount,at,note,business,v,rate))
    }.getOrNull()
    private fun apply(b:CurrencyCashBalance,m:CurrencyCashMovement):CurrencyCashBalance {
        val n=checkedAdd(b.amount,if(m.kind.incoming)m.amount else -m.amount)
        val cost=checkedAdd(b.carrying,if(m.kind.incoming)m.carrying else -m.carrying)
        require(n>=0 && cost>=0 && (n!=0L || cost==0L))
        return CurrencyCashBalance(n,cost,
            checkedAdd(b.income,if(m.kind==CurrencyCashKind.INCOME)m.amount else 0),
            checkedAdd(b.expense,if(m.kind==CurrencyCashKind.EXPENSE)m.amount else 0))
    }
    private fun released(b:CurrencyCashBalance,amount:Long):Long {
        require(amount in 1..b.amount)
        if(amount==b.amount)return b.carrying
        if(b.carrying==0L)return 0
        return roundedRatio(listOf(b.carrying,amount),listOf(b.amount)).coerceAtMost(b.carrying)
    }
}
internal fun settlementValue(catalog:CurrencyCatalog,code:String,base:String,amount:Long,rate:Long,targetRate:Long):Long {
    require(amount>0 && rate in 1..10_000_000_000L && targetRate in 1..10_000_000_000L)
    val source=catalog.currencies.first{it.code==code}
    val target=catalog.currencies.first{it.code==base}
    return roundedRatio(listOf(amount,rate,target.minorPerMajor.toLong()),listOf(targetRate,source.minorPerMajor.toLong())).also{require(it>0)}
}
internal fun historicValue(amount:Long,code:String,rate:Long,catalog:CurrencyCatalog):Long {
    val definition=catalog.currencies.first{it.code==code}
    return roundedRatio(listOf(amount,rate,100L),listOf(FX_RATE_SCALE,definition.minorPerMajor.toLong())).also{require(it>0)}
}
internal fun CurrencyCatalog.nativeMoney(code:String,amount:Long):String {
    val c=currencies.first{it.code==code}
    return formatFx(amount,decimalPlaces(c.minorPerMajor))+" "+c.symbol
}
internal fun CurrencyCashBook.links(catalog:CurrencyCatalog,base:String):List<CurrencyAccountLink> =
    defaultCashCodes.filter{it!=base}.map{code->
        CurrencyAccountLink(code,"نقدية "+catalog.currencies.first{it.code==code}.name,
            catalog.nativeMoney(code,balance(code).amount),code)
    }

internal object CurrencyCashCodec {
    fun encode(book:CurrencyCashBook):String=buildString {
        fun put(x:Any){val s=x.toString();append(s.length).append(':').append(s)}
        val v3=book.movements.any{it.invoiceId!=null||it.settlement?.invoiceRef!=null}
        val v2=v3||book.movements.any{it.settlement!=null};put(if(v3)"CASH-FX-3" else if(v2)"CASH-FX-2" else "CASH-FX-1");put(book.movements.size)
        book.movements.forEach{m->
            put(m.id);put(m.code);put(m.kind.name);put(m.amount);put(m.revision);put(m.rate);put(m.yerValue);put(m.carrying);put(m.at);put(m.note)
            if(v2){put(m.settlement!=null);m.settlement?.let{put(it.partyId);put(it.baseAmount);put(it.targetRevision);put(it.targetRate);if(v3)put(it.invoiceRef.orEmpty())}}
            if(v3)put(m.invoiceId.orEmpty())
        }
    }
    fun decode(data:String):CurrencyCashBook {
        var offset=0
        fun get():String {
            val colon=data.indexOf(':',offset);require(colon-offset in 1..10)
            val size=data.substring(offset,colon).toInt();require(size in 0..data.length-colon-1)
            offset=colon+1;return data.substring(offset,offset+size).also{offset+=size}
        }
        val version=get();require(version in listOf("CASH-FX-1","CASH-FX-2","CASH-FX-3"))
        val count=get().toInt();require(count in 0..100000 && count<=data.length-offset)
        val moves=List(count){val m=CurrencyCashMovement(get(),get(),CurrencyCashKind.valueOf(get()),get().toLong(),
            get().toInt(),get().toLong(),get().toLong(),get().toLong(),get().toLong(),get())
            val v=if(version!="CASH-FX-1" && get().toBooleanStrict())CurrencySettlement(get(),get().toLong(),get().toInt(),get().toLong(),if(version=="CASH-FX-3")get().ifBlank{null}else null) else null
            m.copy(settlement=v,invoiceId=if(version=="CASH-FX-3")get().ifBlank{null}else null)}
        require(offset==data.length);return CurrencyCashBook(moves)
    }
}


