package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.ui.screens.Panel
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

private data class RemoteBranch(val id:String,val label:String)

internal fun readBranchLink(books:DeviceBooks,id:String):BookLink = BookLink().also { link ->
    link.bound.value=runCatching { books.setting("connect.book.$id").orEmpty() }.getOrDefault("")
    link.syncEnabled.value=runCatching { books.setting("sync.enabled.$id")=="yes" }.getOrDefault(false)
    if(link.syncEnabled.value)link.syncMessage.value=runCatching{books.setting("sync.last.$id").orEmpty()}.getOrDefault("")
}

/**
 * Branch and book sync is fully automatic: the panel only reports status.
 * There is no button, toggle or prompt that asks the user to enable, disable or pair sync.
 */
@Composable
internal fun BranchSyncPanel(books:DeviceBooks, selected:String?, label:String, link:BookLink?,
    onImported:(String)->Unit) {
    val call=postingReader()
    var message by remember { mutableStateOf("") }
    var settled by remember(books, selected) { mutableStateOf(false) }

    suspend fun request(op:String,owner:String?=null,fields:JsonObjectBuilder.()->Unit={}):JsonElement {
        val raw=call("api|"+buildJsonObject { put("op",op);if(owner!=null)put("uid",owner);fields() }.toString())
        val response=runCatching { Json.parseToJsonElement(raw.substringAfter('\n',"{}")) }.getOrNull()
        val code=raw.substringBefore('\n').toIntOrNull() ?: 0
        check(code in 200..299 && response!=null) {
            (response as? JsonObject)?.get("error")?.jsonPrimitive?.contentOrNull ?: "تعذر الاتصال بالخادم"
        }
        return requireNotNull(response)
    }
    suspend fun owner():String {
        val me=request("me") as JsonObject
        check(me["googleLinked"]?.jsonPrimitive?.booleanOrNull==true) {"تُستكمل المزامنة تلقائياً بعد ربط هوية Google بحساب أويو"}
        check((me["books"] as? JsonArray)?.any { it.jsonPrimitive.contentOrNull=="business" }==true) {"تُستكمل المزامنة تلقائياً بعد تهيئة الدفتر التجاري في حساب أويو"}
        return me["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: error("تعذر التحقق من الحساب")
    }
    fun bind(id:String,owner:String):Boolean {
        val previous=books.setting("connect.book.$id").orEmpty()
        if(previous.isNotBlank() && previous!=owner)return false
        return books.activateSync(id,owner)
    }
    fun parse(data:JsonElement):List<RemoteBranch> = (data as? JsonArray)?.mapNotNull {
        val obj=it as? JsonObject ?:return@mapNotNull null
        val id=obj["scope"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val name=obj["label"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if(Regex("shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}").matches(id)&&name.length in 1..48)RemoteBranch(id,name) else null
    }.orEmpty()

    Panel(Modifier.fillMaxWidth()) {
        Text("مزامنة الفروع والدفاتر",style=MaterialTheme.typography.titleMedium)
        if(selected!=null&&link!=null) {
            Text(link.syncMessage.value.ifBlank {
                if(link.syncEnabled.value) "المزامنة التلقائية تعمل لهذا الفرع."
                else "المزامنة تبدأ تلقائياً بعد ربط هوية Google بحساب أويو."
            },color=OyoCss.mutedForeground)
            Text("للفرع نسخة مستقلة. ترحيل المستندات المتبادلة يبقى للدفتر التجاري الرئيسي.",style=MaterialTheme.typography.bodySmall)
        } else {
            Text("تُستعاد فروع حساب أويو وتُربط تلقائياً على هذا الجهاز دون أي تفعيل يدوي.",style=MaterialTheme.typography.bodySmall)
        }
        if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodySmall)
    }

    LaunchedEffect(books, selected, label) {
        if(settled)return@LaunchedEffect
        settled=true
        try {
            val uid=owner()
            if(selected!=null&&link!=null) {
                if(!link.syncEnabled.value||link.bound.value.orEmpty().isBlank()) {
                    val previous=books.setting("connect.book.$selected").orEmpty()
                    if(previous.isNotBlank()&&previous!=uid){message="الفرع مربوط بحساب آخر؛ لن يُنقل";return@LaunchedEffect}
                    request("branch-register",uid){put("scope",selected);put("label",label)}
                    if(bind(selected,uid)) {
                        link.bound.value=uid;link.syncEnabled.value=true
                        link.syncMessage.value="المزامنة التلقائية تعمل لهذا الفرع."
                        message="تم ربط الفرع تلقائياً"
                    } else message="تعذر حفظ ربط الفرع على هذا الجهاز"
                }
            } else {
                val remote=parse(request("branch-list",uid))
                var restored=0
                for(branch in remote) {
                    if(!books.importShop(branch.id,branch.label))continue
                    val previous=books.setting("connect.book.${branch.id}").orEmpty()
                    if(previous.isNotBlank()&&previous!=uid)continue
                    if(bind(branch.id,uid)){restored++;onImported(branch.id)}
                }
                message=when {
                    restored>0 -> "تمت استعادة $restored فرع تلقائياً"
                    remote.isEmpty() -> "لا توجد فروع على حساب أويو بعد"
                    else -> "كل الفروع مستعادة على هذا الجهاز"
                }
            }
        }
        catch(e:CancellationException){throw e}
        catch(e:Exception){message=e.message?.take(180) ?: "تتم المزامنة تلقائياً عند توفر الحساب"}
    }
}
