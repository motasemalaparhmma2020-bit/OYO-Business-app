package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import kotlin.uuid.Uuid
import kotlin.uuid.ExperimentalUuidApi

/** One route for the financial identity and documents, shared by the two local books. */
internal val LocalExchangeNavigation = staticCompositionLocalOf<((String) -> Unit)?> { null }
val LocalOyoSessionReady = staticCompositionLocalOf<(() -> Unit)> { {} }
val LocalOyoInboxRequest = staticCompositionLocalOf { 0 }

internal fun oyoPhone(raw: String): String {
    val normalized = raw.trim().filterNot { it in " ()-" }.map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    val national = normalized.removePrefix("+967").removePrefix("00967")
    return if (Regex("7[0-9]{8}").matches(national)) "+967$national" else ""
}
private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.num(key: String) = (get(key) as? JsonPrimitive)?.longOrNull ?: 0L
private fun JsonObject.obj(key: String) = get(key) as? JsonObject ?: JsonObject(emptyMap())
private fun label(kind: String) = when(kind) {
    "pay" -> "سند صرف"; "receive" -> "سند قبض"; "sale" -> "فاتورة بيع"; "buy" -> "فاتورة شراء"; else -> "مستند"
}
private fun statusName(state:String) = when(state) {
    "pending" -> "بانتظار المراجعة"; "accepted" -> "معتمد"; "rejected" -> "مرفوض"
    "waiting" -> "معلق"; "edit" -> "طلب تعديل"; "cancelled" -> "ملغى"; else -> "قيد المراجعة"
}
private class ExchangeException(val status:Int, message:String): Exception(message)
private suspend fun api(call:suspend (String)->String, request:JsonObject):JsonElement {
    val raw=call("api|"+request.toString())
    val status=raw.substringBefore('\n').toIntOrNull() ?: 0
    val body=runCatching { Json.parseToJsonElement(raw.substringAfter('\n',"{}")) }.getOrNull()
    if(status !in 200..299 || body==null) throw ExchangeException(status,
        (body as? JsonObject)?.str("error")?.takeIf{it.isNotBlank()} ?: "تعذر الاتصال. تحقق من الإنترنت وحاول مجددًا.")
    return body
}
private fun req(op:String, uid:String?=null, fields:JsonObjectBuilder.()->Unit={}):JsonObject=buildJsonObject {
    put("op",op); if(uid!=null)put("uid",uid); fields()
}
internal data class Line(val name:String,val qty:Long,val price:Long)
internal fun invoiceLines(text:String):List<Line>? {
    val rows=text.trim().lines().filter{it.isNotBlank()}
    if(rows.size !in 1..100)return null
    return rows.map { row->
        val p=row.split('|').map{it.trim()}; if(p.size!=3)return null
        val q=p[1].toLongOrNull()?:return null;val price=p[2].toLongOrNull()?:return null
        if(p[0].isBlank()||p[0].length>100||q !in 1..1_000_000||price !in 1..1_000_000_000||q>1_000_000_000_000L/price)return null
        Line(p[0],q,price)
    }
}
@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun OyoExchangeScreen(initialPage:String, initialName:String, initialPhone:String,
    defaultKind:String, close:()->Unit) {
    val call=postingReader()
    val nativeReady=LocalOyoSessionReady.current
    val advanced=connectLauncher()
    val scope=rememberCoroutineScope()
    var me by remember{mutableStateOf<JsonObject?>(null)}
    var loaded by remember{mutableStateOf(false)}
    var onlineError by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var page by remember(initialPage){mutableStateOf(initialPage)}
    var name by remember{mutableStateOf(initialName.take(70))}
    var phone by remember{mutableStateOf(oyoPhone(initialPhone).removePrefix("+967"))}
    var kind by remember{mutableStateOf(defaultKind)}
    var rows by remember{mutableStateOf<List<JsonObject>>(emptyList())}
    var recipient by remember{mutableStateOf("")}
    var peer by remember{mutableStateOf<JsonObject?>(null)}
    var type by remember{mutableStateOf("pay")}
    var amount by remember{mutableStateOf("")}
    var items by remember{mutableStateOf("")}
    var note by remember{mutableStateOf("")}
    var pending by remember{mutableStateOf<JsonObject?>(null)}
    var pendingLabel by remember{mutableStateOf("")}
    var review by remember{mutableStateOf<JsonObject?>(null)}
    var verifyAmount by remember{mutableStateOf("")}
    var verifyRef by remember{mutableStateOf("")}
    var verifyPhone by remember{mutableStateOf("")}
    var checked by remember{mutableStateOf(false)}
    var reason by remember{mutableStateOf("")}
    var success by remember{mutableStateOf("")}
    suspend fun readRows(account:JsonObject) {
        rows=(api(call,req("list",account.str("id"))) as? JsonArray)?.mapNotNull{it as? JsonObject} ?: emptyList()
    }
    suspend fun loadAccount() {
        try {
            val account=api(call,req("me")) as JsonObject
            me=account;nativeReady();readRows(account)
        }catch(e:CancellationException){throw e}
        catch(e:ExchangeException){if(e.status==401){me=null;rows=emptyList()}else onlineError=e.message.orEmpty()}
        catch(_:Exception){onlineError="تعذر التحقق من الحساب. حاول مجددًا."}
        finally{loaded=true}
    }
    fun runAction(action:suspend ()->Unit) {
        if(busy)return
        busy=true;onlineError="";success=""
        scope.launch {
            try{action()}catch(e:CancellationException){throw e}
            catch(e:ExchangeException){onlineError=e.message.orEmpty();if(e.status==401){me=null;rows=emptyList();pending=null;review=null}}
            catch(_:Exception){onlineError="تعذر إكمال العملية. تحقق من الاتصال."}
            finally{busy=false}
        }
    }
    LaunchedEffect(Unit){busy=true;try{loadAccount()}finally{busy=false}}
    LaunchedEffect(me?.str("id")){
        val account=me ?: return@LaunchedEffect
        while(true){
            delay(15000)
            if(!busy)try{readRows(account)}catch(e:CancellationException){throw e}catch(_:Exception){}
        }
    }
    val account=me
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("OYO",color=OyoCss.primary,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f));TextButton(onClick=close){Text("رجوع")}
        }
        Text(if(account==null)"حساب أويو" else "المعاملات المالية",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(onlineError.isNotBlank())Text(onlineError,color=MaterialTheme.colorScheme.error)
        if(success.isNotBlank())Text(success,color=OyoCss.success)
        if(!loaded)Text("جاري التحقق من حسابك...")
        else if(account==null){
            if(onlineError.isNotBlank()) OutlinedButton(onClick={runAction{loadAccount()}},enabled=!busy){Text("إعادة التحقق")}
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Text("اسم واحد ورقم هاتف واحد",style=MaterialTheme.typography.titleLarge)
                    Text("تُستخدم هذه الهوية في تبادل السندات والفواتير والإشعارات. يمكنك متابعة العمل المحلي دون اتصال.")
                    OutlinedTextField(name,{name=it.take(70)},label={Text("الاسم الكامل أو التجاري")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                    OutlinedTextField(phone,{phone=it.take(18)},label={Text("رقم الهاتف اليمني +967")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        listOf("personal" to "فرد","shop" to "نشاط تجاري").forEach{(id,title)->
                            FilterChip(selected=kind==id,onClick={kind=id},label={Text(title)},enabled=!busy)
                        }
                    }
                    Button(onClick={runAction{
                        api(call,req("login"){put("phone",oyoPhone(phone));put("name",name.trim());put("kind",kind)})
                        loadAccount()
                    }},enabled=!busy && oyoPhone(phone).isNotEmpty() && name.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("متابعة")}
                    Text("الحساب السابق لا يُفتح بالرقم وحده؛ استخدم جهاز التسجيل.",style=MaterialTheme.typography.bodySmall)
                }
            }
        }else{
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=OyoCss.primary)){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(account.str("name"),color=Color.White,style=MaterialTheme.typography.titleLarge)
                    Text(account.str("phone"),color=Color.White)
                    Text("حساب متصل بخدمة التبادل",color=Color.White)
                }
            }
            val incoming=rows.count{it.str("peer")==account.str("id") && it.str("status")=="pending"}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("send" to "إرسال","inbox" to "الوارد ($incoming)","all" to "السجل").forEach{(id,title)->
                    FilterChip(selected=page==id,onClick={page=id},label={Text(title)},modifier=Modifier.weight(1f))
                }
            }
            if(page=="send"){
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        Text("المستلم",style=MaterialTheme.typography.titleMedium)
                        OutlinedTextField(recipient,{recipient=it.take(18);peer=null},label={Text("رقم الهاتف +967")},singleLine=true,
                            modifier=Modifier.fillMaxWidth(),enabled=!busy)
                        OutlinedButton(onClick={runAction{peer=api(call,req("lookup",account.str("id")){put("phone",oyoPhone(recipient))}) as JsonObject}},
                            enabled=!busy&&oyoPhone(recipient).isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text("بحث عن مشترك")}
                        peer?.let{Text(it.str("name")+" • "+it.str("phone"),color=OyoCss.success,fontWeight=FontWeight.Bold)}
                        listOf(listOf("pay","receive"),listOf("sale","buy")).forEach{group->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){group.forEach{id->FilterChip(selected=type==id,onClick={type=id},label={Text(label(id))})}}
                        }
                        val invoice=type in listOf("sale","buy")
                        val parsed=if(invoice)invoiceLines(items)else emptyList()
                        val total=if(invoice)parsed?.sumOf{it.qty*it.price}?:0 else amount.toLongOrNull()?:0
                        if(invoice){
                            OutlinedTextField(items,{items=it.take(12000)},label={Text("الأصناف: الاسم | الكمية | السعر")},modifier=Modifier.fillMaxWidth(),enabled=!busy,minLines=3)
                            Text("الإجمالي: $total ر.ي")
                        }else OutlinedTextField(amount,{amount=it.filter{ch->ch in '0'..'9'}.take(12)},label={Text("المبلغ بالريال اليمني")},modifier=Modifier.fillMaxWidth(),singleLine=true,enabled=!busy)
                        OutlinedTextField(note,{note=it.take(300)},label={Text("البيان (اختياري)")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
                        Button(onClick={
                            val target=peer ?: return@Button
                            pendingLabel=label(type)+" إلى "+target.str("name")+" • "+target.str("phone")+"\n"+total+" ر.ي\n"+note
                            pending=req("send",account.str("id")){
                                put("id",Uuid.random().toString());put("peer",target.str("id"));put("kind",type);put("amount",total)
                                put("method",if(invoice)"credit" else "cash");put("reference","");put("note",note.trim())
                                put("items",buildJsonArray{parsed.orEmpty().forEach{line->add(buildJsonObject{put("name",line.name);put("qty",line.qty);put("price",line.price);put("free",0);put("discount",0)})}})
                            }
                        },enabled=!busy&&peer!=null&&total in 1..1_000_000_000_000L&&parsed!=null,modifier=Modifier.fillMaxWidth()){Text("مراجعة وإرسال")}
                        Text("يوثّق أويو المستند ولا يحوّل أموالًا.",style=MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                OutlinedButton(onClick={runAction{readRows(account)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("تحديث المعاملات")}
                val visible=if(page=="inbox")rows.filter{it.str("peer")==account.str("id")}else rows
                if(visible.isEmpty())Text("لا توجد معاملات في هذا العرض.")
                visible.forEach{row->
                    val body=row.obj("body")
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text(label(body.str("kind"))+" • "+row.str("name"),fontWeight=FontWeight.Bold)
                            Text(body.num("amount").toString()+" ر.ي",style=MaterialTheme.typography.titleLarge,color=OyoCss.primary)
                            Text(statusName(row.str("status"))); if(body.str("note").isNotBlank())Text(body.str("note"))
                            OutlinedButton(onClick={review=row;verifyAmount="";verifyRef="";verifyPhone="";checked=false;reason=""},enabled=!busy){Text("عرض المستند")}
                        }
                    }
                }
            }
            if(advanced!=null) TextButton(onClick=advanced){Text("خيارات المستندات المتقدمة")}
        }
    }
    pending?.let{document->AlertDialog(onDismissRequest={if(!busy)pending=null},title={Text("تأكيد المستند")},text={Text(pendingLabel)},
        confirmButton={TextButton(onClick={runAction{
            api(call,document);pending=null;peer=null;recipient="";amount="";note="";items="";page="all"
            success="أُرسل المستند للمراجعة.";me?.let{readRows(it)}
        }},enabled=!busy){Text("إرسال")}},dismissButton={TextButton(onClick={pending=null},enabled=!busy){Text("تعديل")}})}
    review?.let{row->
        val body=row.obj("body");val canReview=account!=null&&row.str("peer")==account.str("id")&&row.str("status")=="pending"
        val reference=body.str("reference"); val beneficiary=body.str("beneficiary")
        val needsAdvanced=body.str("proofHash").isNotBlank() || body.str("reversal").isNotBlank()
        AlertDialog(onDismissRequest={if(!busy)review=null},title={Text(label(body.str("kind")))},
            text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(row.str("name")+" • "+row.str("phone"));Text(body.num("amount").toString()+" ر.ي");Text(statusName(row.str("status")))
                Text(body.str("note")); if(reference.isNotBlank())Text("المرجع: $reference")
                (body["items"] as? JsonArray)?.forEach{item->(item as? JsonObject)?.let{Text(it.str("name")+" • "+it.num("qty")+" × "+it.num("price")+" • مجاني "+it.num("free")+" • خصم "+it.num("discount"))}}
                if(canReview && needsAdvanced) {
                    Text("هذا المستند يتطلب مراجعة الإثبات أو طلب العكس في الخيارات المتقدمة.")
                    if(advanced!=null) TextButton(onClick={review=null;advanced()}){Text("فتح المراجعة الكاملة")}
                }
                if(canReview && !needsAdvanced){
                    OutlinedTextField(verifyAmount,{verifyAmount=it.take(16)},label={Text("المبلغ المطابق")},singleLine=true)
                    if(reference.isNotBlank())OutlinedTextField(verifyRef,{verifyRef=it.take(60)},label={Text("المرجع المطابق")},singleLine=true)
                    if(beneficiary.isNotBlank())OutlinedTextField(verifyPhone,{verifyPhone=it.take(18)},label={Text("رقم المستفيد المطابق")},singleLine=true)
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked,{checked=it});Text("راجعت المستند والبيانات")}
                    OutlinedTextField(reason,{reason=it.take(200)},label={Text("سبب الرفض (إن وجد)")})
                    TextButton(onClick={runAction{api(call,req("decide",account?.str("id")){
                        put("id",row.str("id"));put("digest",row.str("digest"));put("action","rejected");put("reason",reason.trim())
                    });review=null;me?.let{readRows(it)}}},enabled=!busy&&reason.isNotBlank()){Text("رفض المستند")}
                }
            }},
            confirmButton={if(canReview && !needsAdvanced)TextButton(onClick={runAction{
                api(call,req("decide",account?.str("id")){put("id",row.str("id"));put("digest",row.str("digest"));put("action","accepted");put("amount",verifyAmount.toLong());put("reference",verifyRef);put("beneficiary",oyoPhone(verifyPhone));put("confirm",checked)})
                review=null;me?.let{readRows(it)}
            }},enabled=!busy&&checked&&verifyAmount.toLongOrNull()==body.num("amount")&&verifyRef==reference&&(beneficiary.isBlank()||oyoPhone(verifyPhone)==beneficiary)){Text("اعتماد")}
            else TextButton(onClick={review=null}){Text("إغلاق")}},
            dismissButton={TextButton(onClick={review=null},enabled=!busy){Text("رجوع")}})
    }
}

