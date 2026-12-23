package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.ui.screens.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable internal expect fun postingReader(): suspend (String) -> String
@Composable internal expect fun connectLauncher(): (() -> Unit)?

internal class BookLink {
    val session = mutableStateOf<LedgerSync?>(null)
    val message = mutableStateOf("")
    val account = mutableStateOf<ConnectBookPage?>(null)
    val bound = mutableStateOf<String?>(null)
    val canBind = mutableStateOf(false)
    val syncEnabled = mutableStateOf(false)
    val syncMessage = mutableStateOf("")
}

@Composable
internal fun OyoTools(business: BusinessRepository, personal: PersonalRepository?,
    link: BookLink, individual: Boolean, books: DeviceBooks? = null) {
    // No peer pairing, password, or manual redemption; the current Connect
    // session can be explicitly associated with this local book once.
    val open = LocalExchangeNavigation.current
    var dialog by remember { mutableStateOf(false) }
    // Binding and data transport run automatically once a verified OYO identity is available.
    val bookScope=if(individual)"personal" else "business"

    var unavailable by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Heading("الهوية والمزامنة")
        Panel(Modifier.fillMaxWidth()){
            MenuRow("حساب أويو","person",{ unavailable=open==null || runCatching{open.invoke("account")}.isFailure },"تسجيل الدخول وهوية Google")
            if(unavailable) Text("لم يُضبط رابط الخدمة الآمن لهذا الإصدار.",color=OyoCss.destructive)
            HorizontalDivider()
            MenuRow("مساعد أويو","spark",{dialog=true},if(individual)"اسأل عن المصروفات والادخار" else "اسأل عن الأرباح والمبيعات")
        }
        Panel(Modifier.fillMaxWidth()){
            val page=link.account.value
            Text("الترحيل إلى الدفتر المحلي", style=MaterialTheme.typography.titleMedium)
            Text(link.message.value.ifBlank { "افتح حساب أويو لتسجيل هويتك مرة واحدة." },
                color=OyoCss.mutedForeground,fontSize=13.sp)
            Text("المزامنة التلقائية",style=MaterialTheme.typography.titleMedium)
            Text(when {
                link.syncEnabled.value -> link.syncMessage.value.ifBlank { "متصلة وتعمل تلقائيًا في الخلفية." }
                page!=null && link.canBind.value -> "جاهزة؛ سيُربط الدفتر تلقائيًا بهوية أويو الحالية."
                else -> "سجّل هوية أويو مرة واحدة، وبعدها يتم الإرسال والاستقبال والترحيل تلقائيًا."
            }, color=OyoCss.mutedForeground,fontSize=13.sp)
            Text("لا توجد مزامنة يدوية للسندات أو الفواتير. تظهر المستندات الواردة وحالات الإرسال داخل جرس الإشعارات.",
                color=OyoCss.mutedForeground,fontSize=13.sp)
        }
    }
    LaunchedEffect(link.account.value?.account, link.canBind.value, link.bound.value, books) {
        val page=link.account.value
        if(page!=null && books!=null && link.bound.value=="" && link.canBind.value &&
            runCatching { books.saveSetting("connect.book.$bookScope",page.account) }.getOrDefault(false)) {
            link.bound.value=page.account
            link.message.value="تم ربط الدفتر؛ الترحيل يعمل تلقائيًا"
        }
    }
    if (dialog) OyoAssistantChat(business, personal, individual) { dialog = false }
}

