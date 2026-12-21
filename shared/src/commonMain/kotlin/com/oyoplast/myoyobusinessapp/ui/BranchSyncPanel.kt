package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.ui.screens.Panel
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

private data class RemoteBranch(val id:String,val label:String)

internal fun readBranchLink(books:DeviceBooks,id:String):BookLink = BookLink().also { link ->
    link.bound.value=runCatching { books.setting("connect.book.$id").orEmpty() }.getOrDefault("")
    link.syncEnabled.value=runCatching { books.setting("sync.enabled.$id")=="yes" }.getOrDefault(false)
    if(link.syncEnabled.value)link.syncMessage.value=runCatching{books.setting("sync.last.$id").orEmpty()}.getOrDefault("")
}

@Composable
internal fun BranchSyncPanel(books:DeviceBooks, selected:String?, label:String, link:BookLink?,
    onImported:(String)->Unit) {
    val call=postingReader()
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var remote by remember { mutableStateOf<List<RemoteBranch>>(emptyList()) }
    var remoteOwner by remember { mutableStateOf("") }
    var confirmLocal by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf<RemoteBranch?>(null) }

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
        check(me["googleLinked"]?.jsonPrimitive?.booleanOrNull==true) {"اربط هوية Google بحساب أويو أولًا"}
        check((me["books"] as? JsonArray)?.any { it.jsonPrimitive.contentOrNull=="business" }==true) {"فعّل الدفتر التجاري أولًا"}
        return me["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: error("تعذر التحقق من الحساب")
    }
    fun runAction(action:suspend ()->Unit) {
        if(busy)return
        busy=true;message=""
        scope.launch {
            try { action() }
            catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.message?.take(180) ?: "تعذر إكمال الطلب"}
            finally { busy=false }
        }
    }
    fun bind(id:String,owner:String) {
        val previous=books.setting("connect.book.$id").orEmpty()
        check(previous.isBlank()||previous==owner) {"الفرع مربوط بحساب آخر؛ لن يُنقل"}
        check(books.saveSetting("connect.book.$id",owner)) {"تعذر حفظ هوية الفرع"}
        check(books.saveSetting("sync.enabled.$id","yes")) {"تعذر حفظ تفعيل المزامنة"}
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
            Text(link.syncMessage.value.ifBlank { "المزامنة غير مفعّلة لهذا الفرع" },color=OyoCss.mutedForeground)
            Text("للفرع نسخة مستقلة. ترحيل مستندات Connect يبقى للدفتر التجاري الرئيسي.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={
                if(link.syncEnabled.value){
                    if(books.saveSetting("sync.enabled.$selected","no"))link.syncEnabled.value=false
                    else message="تعذر حفظ الإيقاف"
                }else confirmLocal=true
            },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(link.syncEnabled.value)"إيقاف مزامنة الفرع" else "ربط ومزامنة هذا الفرع")}
        } else {
            Text("استعد فرعًا من حساب أويو نفسه دون دمجه مع المحل الرئيسي.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={runAction {
                remote=emptyList();remoteOwner=""
                val uid=owner()
                remote=parse(request("branch-list",uid));remoteOwner=uid
                if(remote.isEmpty())message="لا توجد فروع سحابية مرتبطة حتى الآن"
            }},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("عرض فروع الحساب السحابية")}
            remote.forEach { branch ->
                val local=books.names().any { it.substringBefore(':')==branch.id }
                ListItem(headlineContent={Text(branch.label)},supportingContent={Text(if(local)"موجود على هذا الجهاز" else "نسخة سحابية مستقلة")},
                    trailingContent={TextButton(enabled=!busy,onClick={confirmImport=branch}){Text(if(local)"تفعيل" else "استعادة")}})
                HorizontalDivider()
            }
        }
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodySmall)
    }
    if(confirmLocal&&selected!=null&&link!=null)AlertDialog(onDismissRequest={confirmLocal=false},
        title={Text("ربط الفرع بحساب أويو")},text={Text("ستُزامن بيانات «$label» في مساحة مستقلة. لن تُستبدل بيانات متعارضة.")},
        confirmButton={TextButton(onClick={confirmLocal=false;runAction{
            val uid=owner()
            val previous=books.setting("connect.book.$selected").orEmpty()
            check(previous.isBlank()||previous==uid) {"الفرع مربوط بحساب مختلف"}
            request("branch-register",uid){put("scope",selected);put("label",label)}
            bind(selected,uid)
            link.bound.value=uid;link.syncEnabled.value=true;message="تم الربط، بانتظار مطابقة النسخة"
        }}){Text("ربط")}},dismissButton={TextButton(onClick={confirmLocal=false}){Text("إلغاء")}})
    confirmImport?.let { branch ->
        AlertDialog(onDismissRequest={confirmImport=null},title={Text("استعادة "+branch.label)},
            text={Text("سيُفتح الفرع كمحل مستقل. لن يتم حذف الدفاتر الموجودة أو دمجها.")},
            confirmButton={TextButton(onClick={confirmImport=null;runAction{
                val uid=owner();check(uid==remoteOwner) {"تغير الحساب، أعد تحميل الفروع"}
                val available=parse(request("branch-list",uid)).any { it.id==branch.id }
                check(available) {"الفرع غير متاح"}
                check(books.importShop(branch.id,branch.label)) {"تعذر فتح الفرع"}
                bind(branch.id,uid)
                remote=emptyList();onImported(branch.id)
                message="بدأت مطابقة الفرع"
            }}){Text("استعادة ومزامنة")}},dismissButton={TextButton(onClick={confirmImport=null}){Text("إلغاء")}})
    }
}