/** Financial alerts share the existing inventory/personal alert screens. No data from another account is cached. */
@Composable internal fun OyoFinancialAlerts() {
    val open = LocalExchangeNavigation.current ?: return
    val call=postingReader()
    var rows by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var connected by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while(true) {
            try {
                val account=api(call,req("me")) as JsonObject
                val uid=account.str("id")
                rows=(api(call,req("list",uid)) as? JsonArray)?.mapNotNull{it as? JsonObject}
                    ?.filter{it.str("peer")==uid && it.str("status")=="pending" ||
                        it.str("author")==uid && it.str("status")!="pending"}?.take(5).orEmpty()
                connected=true;unavailable=false
            } catch(e:CancellationException){throw e}
            catch(_:Exception){rows=emptyList();connected=false;unavailable=true}
            delay(15000)
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("الإشعارات المالية",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            if(connected && rows.isEmpty())Text("لا توجد تحديثات مالية للمراجعة.")
            if(unavailable)Text("افتح حساب أويو للتحقق من اتصال المعاملات.")
            rows.forEach { row ->
                val body=row.obj("body")
                Text(label(body.str("kind"))+" • "+row.str("name"))
                Text(statusName(row.str("status"))+" • "+body.num("amount")+" ر.ي",color=OyoCss.primary)
                HorizontalDivider()
            }
            OutlinedButton(onClick={open("all")},modifier=Modifier.fillMaxWidth()){Text(if(connected)"عرض المعاملات" else "فتح حساب أويو")}
        }
    }
}
