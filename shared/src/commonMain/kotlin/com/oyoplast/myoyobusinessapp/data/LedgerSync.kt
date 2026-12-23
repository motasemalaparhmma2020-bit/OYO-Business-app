package com.oyoplast.myoyobusinessapp.data

/** One in-memory session. Credentials never enter the snapshot or the local settings. */
internal class LedgerSync(
    private val scope: String,
    private val key: String,
    private val password: String,
    private val network: suspend (String) -> String,
    private val seal: suspend (String,String) -> String?,
    private val open: suspend (String,String) -> String?,
    private val automatic: Boolean = true,
    private val owner: String? = null
) {
    init {
        require(scope=="personal" || scope=="business" || (!automatic && owner==null && Regex("shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}").matches(scope)))
        require(Regex("[a-f0-9]{64}").matches(key) && password.length in 12..128)
    }
    private var revision=0L
    private var base:String?=null
    private var blocked:String?=null
    private fun stop(reason:String):String { blocked=reason; return reason }
    val stopped get() = blocked!=null
    var authenticationExpired=false
        private set
    private fun expired():String { authenticationExpired=true;return stop("انتهت جلسة حساب أويو. أعد تسجيل الدخول.") }

    private var cursor=0L
    private var storeCursor=0L
    private var review=0
    suspend fun tick(business: BusinessRepository?, personal: PersonalRepository?):String {
        if(stopped)return blocked!!
        if(owner!=null){
            val identity=network("$key|$scope|identity|0|")
            if(identity.isBlank())return "بانتظار التحقق من المالك"
            if(identity!="owner|$owner")return stop("الرمز لا يتبع مالك الجهاز أو انتهت صلاحيته")
        }
        val message=exchange(business,personal)
        if(stopped || !automatic || !(message.startsWith("متزامن") || message.startsWith("بانتظار أول عملية")))return message
        val feed=network("$key|$scope|feed|$cursor|").split('\n')
        if(feed.first()=="disabled")return "$message • الترحيل يتطلب دفترًا من نوع الحساب نفسه"
        if(feed.first()!="feed")return "$message • تعذر جلب المعتمد"
        var count=0
        for(line in feed.drop(2)){
            if(line.startsWith("RV1\t")){
                val f=line.split('\t')
                val amount=f.last().toLongOrNull()
                if(f.size!=5 || amount==null || f.subList(1,4).any { !Regex("[a-f0-9-]{36}").matches(it) }){
                    review++;continue
                }
                val old="OC:"+f[1]+":"+f[2]
                if(scope=="personal" && personal!=null){
                    if(personal.entries.none{it.id==old} || personal.entries.any {it.id=="RV:"+old.drop(3)})continue
                    if(personal.perform {reverseConnect(old,f[3],amount)})count++ else review++
                }else if(scope=="business" && business!=null){
                    if(business.vouchers.none{it.id==old} || business.accountingEngine.getJournalEntries().any{it.id=="REV-$old"})continue
                    if(business.reverseConnect(old,f[3],amount))count++ else review++
                }
                continue
            }
            val d=ConnectPosting.parse(line)
            if(d==null || d.personal!=(scope=="personal")){review++;continue}
            if(d.personal && personal!=null) {
                if(personal.entries.any { it.id==d.id })continue
                val debt=d.debts(personal).singleOrNull()
                if(!d.invoice && (debt==null || personal.wallets.size!=1)){review++;continue}
                if(personal.perform { d.postPersonal(this,debt?.id.orEmpty(),"MAIN") })count++ else review++
            } else if(!d.personal && business!=null){
                if(business.vouchers.any { it.id==d.id } || business.invoices.any { it.id==d.id })continue
                val fund=when(d.method){
                    "cash","credit" -> BusinessRepository.FundsAccount.CASH
                    "jaib" -> BusinessRepository.FundsAccount.WALLET
                    "bank" -> BusinessRepository.FundsAccount.BANK
                    else -> null
                }
                val contact=d.contact(business)
                if(fund!=null && contact!=null && d.postBusiness(business,fund,contact.id))count++ else review++
            }
        }
        cursor=feed.getOrNull(1)?.toLongOrNull() ?: cursor
        var result=if(count>0)"رُحّل $count • "+exchange(business,personal) else message
        if(scope=="business" && business!=null) result += syncStore(business)
        return if(review>0)"$result • $review للمراجعة في Connect" else result
    }

    private suspend fun syncStore(business: BusinessRepository): String {
        val published=network("$key|business|store-publish|0|${business.storeCatalogEnvelope()}")
        if(!published.startsWith("store|"))return " • المتجر بانتظار الاتصال"
        val statusReply=network("$key|business|store-status|0|${business.storeStatusEnvelope()}")
        if(!statusReply.startsWith("status|"))return " • تعذر تحديث حالات الطلبات"
        val conflictCount=statusReply.removePrefix("status|").split(',').count { it.isNotBlank() }
        val feed=network("$key|business|store-feed|$storeCursor|").split('\n')
        if(feed.firstOrNull()!="store")return " • تعذر جلب طلبات المتجر"
        var imported=0
        for(line in feed.drop(2)){
            val f=line.split('\t')
            val seq=f.getOrNull(1)?.toLongOrNull()
            if(f.size!=8 || f[0]!="SO2" || seq==null || seq<=storeCursor)break
            val items=if(f[6].isBlank()) emptyList() else f[6].split(',').mapNotNull { item ->
                val p=item.split(':')
                if(p.size!=3)null else {
                    val quantity=p[1].toIntOrNull();val price=p[2].toLongOrNull()
                    if(quantity==null||price==null)null else BusinessRepository.RemoteStoreLine(p[0],quantity,price)
                }
            }
            val existed=business.storeOrders.any { it.id==f[2] }
            if(!existed && (items.isEmpty() || !business.receiveStoreOrder(f[2],f[3],f[4],f[5],items)))break
            if(!business.applyRemoteStoreStatus(f[2],f[7]))break
            storeCursor=seq;if(!existed)imported++
        }
        val conflictNotice=if(conflictCount>0)" • $conflictCount إلغاء يحتاج مراجعة" else ""
        if(imported==0)return " • المتجر متصل$conflictNotice"
        val saved=exchange(business,null)
        return " • وصل $imported طلب متجر • $saved$conflictNotice"
    }
    private suspend fun exchange(business: BusinessRepository?, personal: PersonalRepository?):String {
        blocked?.let { return it }
        val individual=scope=="personal"
        if (individual && personal?.durable!=true) return stop("التخزين الشخصي غير متاح")
        if (!individual && (business==null || !business.hasDurableStore || business.demoRole!=DemoRole.OWNER))
            return stop("أوقفت المزامنة التجارية. يلزم المالك ودفتر محفوظ.")
        if (individual && personal!!.saving) return "بانتظار الحفظ المحلي"
        fun local() = if(individual) personal!!.exportBackup() else business!!.exportBusinessBackup()
        suspend fun call(command:String,body:String="") =
            network("$key|$scope|$command|$revision|$body").split('|',limit=3)
        val before=local()
        val reply=call("get")
        val conflict="تعارض بين الدفترين. توقفت المزامنة دون استبدال البيانات. احتفظ بنسخة من الجهازين للمراجعة."
        val failed="انقطع الاتصال، ستعاد المحاولة تلقائيًا"
        if (reply.first()=="expired") return expired()
        if(reply.first()=="forbidden")return "تعذر تفويض الدفتر؛ تحقق من هوية الحساب وتفعيل الدفتر"
        val version=reply.getOrNull(1)?.toLongOrNull() ?: return failed
        if(version<revision) return stop(conflict)
        if(reply.first()=="data" && version>revision && reply.size==3){
            val plain=open(reply[2],password) ?: return stop("فشل فتح الدفتر. راجع كلمة التشفير.")
            val prefix="OYO-SYNC-1|$scope|$version|"
            if(!plain.startsWith(prefix)) return stop("النسخة لا تطابق الدفتر أو الإصدار")
            val incoming=plain.removePrefix(prefix)
            if(local()!=before) return "تغير الدفتر أثناء المزامنة. ستعاد المقارنة."
            if(incoming!=before){
                val common=base
                if(common!=null && common!=before){
                    if(!individual || !personal!!.perform { mergeEntries(before,common,incoming) })return stop(conflict)
                    revision=version
                    base=incoming
                    return "تم دمج الحركات الشخصية المستقلة، بانتظار الرفع"
                }
                // After a restart, prove that this device still holds the exact parent
                // before fast-forwarding a nonempty ledger. Never infer ancestry from time.
                val initial = base==null
                val empty = if(individual) personal!!.emptyForSync else business!!.emptyForSync
                if(initial && !empty) {
                    if(version<2L) return stop(conflict)
                    val prior = network("$key|$scope|previous|$version|").split('|',limit=3)
                    if(prior.first()=="expired") return expired()
                    if(prior.size!=3 || prior.first()!="data") return failed
                    if(prior[1]!=(version-1).toString() ||
                        open(prior[2], password)!="OYO-SYNC-1|$scope|${version-1}|$before") return stop(conflict)
                    if(local()!=before) return "تغير الدفتر أثناء المطابقة"
                }
                val ok=if(individual) personal!!.perform { acceptSync(before,incoming,initial && empty) }
                    else business!!.acceptSync(before,incoming,initial && empty)
                if(!ok)return stop(conflict)
            }
            revision=version
            base=local()
            return "تمت مطابقة النسخة $version"
        }
        if(reply.first()!="same" || revision!=version)return failed
        if(before==base)return "متزامن • إصدار $revision"
        if(revision==0L && (if(individual) personal!!.emptyForSync else business!!.emptyForSync))
            return "بانتظار أول عملية أو نسخة من الجهاز الآخر"
        val encrypted=seal("OYO-SYNC-1|$scope|${revision+1}|$before",password)
            ?: return stop("تعذر تشفير الدفتر. تحقق من حجمه.")
        if(!individual && business!!.demoRole!=DemoRole.OWNER)return stop("تغيّرت الصلاحية")
        val saved=call("put",encrypted)
        if(saved.first()=="conflict")return if(base!=null) "وصل إصدار أحدث، ستعاد المقارنة" else stop(conflict)
        if(saved.first()=="expired")return expired()
        if(saved.first()!="saved" || saved.getOrNull(1)?.toLongOrNull()!=revision+1)return failed
        revision++
        base=before
        return "حُفظ الإصدار $revision"
    }
}

/** For decrypted user-selected backups only. Never use this in the live sync protocol. */
internal fun unboxArchive(payload:String,scope:String):String {
    if(!payload.startsWith("OYO-SYNC-1|"))return payload
    val parts=payload.split('|',limit=4)
    return if(parts.size==4 && parts[1]==scope && (parts[2].toLongOrNull() ?: 0L)>0L)parts[3] else ""
}


