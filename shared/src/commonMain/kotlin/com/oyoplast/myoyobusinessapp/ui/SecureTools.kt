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
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable internal expect fun postingReader(): suspend (String) -> String
@Composable internal expect fun connectLauncher(): (() -> Unit)?

internal class BookLink {
    val session = mutableStateOf<LedgerSync?>(null)
    val message = mutableStateOf("")
    val account = mutableStateOf<ConnectBookPage?>(null)
    val bound = mutableStateOf<String?>(null)
    val canBind = mutableStateOf(false)
}

@Composable
internal fun OyoTools(business: BusinessRepository, personal: PersonalRepository?,
    link: BookLink, individual: Boolean, books: DeviceBooks? = null) {
    // No peer pairing, password, or manual redemption; the current Connect
    // session can be explicitly associated with this local book once.
    val open = LocalExchangeNavigation.current
    var dialog by remember { mutableStateOf(false) }
    var confirmBinding by remember { mutableStateOf(false) }

    var unavailable by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Heading(if(individual)"خدمات الحساب الشخصي" else "خدمات النشاط التجاري")
        Panel(Modifier.fillMaxWidth()){
            MenuRow("المعاملات المالية","transfer",{ unavailable=open==null || runCatching{open.invoke("all")}.isFailure },"السندات والفواتير والبحث برقم الهاتف")
            if(unavailable) Text("لم يُضبط رابط الخدمة الآمن لهذا الإصدار.",color=OyoCss.destructive)
            HorizontalDivider()
            MenuRow("مساعد أويو","spark",{dialog=true},if(individual)"اسأل عن المصروفات والادخار" else "اسأل عن الأرباح والمبيعات")
        }
        Panel(Modifier.fillMaxWidth()){
            val page=link.account.value
            Text("الترحيل إلى الدفتر المحلي", style=MaterialTheme.typography.titleMedium)
            Text(link.message.value.ifBlank { "افتح المعاملات المالية لتسجيل حسابك مرة واحدة." },
                color=OyoCss.mutedForeground,fontSize=13.sp)
            if (page!=null && books!=null && link.bound.value=="" && link.canBind.value) {
                Text("حساب أويو: "+page.phone, fontSize=13.sp)
                Button(onClick={confirmBinding=true}) { Text("تفعيل الترحيل لهذا الدفتر") }
            }
            Text("تُرحّل العمليات المعتمدة فقط عند تطابق الأطراف والأصناف والصناديق، دون تكرار. العمليات غير المطابقة تبقى للمراجعة.",
                color=OyoCss.mutedForeground,fontSize=13.sp)
        }
    }
    if(confirmBinding){
        val page=link.account.value
        AlertDialog(onDismissRequest={confirmBinding=false},title={Text("تأكيد الدفتر")},
            text={Text("ربط هذا الدفتر بحساب "+(page?.phone?:"")+" للترحيل التلقائي للعمليات المعتمدة. لا يلزم رمز أو كلمة مرور. لن يتم تبديل الحساب تلقائيًا.")},
            confirmButton={TextButton(enabled=page!=null && link.canBind.value && link.bound.value=="",onClick={
                if(page!=null && books!=null && runCatching { books.saveSetting("connect.book."+(if(individual)"personal" else "business"),page.account) }.getOrDefault(false)) {
                    link.bound.value=page.account
                    link.message.value="تم تأكيد الدفتر؛ بانتظار الترحيل"
                }else link.message.value="تعذر حفظ الربط على الجهاز"
                confirmBinding=false
            }){Text("تأكيد")}},
            dismissButton={TextButton(onClick={confirmBinding=false}){Text("إلغاء")}})
    }
    if (dialog) OyoAssistantChat(business, personal, individual) { dialog = false }
}

@Composable
internal fun EncryptedBusinessBackup(repo: BusinessRepository, cloudAvailable: Boolean = false, close: () -> Unit) {
    val files = rememberPersonalBackupFiles()
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var repeatPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    fun finish(message: String) {
        password = ""; repeatPassword = ""; busy = false; status = message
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
@Composable
internal fun ConnectBookRunner(business:BusinessRepository?, personal:PersonalRepository?,
    books:DeviceBooks?, link:BookLink, book:String) {
    val call=postingReader()
    val ready=LocalOyoSessionReady.current
    LaunchedEffect(books,business,personal,book) {
        if(books==null){link.message.value="تخزين إعدادات الدفتر غير متاح";return@LaunchedEffect}
        link.bound.value=runCatching { books.setting("connect.book.$book").orEmpty() }.getOrElse {
            link.message.value="تعذر قراءة هوية الدفتر";return@LaunchedEffect
        }
        var cursor=0L
        var pending=0
        var imported=0
        while(true){
            try{
                val raw=call("book-feed|$cursor")
                val page=ConnectBookPage.parse(raw)
                link.account.value=page
                if(page!=null && page.eligible(business,personal)) ready()
                link.canBind.value=page!=null && page.personal==(book=="personal") && page.eligible(business,personal)
                val bound=link.bound.value
                if(page==null){
                    link.message.value=if(raw=="expired")"سجّل حساب أويو من المعاملات المالية" else "بانتظار اتصال خدمة المعاملات"
                    cursor=0;pending=0;imported=0
                }else if(!link.canBind.value){
                    link.message.value=if(book=="personal")"طابق رقم الملف الشخصي ونوع الحساب والريال اليمني" else "يلزم حساب تاجر أو مورد ودفتر المالك المحفوظ"
                    cursor=0;pending=0;imported=0
                }else if(bound.isNullOrBlank()){
                    if(book=="personal" && page.eligible(business,personal) && runCatching { books.saveSetting("connect.book.$book",page.account) }.getOrDefault(false)) {
                        link.bound.value=page.account
                        link.message.value="تم ربط الدفتر الشخصي بحساب أويو"
                    } else link.message.value="أكد الدفتر التجاري مرة واحدة لتفعيل الترحيل"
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