@Composable
internal fun EncryptedBusinessBackup(repo: BusinessRepository, cloudAvailable: Boolean = false,
    books: DeviceBooks? = null, noticeScope: String = "", close: () -> Unit) {
    val files = rememberPersonalBackupFiles()
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var repeatPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    fun finish(message: String) {
        password = ""; repeatPassword = ""; busy = false; status = message
    }
    fun recordNotice(id: String, title: String, body: String) {
        val at = kotlin.time.Clock.System.now().toEpochMilliseconds()
        NoticeStore.record(books, noticeScope, BusinessNotice("backup:$id:$at", NoticeKind.BACKUP, title, body, at, 34))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val drive = LocalGoogleDriveBackup.current.takeIf { cloudAvailable }
        var manual by remember { mutableStateOf(false) }
        if (drive != null) {
            Text("النسخ الاحتياطي", style = MaterialTheme.typography.titleLarge)
            val driveBook = remember(repo) { businessDriveBook(repo) }
            drive.Controls(driveBook)
            TextButton(onClick = { manual = !manual }) { Text(if (manual) "إخفاء النسخ اليدوي" else "خيارات النسخ اليدوي") }
        }
        if (drive == null) Text("Google Drive غير متاح لهذا الدفتر أو على هذه المنصة. يمكنك حفظ نسخة محلية.", style = MaterialTheme.typography.bodySmall)
        if (drive == null || manual) {
        Text("نسخة النشاط التجاري المشفّرة", style = MaterialTheme.typography.titleLarge)
        Text("احفظ كلمة المرور خارج الجهاز. لا يمكن استعادتها. الاستيراد متاح فقط لدفتر فارغ محفوظ على الجهاز.")
        OutlinedTextField(password, { password = it.take(128) }, enabled = !busy, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), label = { Text("كلمة المرور، 12 حرفًا على الأقل") })
        OutlinedTextField(repeatPassword, { repeatPassword = it.take(128) }, enabled = !busy, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), label = { Text("تأكيد كلمة المرور للتصدير فقط") })
        Button(enabled = !busy && password.length >= 12 && password == repeatPassword, onClick = {
            busy = true
            scope.launch {
                val sealedData = runCatching { encryptPersonalBackup(repo.exportBusinessBackup(),password) }.getOrNull()
                if (sealedData == null) finish("تعذّر التشفير. تحقق من حجم النسخة ودعم الجهاز.")
                else runCatching {
                    files.save(sealedData) { ok ->
                        finish(if (ok) "طُلب حفظ النسخة. تحقق من وجود الملف قبل مغادرة الصفحة." else "لم يكتمل الحفظ")
                        if (ok) recordNotice("export", "اكتملت النسخة الاحتياطية", "تم تشفير دفتر النشاط وطلب حفظ نسخة محلية. تحقق من وجود الملف.")
                        else recordNotice("failed", "فشل النسخ الاحتياطي", "لم يكتمل حفظ النسخة المشفّرة؛ أعد المحاولة.")
                    }
                }.onFailure { finish("تعذر فتح نافذة الحفظ") }
            }
        }) { Text("تشفير وحفظ ملف") }
        OutlinedButton(enabled = !busy && password.length >= 12, onClick = {
            busy = true
            runCatching {
                files.pick { encrypted ->
                    scope.launch {
                        val restored = runCatching {
                            encrypted?.let { decryptPersonalBackup(it,password) }?.let {
                                repo.restoreBusinessBackupIntoEmpty(it)
                            } == true
                        }.getOrDefault(false)
                        finish(if (restored) "تمت الاستعادة والمطابقة" else "لم تتم الاستعادة. تحقق من الملف وكلمة المرور وخلو الدفتر.")
                        if (restored) recordNotice("restore", "اكتملت استعادة النسخة الاحتياطية", "تمت استعادة النسخة المشفّرة ومطابقة الدفتر.")
                    }
                }
            }.onFailure { finish("تعذر فتح الملف") }
        }) { Text("اختيار نسخة مشفّرة واستعادتها") }
        if (busy) LinearProgressIndicator()
        Text(status)
        }
        TextButton(onClick = close) { Text("رجوع") }
    }
}

