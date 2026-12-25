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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import kotlin.uuid.Uuid
import kotlin.uuid.ExperimentalUuidApi

/** One route for the financial identity and documents, shared by the two local books. */
internal val LocalExchangeNavigation = staticCompositionLocalOf<((String) -> Unit)?> { null }
val LocalOyoGoogleIdentity = staticCompositionLocalOf<(suspend (String, String) -> String)?> { null }
val LocalOyoSiteOrigin = staticCompositionLocalOf<(() -> String)?> { null }

/** Google refuses the consent popup when the browser origin is missing from the OAuth client.
 *  The page cannot read that popup, so the only useful hint is the exact origin to allow-list. */
internal fun googleOriginHint(origin: String): String =
    if (origin.isBlank()) "" else
        " وإن ظهر خطأ origin_mismatch من Google فأضف هذا المصدر إلى Authorized JavaScript origins " +
        "في نفس معرّف العميل داخل Google Cloud Console: " + origin

val LocalOyoSessionReady = staticCompositionLocalOf<(() -> Unit)> { {} }
val LocalOyoInboxRequest = staticCompositionLocalOf { 0 }
val LocalOyoJaibCapture = staticCompositionLocalOf<((String) -> String)?> { null }
val LocalOyoReceiptReader = staticCompositionLocalOf<(suspend (String) -> String)?> { null }
val LocalOyoProofPicker = staticCompositionLocalOf<(((String) -> Unit) -> Unit)?> { null }
val LocalOyoProofPreview = staticCompositionLocalOf<@Composable (String) -> Unit> { { Text("معاينة الصورة غير متاحة على هذه المنصة.") } }

