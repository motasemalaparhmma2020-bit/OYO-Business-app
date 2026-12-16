package com.oyoplast.myoyobusinessapp.data

/** One in-memory session. Credentials never enter the snapshot or the local settings. */
internal class LedgerSync(
    private val scope: String,
    private val key: String,
    private val password: String,
    private val network: suspend (String) -> String,
    private val seal: suspend (String,String) -> String?,
    private val open: suspend (String,String) -> String?
) {
    init {
        require(scope=="personal" || scope=="business")
        require(Regex("[a-f0-9]{64}").matches(key) && password.length in 12..128)
    }
    private var revision=0L
    private var base:String?=null
    private var blocked:String?=null
    private fun stop(reason:String):String { blocked=reason; return reason }
    val stopped get() = blocked!=null

    suspend fun tick(business: BusinessRepository, personal: PersonalRepository?):String {
        blocked?.let { return it }
        val individual=scope=="personal"
        if (individual && personal?.durable!=true) return stop("التخزين الشخصي غير متاح")
        if (!individual && (!business.hasDurableStore || business.demoRole!=DemoRole.OWNER))
            return stop("أوقفت المزامنة التجارية. يلزم المالك ودفتر محفوظ.")
        if (individual && personal!!.saving) return "بانتظار الحفظ المحلي"
        fun local() = if(individual) personal!!.exportBackup() else business.exportBusinessBackup()
        suspend fun call(command:String,body:String="") =
            network("$key|$scope|$command|$revision|$body").split('|',limit=3)
        val before=local()
        val reply=call("get")
        val conflict="تعارض بين الدفترين. توقفت المزامنة دون استبدال البيانات. احتفظ بنسخة من الجهازين للمراجعة."
        val failed="انقطع الاتصال، ستعاد المحاولة تلقائيًا"
        if (reply.first()=="expired") return stop("انتهى الربط. أنشئ رمز جهاز جديدًا.")
        val version=reply.getOrNull(1)?.toLongOrNull() ?: return failed
        if(version<revision) return stop(conflict)
        if(reply.first()=="data" && version>revision && reply.size==3){
            val plain=open(reply[2],password) ?: return stop("فشل فتح الدفتر. راجع كلمة التشفير.")
            val prefix="OYO-SYNC-1|$scope|$version|"
            if(!plain.startsWith(prefix)) return stop("النسخة لا تطابق الدفتر أو الإصدار")
            val incoming=plain.removePrefix(prefix)
            if(local()!=before) return "تغير الدفتر أثناء المزامنة. ستعاد المقارنة."
            if(incoming!=before){
                if(base!=null && base!=before)return stop(conflict)
                // After a restart, prove that this device still holds the exact parent
                // before fast-forwarding a nonempty ledger. Never infer ancestry from time.
                val initial = base==null
                val empty = if(individual) personal!!.emptyForSync else business.emptyForSync
                if(initial && !empty) {
                    if(version<2L) return stop(conflict)
                    val prior = network("$key|$scope|previous|$version|").split('|',limit=3)
                    if(prior.first()=="expired") return stop("انتهى الربط")
                    if(prior.size!=3 || prior.first()!="data") return failed
                    if(prior[1]!=(version-1).toString() ||
                        open(prior[2], password)!="OYO-SYNC-1|$scope|${version-1}|$before") return stop(conflict)
                    if(local()!=before) return "تغير الدفتر أثناء المطابقة"
                }
                val ok=if(individual) personal!!.perform { acceptSync(before,incoming,initial && empty) }
                    else business.acceptSync(before,incoming,initial && empty)
                if(!ok)return stop(conflict)
            }
            revision=version
            base=local()
            return "تمت مطابقة النسخة $version"
        }
        if(reply.first()!="same" || revision!=version)return failed
        if(before==base)return "متزامن • إصدار $revision"
        if(revision==0L && (if(individual) personal!!.emptyForSync else business.emptyForSync))
            return "بانتظار أول عملية أو نسخة من الجهاز الآخر"
        val encrypted=seal("OYO-SYNC-1|$scope|${revision+1}|$before",password)
            ?: return stop("تعذر تشفير الدفتر. تحقق من حجمه.")
        if(!individual && business.demoRole!=DemoRole.OWNER)return stop("تغيّرت الصلاحية")
        val saved=call("put",encrypted)
        if(saved.first()=="conflict")return stop(conflict)
        if(saved.first()=="expired")return stop("انتهى الربط")
        if(saved.first()!="saved" || saved.getOrNull(1)?.toLongOrNull()!=revision+1)return failed
        revision++
        base=before
        return "حُفظ الإصدار $revision"
    }
}
