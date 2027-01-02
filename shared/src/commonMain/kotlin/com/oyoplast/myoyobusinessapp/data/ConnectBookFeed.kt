package com.oyoplast.myoyobusinessapp.data


/** Only authenticated, account-scoped feed pages are accepted by the local books. */
internal data class ConnectBookPage(val account:String,val phone:String,val kind:String,val cursor:Long,
    val more:Boolean,val rows:List<String>) {
    val personal get() = kind=="personal"
    companion object {
        private val uuid=Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
        fun parse(text:String):ConnectBookPage? = runCatching {
            require(text.length<=1_000_000)
            val lines=text.split('\n')
            val h=lines.first().split('\t')
            require(h.size==6 && h[0]=="OYOBOOK1" && uuid.matches(h[1]) &&
                Regex("[+]9677[0-9]{8}").matches(h[2]) && h[3] in listOf("personal","shop","supplier"))
            require(h[4].toLong()>=0 && h[5] in listOf("0","1") && lines.size<=21)
            ConnectBookPage(h[1],h[2],h[3],h[4].toLong(),h[5]=="1",lines.drop(1))
        }.getOrNull()
        fun matchesPhone(input:String, phone:String):Boolean {
            val n=input.filterNot{it in " ()-"}.map{
                when(it){in '٠'..'٩' -> '0'+(it-'٠');in '۰'..'۹' -> '0'+(it-'۰');else -> it}
            }.joinToString("")
            return n==phone || n=="00"+phone.drop(1) || n==phone.drop(4)
        }
    }

    /** 1 = wrote, 0 = already applied/not applicable, -1 = needs local matching or retry. */
    suspend fun post(row:String,business:BusinessRepository?,person:PersonalRepository?):Int {
        if(row.startsWith("RV1\t")){
            val f=row.split('\t')
            if(f.size!=5 || f[1]!=account || !uuid.matches(f[2]) || !uuid.matches(f[3]))return -1
            val amount=f[4].toLongOrNull()?.takeIf { it in 1L..1_000_000_000_000L } ?:return -1
            val old="OC:$account:${f[2]}"
            if(personal && person!=null){
                if(person.entries.none{it.id==old} || person.entries.any{it.id=="RV:"+old.drop(3)})return 0
                return if(person.perform{reverseConnect(old,f[3],amount)})1 else -1
            }
            if(!personal && business!=null){
                if(business.vouchers.none{it.id==old} || business.accountingEngine.getJournalEntries().any{it.id=="REV-$old"})return 0
                return if(business.reverseConnect(old,f[3],amount))1 else -1
            }
            return -1
        }
        val d=ConnectPosting.parse(row)?:return -1
        if(d.account!=account || d.phone!=phone || d.personal!=personal)return -1
        if(personal && person!=null){
            if(person.entries.any{it.id==d.id})return 0
            val debt=d.debts(person).singleOrNull()
            // Never guess a wallet for an external payment.
            if(!d.invoice && (debt==null || person.wallets.size!=1 || d.method!="cash"))return -1
            return if(person.perform{d.postPersonal(this,debt?.id.orEmpty(),"MAIN")})1 else -1
        }
        if(!personal && business!=null){
            if(business.vouchers.any{it.id==d.id} || business.invoices.any{it.id==d.id})return 0
            val fund=when(d.method){
                "cash","credit"->BusinessRepository.FundsAccount.CASH
                "jaib"->BusinessRepository.FundsAccount.WALLET
                "bank"->BusinessRepository.FundsAccount.BANK
                else->null
            }?:return -1
            val party=d.prepareInvoice(business)?:return -1
            return if(d.postBusiness(business,fund,party))1 else -1
        }
        return -1
    }
    fun eligible(business:BusinessRepository?,person:PersonalRepository?):Boolean =
        if(personal) person?.let{it.durable && !it.needsSetup && it.currency==PersonalCurrency.YER &&
            matchesPhone(it.profile.phone,phone)}==true
        else business?.let{it.hasDurableStore && it.demoRole==DemoRole.OWNER}==true
}