internal fun oyoPhone(raw: String): String {
    val normalized = raw.trim().filterNot { it in " ()-" }.map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    val national = normalized.removePrefix("+967").removePrefix("00967")
    return if (Regex("7[0-9]{8}").matches(national)) "+967$national" else ""
}
internal fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.num(key: String) = (get(key) as? JsonPrimitive)?.longOrNull ?: 0L
private fun JsonObject.books():List<String> = (get("books") as? JsonArray)?.mapNotNull{(it as? JsonPrimitive)?.contentOrNull}?.filter{it=="personal"||it=="business"}?.takeIf{it.isNotEmpty()} ?: listOf(if(str("kind")=="personal")"personal" else "business")
private fun bookLabel(book:String)=if(book=="personal")"الدفتر الشخصي" else "الدفتر التجاري"
private fun JsonObject.obj(key: String) = get(key) as? JsonObject ?: JsonObject(emptyMap())
private fun label(kind: String) = when(kind) {
    "pay" -> "سند صرف"; "receive" -> "سند قبض"; "sale" -> "فاتورة بيع"; "buy" -> "فاتورة شراء"; else -> "مستند"
}
private fun statusName(state:String) = when(state) {
    "pending" -> "بانتظار المراجعة"; "accepted" -> "معتمد"; "rejected" -> "مرفوض"
    "waiting" -> "معلق"; "edit" -> "طلب تعديل"; "cancelled" -> "ملغى"; else -> "قيد المراجعة"
}
internal class ExchangeException(val status:Int, message:String): Exception(message)
internal suspend fun api(call:suspend (String)->String, request:JsonObject):JsonElement {
    val raw=call("api|"+request.toString())
    val status=raw.substringBefore('\n').toIntOrNull() ?: 0
    val body=runCatching { Json.parseToJsonElement(raw.substringAfter('\n',"{}")) }.getOrNull()
    if(status !in 200..299 || body==null) throw ExchangeException(status,
        (body as? JsonObject)?.str("error")?.takeIf{it.isNotBlank()} ?: "تعذر الاتصال. تحقق من الإنترنت وحاول مجددًا.")
    return body
}
internal fun req(op:String, uid:String?=null, fields:JsonObjectBuilder.()->Unit={}):JsonObject=buildJsonObject {
    put("op",op); if(uid!=null)put("uid",uid); fields()
}
internal data class Line(val name:String,val qty:Long,val price:Long,val free:Long=0,val discount:Long=0)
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
    defaultKind:String, close:()->Unit, enableLocalSync:((String,String)->Boolean)?=null, syncEnabled:Boolean=false,
    canEnableBook:((String,String)->Boolean)?=null) {
    val call=postingReader()
    val nativeReady=LocalOyoSessionReady.current
    val googleIdentity=LocalOyoGoogleIdentity.current
    val originHint=googleOriginHint(LocalOyoSiteOrigin.current?.invoke().orEmpty())
    val receiptReader=LocalOyoReceiptReader.current
    val jaibCapture=LocalOyoJaibCapture.current
    var captureEnabled by remember{mutableStateOf(jaibCapture?.invoke("status")=="enabled")}
    val nativePicker=LocalOyoProofPicker.current
    val browserPicker=platformProofPicker()
    val pickProof=nativePicker?:browserPicker
    val viewer=platformProofViewer()
    val documentAction=platformDocumentAction()
    val previewProof=LocalOyoProofPreview.current
    val currentBook=if(defaultKind=="personal")"personal" else "business"
     val scope=rememberCoroutineScope()
    var me by remember{mutableStateOf<JsonObject?>(null)}
    var loaded by remember{mutableStateOf(false)}
    var onlineError by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    val requestedId=initialPage.takeIf{it.startsWith("record/")}?.substringAfter("/")
    val requestedKind=initialPage.substringAfter("send/","").takeIf{it in listOf("pay","receive","sale","buy")}
    var page by remember(initialPage){mutableStateOf(when{
        initialPage.startsWith("send")->"send"
        requestedId!=null->"record"
        initialPage=="all"->"history"
        else->initialPage
    })}
    var openedRecord by remember(initialPage){mutableStateOf(false)}
    var name by remember{mutableStateOf(initialName.take(70))}
    var phone by remember{mutableStateOf(oyoPhone(initialPhone).removePrefix("+967"))}
    var kind by remember{mutableStateOf(defaultKind)}
    var rows by remember{mutableStateOf<List<JsonObject>>(emptyList())}
    var recipient by remember{mutableStateOf("")}
    var peer by remember{mutableStateOf<JsonObject?>(null)}
    var lookupBusy by remember{mutableStateOf(false)}
    var lookupError by remember{mutableStateOf("")}
    var lookupAttempt by remember{mutableStateOf(0)}
    var peerBook by remember{mutableStateOf("")}
    var favourites by remember{mutableStateOf<List<JsonObject>>(emptyList())}
    var statement by remember{mutableStateOf<List<JsonObject>?>(null)}
    var pushTestId by remember{mutableStateOf("")}
    var pushTestStatus by remember{mutableStateOf("")}
    var previous by remember{mutableStateOf("")}
    var type by remember(initialPage){mutableStateOf(requestedKind?:"pay")}
    var amount by remember{mutableStateOf("")}
    var lines by remember{mutableStateOf<List<Line>>(emptyList())}
    var lineName by remember{mutableStateOf("")}
    var lineQty by remember{mutableStateOf("")}
    var linePrice by remember{mutableStateOf("")}
    var lineFree by remember{mutableStateOf("")}
    var lineDiscount by remember{mutableStateOf("")}
    var note by remember{mutableStateOf("")}
    var method by remember{mutableStateOf("cash")}
    var referenceInput by remember{mutableStateOf("")}
    var beneficiaryInput by remember{mutableStateOf("")}
    var proof by remember{mutableStateOf("")}
    var receiptText by remember{mutableStateOf("")}
    var reviewProof by remember{mutableStateOf("")}
    var proofViewed by remember{mutableStateOf(false)}
    var history by remember{mutableStateOf<List<JsonObject>>(emptyList())}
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
        rows=if(currentBook in account.books()) (api(call,req("list",account.str("id")){put("scope",currentBook)}) as? JsonArray)?.mapNotNull{it as? JsonObject}.orEmpty() else emptyList()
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
    suspend fun authenticateGoogle() {
        val provider=googleIdentity ?: return
        val challenge=api(call,req("googleChallenge")) as JsonObject
        val idToken=try{provider(challenge.str("clientId"),challenge.str("nonce"))}
        catch(e:CancellationException){throw e}
        catch(_:Exception){onlineError="تعذر فتح تسجيل Google. تحقق من خدمات Google وإعداد OAuth لهذا التطبيق."+originHint;return}
        if(idToken.isBlank()) { onlineError="لم يكتمل اختيار حساب Google."+originHint; return }
        api(call,req("googleAuthenticate"){put("nonce",challenge.str("nonce"));put("idToken",idToken)})
        loadAccount()
        success="تم التحقق من هوية Google."
    }
    LaunchedEffect(Unit){busy=true;try{loadAccount()}finally{busy=false}}
    LaunchedEffect(me?.str("id"),me?.books(),currentBook){
        val account=me ?: return@LaunchedEffect
        while(true){
            delay(15000)
            if(!busy)try{readRows(account)}catch(e:CancellationException){throw e}catch(_:Exception){}
        }
    }
    val account=me
    LaunchedEffect(requestedId,rows){
        if(requestedId!=null&&!openedRecord){
            rows.firstOrNull{it.str("id")==requestedId}?.let{review=it;openedRecord=true}
        }
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("OYO",color=OyoCss.primary,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f));TextButton(onClick=close){Text("رجوع")}
        }
        Text(if(account==null) "حساب أويو" else when(page){"account"->"حساب أويو";"notifications"->"الإشعارات";"send"->label(type);"inbox"->"المستندات الواردة";"outbox"->"المستندات الصادرة";"record"->"تفاصيل المستند";else->"سجل المستندات"},style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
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
                    if(googleIdentity!=null)OutlinedButton(onClick={runAction{authenticateGoogle()}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("الدخول بحساب Google مرتبط")}
                    Text("الحساب السابق لا يُفتح بالرقم وحده؛ استخدم جهاز التسجيل أو حساب Google المرتبط.",style=MaterialTheme.typography.bodySmall)
                }
            }
        }else{
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=OyoCss.primary)){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(account.str("name"),color=Color.White,style=MaterialTheme.typography.titleLarge)
                    Text(account.str("phone"),color=Color.White)
                    Text(bookLabel(currentBook),color=Color.White)
                }
            }
            val googleLinked=(account["googleLinked"] as? JsonPrimitive)?.booleanOrNull==true
            if(page=="account" || currentBook !in account.books()) {
            if(googleLinked)Text("هوية Google مرتبطة بحساب أويو",color=OyoCss.success)
            else if(googleIdentity!=null)OutlinedButton(onClick={runAction{authenticateGoogle()}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("ربط Google بهوية أويو")}
            if(googleIdentity!=null){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(onClick={runAction{
                        val status=api(call,req("pushStatus",account.str("id"))) as JsonObject
                        if(status["pushConfigured"]?.jsonPrimitive?.booleanOrNull!=true){pushTestStatus="Firebase غير مهيأ على الخادم";return@runAction}
                        if(status["registered"]?.jsonPrimitive?.booleanOrNull!=true){nativeReady();pushTestStatus="لم يُسجل الجهاز بعد؛ أعد المحاولة";return@runAction}
                        pushTestId=(api(call,req("pushTest",account.str("id"))) as JsonObject).str("id")
                        pushTestStatus="أُدرج إشعار الاختبار للإرسال"
                    }},enabled=!busy){Text("اختبار الإشعارات")}
                    if(pushTestId.isNotBlank())TextButton(onClick={runAction{
                        val result=api(call,req("pushTestStatus",account.str("id")){put("id",pushTestId)}) as JsonObject
                        pushTestStatus=when{
                            result["displayed"]?.jsonPrimitive?.booleanOrNull==true -> "وصل إلى الجهاز وطُلب عرضه"
                            result["received"]?.jsonPrimitive?.booleanOrNull==true -> "وصل إلى الجهاز، لكن لم يُعرض؛ تحقق من الإذن"
                            result["submitted"]?.jsonPrimitive?.booleanOrNull==true -> "قبله Firebase؛ بانتظار إقرار الهاتف"
                            else -> "بانتظار Firebase"
                        }
                    }},enabled=!busy){Text("تحقق من الوصول")}
                }
                if(pushTestStatus.isNotBlank())Text(pushTestStatus,style=MaterialTheme.typography.bodySmall)
            }
            }
            // Sync switches itself on with no user action: linking Google is the only step.
            LaunchedEffect(account.str("id"), googleLinked, syncEnabled, currentBook, account.books()) {
                if (googleLinked && !syncEnabled && currentBook in account.books() && enableLocalSync != null) {
                    if (enableLocalSync(account.str("id"), account.str("phone")))
                        success="تم ربط الدفتر؛ المزامنة التلقائية تعمل في الخلفية."
                }
            }
            LaunchedEffect(account.str("id"), googleLinked, currentBook, account.books()) {
                if (googleLinked && currentBook !in account.books() &&
                    canEnableBook?.invoke(currentBook, account.str("phone")) == true) {
                    runCatching { api(call, req("enableBook", account.str("id")) { put("scope", currentBook) }) }
                    loadAccount()
                }
            }
            if(page=="account")Text(
                when {
                    syncEnabled -> "المزامنة التلقائية مفعّلة لهذا الدفتر."
                    googleLinked -> "جاري تجهيز المزامنة التلقائية..."
                    else -> "اربط هوية Google مرة واحدة؛ بعدها تعمل المزامنة تلقائيًا."
                },
                color=OyoCss.primary)
            if(page=="notifications"){
                OyoFinancialAlerts()
            }else if(currentBook !in account.books()){
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("المزامنة التلقائية",style=MaterialTheme.typography.titleLarge)
                        Text(if(googleLinked) "جاري تجهيز هذا الدفتر تلقائيًا للعمل مع حساب أويو..."
                            else "لا يوجد أي تفعيل يدوي؛ بعد ربط هوية Google بحساب أويو يعمل هذا الدفتر تلقائيًا.")
                    }
                }
            }else{
            if(page=="account"){
                Text("هذا الدفتر يعمل تلقائيًا مع حساب أويو؛ لا حاجة لأي تفعيل يدوي.")
            } else if(page=="send"){
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        Text("المستلم",style=MaterialTheme.typography.titleMedium)
                        if(previous.isNotBlank())Text("تصحيح مستند سابق • "+previous.take(8),color=OyoCss.primary)
                        OutlinedButton(onClick={runAction{
                            favourites=(api(call,req("favoriteList",account.str("id"))) as? JsonArray)?.mapNotNull{it as? JsonObject}.orEmpty()
                            if(favourites.isEmpty())success="لا توجد جهات مفضلة."
                        }},enabled=!busy){Text("الجهات المفضلة")}
                        favourites.forEach{f-> TextButton(enabled=!busy,onClick={
                            recipient=f.str("phone");peer=null;peerBook="";previous="";lookupAttempt++
                        }){Text(f.str("name")+" • "+f.str("phone"))}}
                        OutlinedTextField(recipient,{recipient=it.take(18);peer=null;peerBook="";previous="";lookupError="";lookupAttempt++},label={Text("رقم الهاتف +967")},singleLine=true,
                            modifier=Modifier.fillMaxWidth(),enabled=!busy)
                        val normalizedRecipient=oyoPhone(recipient)
                        LaunchedEffect(normalizedRecipient,account.str("id"),lookupAttempt){
                            peer=null;peerBook="";lookupError="";lookupBusy=false
                            if(normalizedRecipient.isNotEmpty()){
                                lookupBusy=true
                                try {
                                    delay(450)
                                    val result=api(call,req("lookup",account.str("id")){put("phone",normalizedRecipient)}) as JsonObject
                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                    if(oyoPhone(recipient)==normalizedRecipient){
                                        peer=result;peerBook=result.books().singleOrNull().orEmpty()
                                    }
                                }catch(e:CancellationException){throw e}
                                catch(e:ExchangeException){lookupError=if(e.status==404) "لا يوجد حساب مسجل بهذا الرقم." else e.message.orEmpty()}
                                catch(_:Exception){lookupError="تعذر البحث. تحقق من الاتصال وأعد المحاولة."}
                                finally{lookupBusy=false}
                            }
                        }
                        if(lookupBusy)Text("جارٍ البحث عن صاحب الرقم...",style=MaterialTheme.typography.bodySmall)
                        if(lookupError.isNotBlank()){
                            Text(lookupError,color=OyoCss.destructive)
                            TextButton(onClick={lookupAttempt++},enabled=!lookupBusy&&!busy){Text("إعادة البحث")}
                        }
                        peer?.let{ target->
                            Text(target.str("name")+" • "+target.str("phone"),color=OyoCss.success,fontWeight=FontWeight.Bold)
                            val shopBits=listOfNotNull(
                                target.str("shop_name").takeIf{it.isNotBlank()}?.let{"المحل: $it"},
                                target.str("activity").takeIf{it.isNotBlank()}?.let{"النشاط: $it"},
                                target.str("activity_type").takeIf{it.isNotBlank()}?.let{
                                    when(it){"wholesale"->"جملة";"retail"->"تجزئة";"both"->"جملة وتجزئة";else->""}.takeIf{c->c.isNotBlank()}
                                },
                                listOf("governorate","district","azla","area","market").map{target.str(it)}.filter{it.isNotBlank()}.joinToString(" · ").takeIf{it.isNotBlank()}
                            )
                            if(shopBits.isNotEmpty()){
                                Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                                    shopBits.forEach{ bit-> Text(bit,style=MaterialTheme.typography.bodySmall,color=OyoCss.mutedForeground) }
                                }
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                target.books().forEach{b->FilterChip(selected=peerBook==b,onClick={peerBook=b},label={Text(bookLabel(b))},enabled=!busy&&previous.isBlank())}
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                TextButton(onClick={runAction{
                                    val remove=(target["favourite"] as? JsonPrimitive)?.booleanOrNull==true
                                    api(call,req(if(remove)"favoriteRemove" else "favoriteAdd",account.str("id")){put("phone",target.str("phone"))})
                                    peer=api(call,req("lookup",account.str("id")){put("phone",target.str("phone"))}) as JsonObject
                                    favourites=emptyList()
                                }},enabled=!busy){Text(if((target["favourite"] as? JsonPrimitive)?.booleanOrNull==true)"إزالة من المفضلة" else "إضافة للمفضلة")}
                                TextButton(onClick={runAction{
                                    statement=(api(call,req("statement",account.str("id")){put("peer",target.str("id"));put("scope",currentBook)}) as? JsonArray)?.mapNotNull{it as? JsonObject}.orEmpty()
                                }},enabled=!busy){Text("كشف حساب")}
                            }
                        }
                        listOf(listOf("pay","receive"),listOf("sale","buy")).forEach{group->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){group.forEach{id->FilterChip(selected=type==id,onClick={type=id},label={Text(label(id))})}}
                        }
                        val invoice=type in listOf("sale","buy")
                        val parsed=if(invoice)lines.takeIf{it.isNotEmpty()} else emptyList()
                        val total=if(invoice)parsed?.sumOf{it.qty*it.price-it.discount}?:0 else amount.toLongOrNull()?:0
                        if(invoice){
                            Text("أصناف الفاتورة",style=MaterialTheme.typography.titleMedium)
                            lines.forEachIndexed{index,line->
                                OutlinedCard(Modifier.fillMaxWidth()){
                                    Column(Modifier.padding(10.dp)){
                                        Text(line.name,fontWeight=FontWeight.Bold)
                                        Text("${line.qty} × ${line.price} ر.ي • مجاني ${line.free} • خصم ${line.discount}")
                                        Row(verticalAlignment=Alignment.CenterVertically){
                                            Text("${line.qty*line.price-line.discount} ر.ي",modifier=Modifier.weight(1f),color=OyoCss.primary)
                                            TextButton(onClick={lines=lines.filterIndexed{i,_->i!=index}},enabled=!busy){Text("حذف")}
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(lineName,{lineName=it.take(100)},label={Text("اسم الصنف")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                OutlinedTextField(lineQty,{lineQty=it.filter{c->c in '0'..'9'}.take(7)},label={Text("الكمية")},modifier=Modifier.weight(1f),singleLine=true)
                                OutlinedTextField(linePrice,{linePrice=it.filter{c->c in '0'..'9'}.take(10)},label={Text("سعر الوحدة")},modifier=Modifier.weight(1f),singleLine=true)
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                OutlinedTextField(lineFree,{lineFree=it.filter{c->c in '0'..'9'}.take(9)},label={Text("مجاني")},modifier=Modifier.weight(1f),singleLine=true)
                                OutlinedTextField(lineDiscount,{lineDiscount=it.filter{c->c in '0'..'9'}.take(12)},label={Text("خصم ر.ي")},modifier=Modifier.weight(1f),singleLine=true)
                            }
                            val q=lineQty.toLongOrNull()?:0L
                            val unit=linePrice.toLongOrNull()?:0L
                            val free=lineFree.toLongOrNull()?:0L
                            val discount=lineDiscount.toLongOrNull()?:0L
                            val valid=lineName.isNotBlank()&&q in 1..1_000_000&&unit in 1..1_000_000_000&&q*unit in 1..1_000_000_000_000L&&discount<q*unit&&q+free<=1_000_000_000L
                            OutlinedButton(onClick={
                                lines=lines+Line(lineName.trim(),q,unit,free,discount)
                                lineName="";lineQty="";linePrice="";lineFree="";lineDiscount=""
                            },enabled=!busy&&valid&&lines.size<100,modifier=Modifier.fillMaxWidth()){Text("إضافة الصنف")}
                            Text("الإجمالي: $total ر.ي",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                        }else OutlinedTextField(amount,{amount=it.filter{ch->ch in '0'..'9'}.take(12)},label={Text("المبلغ بالريال اليمني")},modifier=Modifier.fillMaxWidth(),singleLine=true,enabled=!busy)
                        if(!invoice){
                            Text("وسيلة السداد",style=MaterialTheme.typography.titleMedium)
                            listOf(listOf("cash" to "نقدًا","jaib" to "جيب"),listOf("bank" to "بنك","remittance" to "حوالة")).forEach{group->
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){group.forEach{(id,title)->
                                    FilterChip(selected=method==id,onClick={method=id;referenceInput="";beneficiaryInput=""},label={Text(title)},enabled=!busy)
                                }}
                            }
                            if(method!="cash")OutlinedTextField(referenceInput,{referenceInput=it.uppercase().filter{c->c in 'A'..'Z'||c in '0'..'9'||c=='-'}.take(60)},label={Text("رقم المرجع")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                            if(method=="jaib"){
                                Text("المستفيد المتوقع: "+(if(type=="pay")peer?.str("phone").orEmpty() else account.str("phone")))
                                OutlinedTextField(beneficiaryInput,{beneficiaryInput=it.take(18)},label={Text("رقم المستفيد في الإيصال")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                if(jaibCapture!=null){
                                    Text("قراءة إشعارات جيب اختيارية. تُحفظ الأرقام مؤقتًا على الهاتف فقط، ولا تُرسل إلا بعد مراجعتك للمستند.",style=MaterialTheme.typography.bodySmall)
                                    OutlinedButton(onClick={captureEnabled=jaibCapture(if(captureEnabled)"disable" else "enable")=="enabled"},modifier=Modifier.fillMaxWidth()){Text(if(captureEnabled)"إيقاف التقاط إشعارات جيب" else "السماح بقراءة إشعارات جيب")}
                                    if(captureEnabled)OutlinedButton(onClick={
                                        receiptText=jaibCapture("read")
                                        if(receiptText.isBlank())onlineError="لا توجد إشعارات جيب قابلة للقراءة مؤخرًا. تحقق من إذن الوصول."
                                    },modifier=Modifier.fillMaxWidth()){Text("استيراد أرقام آخر إشعار")}
                                }
                            }
                            if(pickProof!=null)OutlinedButton(onClick={pickProof{selected->if(selected.isNotBlank()){proof=selected;receiptText=""}}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(proof.isBlank())"إرفاق صورة الإثبات" else "استبدال الصورة")}
                            if(proof.isNotBlank()){
                                if(viewer!=null)OutlinedButton(onClick={viewer(proof){}},modifier=Modifier.fillMaxWidth()){Text("معاينة الصورة المرفقة")}
                                else previewProof(proof)
                                TextButton(onClick={proof="";receiptText=""}){Text("إزالة الصورة")}
                                if(method=="jaib"&&receiptReader!=null){
                                    OutlinedButton(onClick={runAction{
                                        receiptText=receiptReader(proof)
                                        if(receiptText.isBlank())onlineError="لم نستطع قراءة الإيصال. أدخل البيانات يدويًا."
                                    }},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("قراءة أرقام إيصال جيب")}

                                }
                            }
                                    if(method=="jaib"&&receiptText.isNotBlank()){
                                        val normalized=receiptText.map{it.digitToIntOrNull()?.digitToChar()?:it}.joinToString("").replace('٬',',')
                                        val refs=Regex("(?<![0-9])[0-9]{11,24}(?![0-9])").findAll(normalized).map{it.value}.distinct().take(5).toList()
                                        val phones=Regex("(?<![0-9])(?:\\+?967)?7[0-9]{8}(?![0-9])").findAll(normalized).map{it.value}.distinct().take(5).toList()
                                        val amounts=(Regex("(?<![0-9,])[0-9]{1,3}(?:,[0-9]{3})+(?![0-9,])").findAll(normalized).map{it.value}+
                                            Regex("(?:مبلغ|المبلغ)\\s*[:：]?\\s*([0-9][0-9,]{0,15})").findAll(normalized).map{it.groupValues[1]}).map{it.replace(",","")}.distinct().take(5).toList()
                                        Text("اقتراحات القراءة — اختر القيمة الصحيحة بعد مقارنتها بالإيصال أو الإشعار الأصلي.")
                                        refs.forEach{v->TextButton(onClick={referenceInput=v}){Text("مرجع: $v")}}
                                        phones.forEach{v->TextButton(onClick={beneficiaryInput=v.removePrefix("967").removePrefix("+967")}){Text("مستفيد: $v")}}
                                        amounts.forEach{v->TextButton(onClick={amount=v}){Text("مبلغ: $v")}}
                                        if(refs.isEmpty()&&phones.isEmpty()&&amounts.isEmpty())Text("لم تظهر أرقام واضحة؛ أدخلها يدويًا.")
                                    }
                        }
                        if(invoice&&pickProof!=null){
                            OutlinedButton(onClick={pickProof{selected->if(selected.isNotBlank())proof=selected}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(proof.isBlank())"إرفاق مستند الفاتورة" else "استبدال المرفق")}
                            if(proof.isNotBlank()){
                                if(viewer!=null)OutlinedButton(onClick={viewer(proof){}},modifier=Modifier.fillMaxWidth()){Text("معاينة المرفق")} else previewProof(proof)
                                TextButton(onClick={proof=""}){Text("إزالة المرفق")}
                            }
                        }
                        OutlinedTextField(note,{note=it.take(300)},label={Text("البيان (اختياري)")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
                        Button(onClick={
                            val target=peer ?: return@Button
                            pendingLabel=label(type)+" إلى "+target.str("name")+" • "+target.str("phone")+"\n"+bookLabel(currentBook)+" ← "+bookLabel(peerBook)+"\n"+total+" ر.ي\n"+note+
                                (if(!invoice && method!="cash")"\nالمرجع: "+referenceInput else "")+
                                (if(proof.isNotBlank())"\nمرفق إثبات" else "")
                            pending=req("send",account.str("id")){
                                put("id",Uuid.random().toString());put("peer",target.str("id"));put("kind",type);put("amount",total)
                                put("authorScope",currentBook);put("peerScope",peerBook)
                                if(previous.isNotBlank())put("previous",previous)
                                put("method",if(invoice)"credit" else method);put("reference",if(invoice||method=="cash")"" else referenceInput);put("note",note.trim())
                                if(proof.isNotBlank())put("proof",proof)
                                if(!invoice&&method=="jaib")put("beneficiary",oyoPhone(beneficiaryInput))
                                put("items",buildJsonArray{parsed.orEmpty().forEach{line->add(buildJsonObject{put("name",line.name);put("qty",line.qty);put("price",line.price);put("free",line.free);put("discount",line.discount)})}})
                            }
                        },enabled=!busy&&peer!=null&&peerBook.isNotBlank()&&total in 1..1_000_000_000_000L&&parsed!=null&&(!invoice||listOf(lineName,lineQty,linePrice,lineFree,lineDiscount).all{it.isBlank()})&&(invoice||method=="cash"||Regex("[A-Z0-9-]{5,60}").matches(referenceInput)&&referenceInput.count{it!='-'}>=6)&&(invoice||method!="jaib"||oyoPhone(beneficiaryInput)==(if(type=="pay")peer?.str("phone") else account.str("phone"))),modifier=Modifier.fillMaxWidth()){Text("مراجعة وإرسال")}
                        Text("يوثّق أويو المستند ولا يحوّل أموالًا.",style=MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                OutlinedButton(onClick={runAction{readRows(account)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("تحديث المعاملات")}
                val visible=when(page){
                     "inbox"->rows.filter{it.str("peer")==account.str("id")}
                     "outbox"->rows.filter{it.str("author")==account.str("id")}
                     "record"->rows.filter{it.str("id")==requestedId}
                     else->rows
                 }
                if(visible.isEmpty())Text("لا توجد معاملات في هذا العرض.")
                visible.forEach{row->
                    val body=row.obj("body")
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text(label(body.str("kind"))+" • "+row.str("name"),fontWeight=FontWeight.Bold)
                            Text(body.num("amount").toString()+" ر.ي",style=MaterialTheme.typography.titleLarge,color=OyoCss.primary)
                            Text(statusName(row.str("status"))); if(body.str("note").isNotBlank())Text(body.str("note"))
                            OutlinedButton(onClick={review=row;verifyAmount="";verifyRef="";verifyPhone="";checked=false;reason="";reviewProof="";proofViewed=false;history=emptyList()},enabled=!busy){Text("عرض المستند")}
                        }
                    }
                }
            }
            }
        }
    }
    statement?.let{entries->AlertDialog(onDismissRequest={statement=null},title={Text("كشف الحساب • "+bookLabel(currentBook))},
        text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(entries.isEmpty())Text("لا توجد حركات معتمدة.")
            entries.forEach{entry->Row(Modifier.fillMaxWidth()){Text(label(entry.str("kind")),modifier=Modifier.weight(1f));Text(entry.num("amount").toString()+" ر.ي")}}
        }},confirmButton={TextButton(onClick={statement=null}){Text("إغلاق")}})}
    pending?.let{document->AlertDialog(onDismissRequest={if(!busy)pending=null},title={Text("تأكيد المستند")},text={Text(pendingLabel)},
        confirmButton={TextButton(onClick={runAction{
            api(call,document);pending=null;peer=null;peerBook="";previous="";recipient="";amount="";note="";lines=emptyList();lineName="";lineQty="";linePrice="";lineFree="";lineDiscount="";proof="";receiptText="";referenceInput="";beneficiaryInput="";method="cash";page="outbox"
            success="أُرسل المستند للمراجعة.";me?.let{readRows(it)}
        }},enabled=!busy){Text("إرسال")}},dismissButton={TextButton(onClick={pending=null},enabled=!busy){Text("تعديل")}})}
    review?.let{row->
        val body=row.obj("body");val canReview=account!=null&&row.str("peer")==account.str("id")&&row.str("status")=="pending"
        val reference=body.str("reference"); val beneficiary=body.str("beneficiary")
        val hasProof=body.str("proofHash").isNotBlank()
        val canCancel=account!=null&&row.str("author")==account.str("id")&&row.str("status")=="pending"
        val canReverse=account!=null&&row.str("author")==account.str("id")&&row.str("status")=="accepted"&&body.str("reversal").isBlank()&&body.str("kind") in listOf("pay","receive")
        AlertDialog(onDismissRequest={if(!busy)review=null},title={Text(label(body.str("kind")))},
            text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(row.str("name")+" • "+row.str("phone"));Text(body.num("amount").toString()+" ر.ي");Text(statusName(row.str("status")))
                Text(body.str("note")); if(reference.isNotBlank())Text("المرجع: $reference")
                (body["items"] as? JsonArray)?.forEach{item->(item as? JsonObject)?.let{Text(it.str("name")+" • "+it.num("qty")+" × "+it.num("price")+" • مجاني "+it.num("free")+" • خصم "+it.num("discount"))}}
                if(body.str("reversal").isNotBlank())Text("طلب عكس سند سابق")
                if(hasProof){
                    OutlinedButton(onClick={runAction{
                        val result=api(call,req("proof",account?.str("id")){put("id",row.str("id"))}) as JsonObject
                        reviewProof=result.str("proof")
                        if(reviewProof.isBlank())onlineError="تعذر تحميل الإثبات"
                    }},enabled=!busy){Text("تحميل صورة الإثبات")}
                    if(reviewProof.isNotBlank()){
                        if(viewer!=null) OutlinedButton(onClick={viewer(reviewProof){proofViewed=it}},modifier=Modifier.fillMaxWidth()){Text(if(proofViewed)"تمت مراجعة الإثبات" else "فتح صورة الإثبات ومراجعتها")}
                        else {previewProof(reviewProof);if(nativePicker!=null)Row(verticalAlignment=Alignment.CenterVertically){Checkbox(proofViewed,{proofViewed=it});Text("راجعت صورة الإثبات")}}
                    }
                }
                if(documentAction!=null){
                    val export=buildString {
                        appendLine("رقم المستند: "+row.str("id"));appendLine("الطرف الآخر: "+row.str("name")+" • "+row.str("phone"))
                        appendLine("الحالة: "+statusName(row.str("status")));appendLine("المبلغ: "+body.num("amount")+" ر.ي")
                        appendLine("المرجع: "+reference);appendLine("البيان: "+body.str("note"))
                        (body["items"] as? JsonArray)?.forEach { item->(item as? JsonObject)?.let{appendLine(it.str("name")+" • "+it.num("qty")+" × "+it.num("price")+" • مجاني "+it.num("free")+" • خصم "+it.num("discount"))} }
                        appendLine("نسخة من سجل أويو، لا تثبت تحويلًا ماليًا خارجيًا.")
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(onClick={runCatching{documentAction("print",label(body.str("kind")),export)}.onFailure{onlineError="تعذر فتح الطباعة"}},modifier=Modifier.weight(1f)){Text("طباعة / PDF")}
                        OutlinedButton(onClick={runCatching{documentAction("share",label(body.str("kind")),export)}.onFailure{onlineError="تعذر فتح المشاركة"}},modifier=Modifier.weight(1f)){Text("مشاركة")}
                    }
                }
                OutlinedButton(onClick={runAction{
                    history=(api(call,req("history",account?.str("id")){put("id",row.str("id"))}) as? JsonArray)?.mapNotNull{it as? JsonObject}.orEmpty()
                }},enabled=!busy){Text("سجل المستند")}
                history.forEach{event->Text(statusName(event.str("action"))+" • "+event.str("reason"))}
                if(account!=null&&row.str("author")==account.str("id")&&row.str("status") in listOf("rejected","waiting","edit")&&body.str("reversal").isBlank()){
                    TextButton(onClick={runAction{
                        recipient=row.str("phone")
                        val target=api(call,req("lookup",account.str("id")){put("phone",recipient)}) as JsonObject
                        peer=target;peerBook=body.str("peerScope").ifBlank{target.books().singleOrNull().orEmpty()}
                        if(peerBook.isBlank()){peer=null;onlineError="لا يمكن تحديد دفتر المستلم للمستند السابق.";return@runAction}
                        previous=row.str("id");type=body.str("kind");amount=body.num("amount").toString()
                        method=body.str("method").takeIf{it!="credit"}?:"cash";referenceInput=reference;beneficiaryInput=beneficiary
                        note=body.str("note");proof="";receiptText=""
                        lineName="";lineQty="";linePrice="";lineFree="";lineDiscount=""
                        lines=(body["items"] as? JsonArray)?.mapNotNull{it as? JsonObject}?.map{Line(it.str("name"),it.num("qty"),it.num("price"),it.num("free"),it.num("discount"))}.orEmpty()
                        review=null;page="send"
                    }},enabled=!busy){Text("تصحيح وإعادة إرسال")}
                }
                if(canCancel||canReverse){
                    OutlinedTextField(reason,{reason=it.take(200)},label={Text("السبب")})
                    TextButton(onClick={runAction{
                        api(call,req(if(canCancel)"cancel" else "reverse",account?.str("id")){put("id",row.str("id"));put("digest",row.str("digest"));put("reason",reason.trim())})
                        review=null;me?.let{readRows(it)}
                    }},enabled=!busy&&reason.isNotBlank()){Text(if(canCancel)"إلغاء المستند" else "طلب عكس السند")}
                }
                if(canReview){
                    OutlinedTextField(verifyAmount,{verifyAmount=it.take(16)},label={Text("المبلغ المطابق")},singleLine=true)
                    if(reference.isNotBlank())OutlinedTextField(verifyRef,{verifyRef=it.take(60)},label={Text("المرجع المطابق")},singleLine=true)
                    if(beneficiary.isNotBlank())OutlinedTextField(verifyPhone,{verifyPhone=it.take(18)},label={Text("رقم المستفيد المطابق")},singleLine=true)
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked,{checked=it});Text("راجعت المستند والبيانات")}
                    OutlinedTextField(reason,{reason=it.take(200)},label={Text("سبب الرفض (إن وجد)")})
                    listOf("rejected" to "رفض المستند","edit" to "طلب تعديل","waiting" to "تعليق للمراجعة").forEach{(action,title)->
                        TextButton(onClick={runAction{api(call,req("decide",account?.str("id")){
                            put("id",row.str("id"));put("digest",row.str("digest"));put("action",action);put("reason",reason.trim())
                        });review=null;me?.let{readRows(it)}}},enabled=!busy&&reason.isNotBlank()){Text(title)}
                    }
                }
            }},
            confirmButton={if(canReview)TextButton(onClick={runAction{
                api(call,req("decide",account?.str("id")){put("id",row.str("id"));put("digest",row.str("digest"));put("action","accepted");put("amount",verifyAmount.toLong());put("reference",verifyRef);put("beneficiary",oyoPhone(verifyPhone));put("confirm",checked)})
                review=null;me?.let{readRows(it)}
            }},enabled=!busy&&checked&&(!hasProof||proofViewed)&&verifyAmount.toLongOrNull()==body.num("amount")&&verifyRef==reference&&(beneficiary.isBlank()||oyoPhone(verifyPhone)==beneficiary)){Text("اعتماد")}
            else TextButton(onClick={review=null}){Text("إغلاق")}},
            dismissButton={TextButton(onClick={review=null},enabled=!busy){Text("رجوع")}})
    }
}

/** Receipt states are account-scoped; opening a message never approves its accounting entry. */
internal fun notificationKey(row:JsonObject):String =
    listOf(row.str("id"),row.str("status"),row.str("digest")).joinToString(":")
internal fun notificationRows(rows:List<JsonObject>,uid:String):List<JsonObject> =
    rows.filter { it.str("peer")==uid || it.str("author")==uid }
        .distinctBy { it.str("id") }

internal class OyoInboxState {
    var rows by mutableStateOf<List<JsonObject>>(emptyList())
    var accountId by mutableStateOf("")
    var defaultBook by mutableStateOf("personal")
    var connected by mutableStateOf(false)
    var error by mutableStateOf("")
    var readKeys by mutableStateOf<Set<String>>(emptySet())
    var jaibPreview by mutableStateOf("")
    var refresh by mutableStateOf(0)
    var persist: (Set<String>) -> Boolean = { false }
    var consumeJaib: () -> Unit = {}
    val unreadCount:Int get() = rows.count { notificationKey(it) !in readKeys } + if(jaibPreview.isBlank()) 0 else 1
    /** Document ids already shown by the OYO inbox section, so the bell never lists them twice. */
    val documentIds:Set<String> get() = rows.map { it.str("id") }.filter { it.isNotBlank() }.toSet()
    fun markRead(row:JsonObject) {
        val next=readKeys+notificationKey(row)
        if(persist(next)){readKeys=next}else error="تعذر حفظ حالة القراءة على الجهاز."
    }
    fun markAllRead() {
        val next=readKeys+rows.map(::notificationKey)
        if(persist(next)){readKeys=next;consumeJaib();jaibPreview=""}
        else error="تعذر حفظ حالة القراءة على الجهاز."
    }
}
internal val LocalOyoInbox = staticCompositionLocalOf<OyoInboxState?> { null }

@Composable internal fun rememberOyoInbox(
    enabled:Boolean, books:com.oyoplast.myoyobusinessapp.data.DeviceBooks?
):OyoInboxState {
    val state=remember(enabled,books){OyoInboxState()}
    val call=postingReader()
    val jaib=LocalOyoJaibCapture.current
    val request=LocalOyoInboxRequest.current
    LaunchedEffect(state,request,state.refresh){
        if(!enabled)return@LaunchedEffect
        while(true){
            try{
                val account=api(call,req("me")) as JsonObject
                val uid=account.str("id")
                if(uid!=state.accountId){
                    state.rows=emptyList();state.accountId=uid;state.readKeys=emptySet()
                    state.persist={false}
                    val key="notifications.read."+uid
                    val saved=books?.setting(key)
                    state.readKeys=runCatching {
                        (Json.parseToJsonElement(saved ?: "[]") as JsonArray).map{it.jsonPrimitive.content}.toSet()
                    }.getOrDefault(emptySet())
                    state.persist={keys->
                        books==null || runCatching{
                            books.saveSetting(key,JsonArray(keys.map{JsonPrimitive(it)}).toString())
                        }.getOrDefault(false)
                    }
                }
                state.defaultBook=if(account.str("kind")=="personal")"personal" else "business"
                state.rows=notificationRows(
                    (api(call,req("list",uid){put("scope","all")}) as? JsonArray)?.mapNotNull{it as? JsonObject}.orEmpty(),uid)
                state.connected=true;state.error=""
            }catch(e:CancellationException){throw e}
            catch(e:ExchangeException){
                state.connected=false
                if(e.status==401){
                    state.rows=emptyList();state.readKeys=emptySet();state.accountId="";state.persist={false}
                    state.error="اربط هوية أويو لاستقبال المستندات."
                }else state.error="تعذر تحديث الإشعارات؛ ستُعاد المحاولة تلقائيًا."
            }catch(_:Exception){
                state.connected=false;state.error="تعذر تحديث الإشعارات؛ ستُعاد المحاولة تلقائيًا."
            }
            delay(15000)
        }
    }
    LaunchedEffect(state,jaib){
        if(!enabled)return@LaunchedEffect
        state.consumeJaib={jaib?.invoke("read");Unit}
        while(true){state.jaibPreview=jaib?.invoke("peek").orEmpty();delay(3000)}
    }
    return state
}

@Composable internal fun OyoFinancialAlerts(unreadOnly:Boolean=false) {
    val open=LocalExchangeNavigation.current ?: return
    val state=LocalOyoInbox.current ?: return
    val jaib=LocalOyoJaibCapture.current
    var jaibEnabled by remember{mutableStateOf(jaib?.invoke("status")=="enabled")}
    val shown=state.rows.filter{!unreadOnly || notificationKey(it) !in state.readKeys}
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("الإشعارات المالية",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            if(state.error.isNotBlank())Text(state.error,color=OyoCss.mutedForeground)
            if(jaib!=null && !jaibEnabled)OutlinedButton(onClick={jaibEnabled=jaib("enable")=="enabled"},modifier=Modifier.fillMaxWidth()){
                Text("تفعيل استقبال إشعارات جيب داخل الجرس")
            }
            if(state.connected && shown.isEmpty() && state.jaibPreview.isBlank())Text("لا توجد إشعارات في هذا التصنيف.")
            if(state.jaibPreview.isNotBlank()){
                Text("رسالة واردة من جيب",fontWeight=FontWeight.Bold)
                Text(state.jaibPreview,style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={state.consumeJaib();state.jaibPreview=""}){Text("تحديد كمقروء")}
                HorizontalDivider()
            }
            shown.forEach { row ->
                val body=row.obj("body")
                Text(label(body.str("kind"))+" • "+row.str("name"))
                Text(statusName(row.str("status"))+" • "+body.num("amount")+" ر.ي",color=OyoCss.primary)
                val book=body.str(if(row.str("author")==state.accountId)"authorScope" else "peerScope").ifBlank{state.defaultBook}
                TextButton(onClick={state.markRead(row);open("$book:record/"+row.str("id"))}){
                    Text(if(row.str("peer")==state.accountId)"مراجعة المستند" else "عرض المستند")
                }
                HorizontalDivider()
            }
            if(state.accountId.isBlank())OutlinedButton(onClick={open("account")},modifier=Modifier.fillMaxWidth()){Text("ربط هوية أويو")}
            Text("تصل التحديثات تلقائيًا إلى هذا الجرس.",style=MaterialTheme.typography.bodySmall)
        }
    }
}

/** Entry points for the native document workflow, not a separate service center. */
@Composable internal fun OyoDocumentActions(open:(String)->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text("إرسال مستند",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        listOf(listOf("receive","pay"),listOf("sale","buy")).forEach{group->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                group.forEach{kind->
                    OutlinedButton(onClick={open("send/"+kind)},modifier=Modifier.weight(1f)){Text(label(kind))}
                }
            }
        }
    }
}
