package com.oyoplast.myoyobusinessapp.data

/** All configured rates are Yemeni rials per one major unit, scaled by 10,000. */
internal const val FX_RATE_SCALE = 10_000L
internal data class CurrencyDefinition(
    val code:String, val name:String, val symbol:String, val fraction:String, val minorPerMajor:Int
) {
    fun valid() = Regex("[A-Z][A-Z0-9]{2,7}").matches(code) &&
        name.isNotBlank() && name.length<=60 && symbol.isNotBlank() && symbol.length<=10 &&
        fraction.length<=24 && (minorPerMajor==1 || fraction.isNotBlank()) &&
        minorPerMajor in listOf(1,10,100,1000)
}
internal data class RateRevision(val code:String, val scaled:Long, val revision:Int, val changedAt:Long)
internal data class CurrencyQuote(
    val source:CurrencyDefinition, val target:CurrencyDefinition,
    val sourceMinor:Long, val targetMinor:Long,
    val sourceRate:RateRevision, val targetRate:RateRevision
)
private val standardCurrencies=listOf(
    CurrencyDefinition("YER","ريال يمني","ر.ي","فلس",100),
    CurrencyDefinition("SAR","ريال سعودي","ر.س","هللة",100),
    CurrencyDefinition("USD","دولار أمريكي","$", "سنت",100)
)
private val initialRates=listOf(
    RateRevision("YER",FX_RATE_SCALE,1,0),
    RateRevision("SAR",140L*FX_RATE_SCALE,1,0),
    RateRevision("USD",535L*FX_RATE_SCALE,1,0)
)

/** Immutable catalogue and append-only rate history. Does not post accounting entries. */
internal data class CurrencyCatalog(
    val currencies:List<CurrencyDefinition> = standardCurrencies,
    val history:List<RateRevision> = initialRates
) {
    fun extends(previous:CurrencyCatalog)=currencies.take(previous.currencies.size)==previous.currencies &&
        history.take(previous.history.size)==previous.history
    fun rate(code:String)=history.lastOrNull{it.code==code}
    fun valid():Boolean {
        if(currencies.size !in 3..100 || currencies.take(3)!=standardCurrencies ||
            currencies.any{!it.valid()} || currencies.map{it.code}.distinct().size!=currencies.size ||
            history.size !in 3..10000 || history.take(3)!=initialRates) return false
        val revisions=mutableMapOf<String,Int>()
        val codes=currencies.map{it.code}.toSet()
        return history.all { r ->
            val next=(revisions[r.code]?:0)+1
            val ok=r.code in codes && r.revision==next && r.scaled in 1..10_000_000_000L &&
                r.changedAt>=0 && (r.code!="YER" || r==initialRates.first())
            revisions[r.code]=next
            ok
        }
    }
    fun add(definition:CurrencyDefinition):CurrencyCatalog? {
        if(!definition.valid() || currencies.any{it.code==definition.code}) return null
        return copy(currencies=currencies+definition).takeIf{it.valid()}
    }
    fun setRate(code:String, scaled:Long, changedAt:Long):CurrencyCatalog? {
        if(code=="YER" || currencies.none{it.code==code} || scaled !in 1..10_000_000_000L || changedAt<0) return null
        val previous=rate(code)
        if(previous?.scaled==scaled) return this
        return copy(history=history+RateRevision(code,scaled,(previous?.revision?:0)+1,changedAt)).takeIf{it.valid()}
    }
    fun quote(amount:Long, from:String, to:String):CurrencyQuote? = runCatching {
        require(amount>0)
        val source=currencies.first{it.code==from}; val target=currencies.first{it.code==to}
        val a=requireNotNull(rate(from));val b=requireNotNull(rate(to))
        val output=roundedRatio(listOf(amount,a.scaled,target.minorPerMajor.toLong()),
            listOf(b.scaled,source.minorPerMajor.toLong()))
        require(output>0)
        CurrencyQuote(source,target,amount,output,a,b)
    }.getOrNull()
}
private fun gcd(a:Long,b:Long):Long {
    var x=a;var y=b
    while(y!=0L){val r=x%y;x=y;y=r}
    return x
}
private fun multiply(a:Long,b:Long):Long {
    require(a>0 && b>0 && a<=Long.MAX_VALUE/b) { "Currency calculation exceeds exact range" }
    return a*b
}
internal fun roundedRatio(numerator:List<Long>,denominator:List<Long>):Long {
    val top=numerator.toMutableList();val bottom=denominator.toMutableList()
    for(i in top.indices) for(j in bottom.indices) {
        val g=gcd(top[i],bottom[j]);top[i]/=g;bottom[j]/=g
    }
    val n=top.fold(1L,::multiply);val d=bottom.fold(1L,::multiply)
    val q=n/d;val r=n%d
    return if(r>=d-r){require(q<Long.MAX_VALUE);q+1} else q
}
internal fun parseFxDecimal(value:String, places:Int):Long? {
    require(places in 0..4)
    val normalized=value.trim().map{it.digitToIntOrNull()?.digitToChar()?:it}.joinToString("")
        .replace('٫','.')
    if(!Regex(if(places==0) "[0-9]+" else "[0-9]+([.][0-9]{1,$places})?").matches(normalized))return null
    return (normalized.substringBefore('.')+normalized.substringAfter('.',"").padEnd(places,'0')).toLongOrNull()
}
internal fun decimalPlaces(units:Int)=when(units){1->0;10->1;100->2;1000->3;else->error("Invalid minor units")}
internal fun formatFx(value:Long, places:Int):String {
    val raw=value.toString()
    if(places==0)return raw
    val digits=raw.removePrefix("-").padStart(places+1,'0')
    val fractional=digits.takeLast(places).trimEnd('0')
    return (if(value<0)"-" else "")+digits.dropLast(places)+(if(fractional.isEmpty())"" else ".$fractional")
}
internal data class CurrencyAccountLink(val code:String,val name:String,val balance:String,val cashCode:String?=null)

/** Length-prefixed strings keep Arabic and exact Long amounts intact on Android and Wasm. */
internal object CurrencyCatalogCodec {
    fun encode(c:CurrencyCatalog):String=buildString {
        require(c.valid())
        fun put(x:Any){val s=x.toString();append(s.length).append(':').append(s)}
        put("FX-1");put(c.currencies.size)
        c.currencies.forEach{put(it.code);put(it.name);put(it.symbol);put(it.fraction);put(it.minorPerMajor)}
        put(c.history.size)
        c.history.forEach{put(it.code);put(it.scaled);put(it.revision);put(it.changedAt)}
    }
    fun decode(data:String):CurrencyCatalog {
        var offset=0
        fun get():String {
            val colon=data.indexOf(':',offset);require(colon-offset in 1..10)
            val size=data.substring(offset,colon).toInt();require(size in 0..data.length-colon-1)
            offset=colon+1;return data.substring(offset,offset+size).also{offset+=size}
        }
        require(get()=="FX-1")
        val count=get().toInt();require(count in 3..100)
        val currencies=List(count){CurrencyDefinition(get(),get(),get(),get(),get().toInt())}
        val rates=get().toInt();require(rates in 3..10000)
        val history=List(rates){RateRevision(get(),get().toLong(),get().toInt(),get().toLong())}
        return CurrencyCatalog(currencies,history).also{require(offset==data.length && it.valid())}
    }
}