@Composable
internal fun SyncRunner(business: BusinessRepository, personal: PersonalRepository?,
    session: MutableState<LedgerSync?>, status: MutableState<String>, book:String) {
    val call=postingReader()
    LaunchedEffect(book){
        val data=runCatching { call("device|read|$book") }.getOrNull() ?: return@LaunchedEffect
        val parts=data.split('|',limit=3)
        if(parts.size==3 && session.value==null) {
            val owner=call("device|read|owner")
            if(owner!="error") session.value=runCatching { LedgerSync(book,parts[0],parts[2],call,
                { text,p -> encryptPersonalBackup(text,p) }, { text,p -> decryptPersonalBackup(text,p) },
                true,if(book=="business")owner.takeIf { it!="none" } else null) }.getOrNull()
        }
    }
    val current = session.value
    LaunchedEffect(current) {
        if (current == null) return@LaunchedEffect
        while (!current.stopped) {
            val message = try {
                current.tick(business, personal)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
              catch (_: Exception) { "المزامنة متوقفة مؤقتًا. إعادة المحاولة بعد ٢٠ ثانية" }
            if (session.value !== current) break
            status.value = message
            // OYO-SYNC-01: never erase a saved link. A paused sync simply stops this
            // session; the encrypted key remains in the device store for the next launch.
            if (current.stopped) { session.value = null; break }
            kotlinx.coroutines.delay(20000)
        }
    }
}

/** Pull only the approved documents of an explicitly chosen Connect identity.
 * Replay complete pages cyclically: a missing product/contact never gets dropped.
 * The accounting engines provide durable idempotency by document ID. */
/** Independent encrypted snapshots. A branch never consumes the main business document feed. */
@Composable
internal fun ConnectSnapshotRunner(business:BusinessRepository?, personal:PersonalRepository?, link:BookLink, book:String) {
    val call=postingReader()
    LaunchedEffect(link.syncEnabled.value,link.bound.value,business,personal,book){
        val owner=link.bound.value.orEmpty()
        if(!link.syncEnabled.value||owner.isBlank()){link.syncMessage.value="المزامنة غير مفعّلة لهذا الدفتر";return@LaunchedEffect}
        suspend fun request(body:JsonObject):Pair<Int,JsonObject>{
            val raw=call("api|"+body.toString())
            val status=raw.substringBefore('\n').toIntOrNull()?:0
            val json=runCatching{Json.parseToJsonElement(raw.substringAfter('\n',"{}")) as JsonObject}.getOrDefault(JsonObject(emptyMap()))
            return status to json
        }
        while(true){
            try{
                val (status,me)=request(buildJsonObject{put("op","me")})
                if(status!=200){link.syncMessage.value="سجّل الدخول إلى حساب أويو للمزامنة";kotlinx.coroutines.delay(20000);continue}
                if(me["id"]?.jsonPrimitive?.contentOrNull!=owner){link.syncMessage.value="هوية الحساب لا تطابق الدفتر؛ لم تُنقل البيانات";kotlinx.coroutines.delay(20000);continue}
                if(me["googleLinked"]?.jsonPrimitive?.booleanOrNull!=true){link.syncMessage.value="اربط هوية Google بحساب أويو أولًا";kotlinx.coroutines.delay(20000);continue}
                val secret=me["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if(secret.length !in 12..128){link.syncMessage.value="تعذر تهيئة تشفير المزامنة";return@LaunchedEffect}
                // LedgerSync's conflict-safe engine is reused with authenticated JSON transport.
                // The placeholder is only an internal framing value, not an authentication key.
                val sync=LedgerSync(book,"0".repeat(64),secret,{ wire->
                    val fields=wire.split('|',limit=5)
                    val (code,response)=request(buildJsonObject{
                        put("op","snapshot");put("uid",owner);put("scope",book)
                        put("mode",fields[2]);put("revision",fields[3].toLong())
                        if(fields[2]=="put")put("encrypted",fields[4])
                    })
                    if(code==401)"expired"
                    else if(code==403)"forbidden"
                    else if(code!=200)""
                    else {
                        val state=response["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val rev=response["revision"]?.jsonPrimitive?.longOrNull?:0L
                        if(state=="data")"$state|$rev|"+response["encrypted"]?.jsonPrimitive?.contentOrNull.orEmpty() else "$state|$rev"
                    }
                },{ text,p->encryptPersonalBackup(text,p) },{ text,p->decryptPersonalBackup(text,p) },automatic=false)
                while(!sync.stopped){
                    link.syncMessage.value=sync.tick(business,personal)
                    kotlinx.coroutines.delay(20000)
                }
                if(sync.authenticationExpired){
                    link.syncMessage.value="بانتظار استعادة جلسة حساب أويو"
                    kotlinx.coroutines.delay(20000)
                    continue
                }
                return@LaunchedEffect
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){link.syncMessage.value="تعذر الاتصال بالمزامنة؛ ستعاد المحاولة";kotlinx.coroutines.delay(20000)}
        }
    }
}

@Composable
internal fun ConnectBookRunner(business:BusinessRepository?, personal:PersonalRepository?,
    books:DeviceBooks?, link:BookLink, book:String) {
    val call=postingReader()
    val ready=LocalOyoSessionReady.current
    ConnectSnapshotRunner(business,personal,link,book)
    LaunchedEffect(books,business,personal,book) {
        if(books==null){link.message.value="تخزين إعدادات الدفتر غير متاح";return@LaunchedEffect}
        link.bound.value=runCatching { books.setting("connect.book.$book").orEmpty() }.getOrElse {
            link.message.value="تعذر قراءة هوية الدفتر";return@LaunchedEffect
        }
        link.syncEnabled.value=runCatching{books.setting("sync.enabled.$book")=="yes"}.getOrDefault(false)
        if(link.syncEnabled.value)link.syncMessage.value=runCatching{books.setting("sync.last.$book").orEmpty()}.getOrDefault("")
        // No manual activation: a bound book whose account already linked Google starts syncing by itself.
        if(!link.syncEnabled.value){
            val bound=link.bound.value
            if(!bound.isNullOrBlank()){
                val raw=runCatching{call("api|"+buildJsonObject{put("op","me")}.toString())}.getOrNull().orEmpty()
                val me=runCatching{Json.parseToJsonElement(raw.substringAfter('\n',"{}")) as? JsonObject}.getOrNull()
                val linked=me?.get("googleLinked")?.jsonPrimitive?.booleanOrNull==true
                val enabled=(me?.get("books") as? JsonArray)?.any{it.jsonPrimitive.contentOrNull==book}==true
                if(linked && enabled && runCatching{books.activateSync(book,bound)}.getOrDefault(false)){
                    link.syncEnabled.value=true
                }
            }
        }
        var cursor=0L
        var pending=0
        var imported=0
        while(true){
            try{
                val raw=call("book-feed|$book|$cursor")
                val page=ConnectBookPage.parse(raw)
                link.account.value=page
                if(page!=null && page.eligible(business,personal)) ready()
                link.canBind.value=page!=null && page.personal==(book=="personal") && page.eligible(business,personal)
                val bound=link.bound.value
                if(page==null){
                    link.message.value=if(raw=="expired")"سجّل الدخول من حساب أويو" else "بانتظار اتصال خدمة المعاملات"
                    cursor=0;pending=0;imported=0
                }else if(!link.canBind.value){
                    link.message.value=if(book=="personal")"طابق رقم الملف الشخصي ونوع الحساب والريال اليمني" else "يلزم حساب تاجر أو مورد ودفتر المالك المحفوظ"
                    cursor=0;pending=0;imported=0
                }else if(bound.isNullOrBlank()){
                    if(page.eligible(business,personal) && runCatching { books.saveSetting("connect.book.$book",page.account) }.getOrDefault(false)) {
                        link.bound.value=page.account
                        link.message.value="تم ربط الدفتر تلقائيًا بحساب أويو"
                    } else link.message.value="بانتظار هوية أويو المطابقة"
                    cursor=0;pending=0;imported=0
                }else if(bound!=page.account){
                    link.message.value="الحساب الحالي لا يطابق الدفتر المرتبط؛ لم تُنقل أي بيانات"
                    cursor=0;pending=0;imported=0
                }else{
                    for(row in page.rows){
                        if(!page.eligible(business,personal))break
                        when(page.post(row,business,personal)){1->imported++;-1->pending++}
                    }
                    if(page.more && page.cursor>cursor){
                        cursor=page.cursor
                        link.message.value="جاري مطابقة العمليات المعتمدة..."
                    }else{
                        link.message.value=if(pending>0)"متصل • $pending عملية تحتاج مطابقة محلية" else "متصل • العمليات المطابقة مرحّلة"
                        if(imported>0)link.message.value+=" • تمت إضافة $imported"
                        cursor=0;pending=0;imported=0
                    }
                }
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){
                link.account.value=null;link.canBind.value=false;link.message.value="تعذر الترحيل مؤقتًا؛ ستعاد المحاولة"
                cursor=0;pending=0;imported=0
            }
            kotlinx.coroutines.delay(if(cursor>0) 1000 else 12000)
        }
    }
}
