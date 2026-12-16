package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.ui.screens.*
import kotlinx.coroutines.launch

@Composable internal expect fun postingReader(): suspend (String) -> String
@Composable internal expect fun connectLauncher(): (() -> Unit)?

internal class BookLink {
    val session = mutableStateOf<LedgerSync?>(null)
    val message = mutableStateOf("")
}

@Composable
internal fun OyoTools(business: BusinessRepository, personal: PersonalRepository?,
    link: BookLink, individual: Boolean) {
    var posting by remember { mutableStateOf(false) }
    if (posting && individual && personal != null && personal.currency != PersonalCurrency.YER) {
        AlertDialog(onDismissRequest={posting=false},text={Text("المستندات بالريال اليمني فقط. لا يمكن ترحيلها إلى دفتر بعملة أخرى.")},
            confirmButton={TextButton({posting=false}){Text("حسنًا")}})
    } else if (posting) PostingDialog(business, personal, individual) { posting = false }
    val open = connectLauncher()
    var dialog by remember { mutableStateOf(false) }

    var query by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var unavailable by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Heading(if(individual)"خدمات الحساب الشخصي" else "خدمات النشاط التجاري")
        Panel(Modifier.fillMaxWidth()){
            MenuRow("OYO Connect","transfer",{ unavailable=open==null || runCatching{open.invoke()}.isFailure },"السندات والفواتير والكشف المشترك")
            if(unavailable) Text("لم يُضبط رابط الخدمة الآمن لهذا الإصدار.",color=Red)
            HorizontalDivider()
            MenuRow("ترحيل مستند","receipt",{posting=true},"إدخال رمز مستند معتمد من أويو")
            HorizontalDivider()
            MenuRow("مساعد أويو","spark",{dialog=true},if(individual)"اسأل عن المصروفات والادخار" else "اسأل عن الأرباح والمبيعات")
        }
        Panel(Modifier.fillMaxWidth()){
            SyncPanel(individual,link)
        }
    }
    if (dialog) {
        fun close() { dialog = false; query = ""; answer = "" }
        AlertDialog(onDismissRequest = { close() },
            title = { Text("بحث وتحليل محلي") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(if(individual)"الإجابات من دفتر الأفراد على هذا الجهاز" else "الإجابات من دفتر النشاط على هذا الجهاز")
                    OutlinedTextField(query, { query = it.take(100); answer = "" },
                        label = { Text(if (individual) "مصروفاتي، الادخار، الديون" else "ربح اليوم، الصندوق، اسم أو رقم") })
                    Button(onClick = {
                        answer = runCatching {
                            if (!individual) LocalInsights.business(business, query)
                            else personal?.let { LocalInsights.personal(it, query) } ?: "البيانات الشخصية غير متاحة"
                        }.getOrDefault("تعذر حساب النتيجة، راجع البيانات")
                    }) { Text("بحث") }
                    Text(answer)
                }
            }, confirmButton = { TextButton(onClick = { close() }) { Text("إغلاق") } })
    }
}

@Composable
internal fun EncryptedBusinessBackup(repo: BusinessRepository, close: () -> Unit) {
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
        TextButton(onClick = close) { Text("رجوع") }
    }
}

@Composable
private fun PostingDialog(business: BusinessRepository, personal: PersonalRepository?, individual:Boolean, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val read = postingReader()
    var token by remember { mutableStateOf("") }
    var posting by remember { mutableStateOf<ConnectPosting?>(null) }
    var status by remember { mutableStateOf("") }
    var debt by remember { mutableStateOf("") }
    var wallet by remember { mutableStateOf("") }
    var funds by remember { mutableStateOf<BusinessRepository.FundsAccount?>(null) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val doc = posting
    val party = if (doc?.personal == false) doc.contact(business) else null
    val authorized = doc?.personal == true || business.demoRole == DemoRole.OWNER
    val valid = when {
        doc == null || !authorized -> false
        doc.personal -> personal != null && (doc.invoice || (wallet.isNotEmpty() && debt.isNotEmpty()))
        else -> party != null && if (doc.invoice) doc.items(business) != null else funds != null
    }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("ترحيل مستند معتمد") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (doc == null) {
                    Text("من المعتمدة في Connect اختر «ترحيل إلى دفتري». ألصق الرمز الخاص خلال ٣ دقائق.")
                    OutlinedTextField(token, { token = it.trim().take(64) }, enabled = !busy,
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("رمز الترحيل") })
                } else if (doc.personal != individual) {
                    Text(if(doc.personal)"ارجع إلى الحساب الشخصي لترحيل هذا المستند." else "ارجع إلى حساب النشاط لترحيل هذا المستند.")
                } else if (!authorized) {
                    Text("الترحيل التجاري مخصص للمالك.")
                } else if (!done) {
                    Text((if (doc.personal) "شخصي" else "تجاري") + " • " + doc.phone)
                    Text(doc.label + " • " + doc.amount + " ر.ي • " + doc.peerName + " " + doc.peerPhone)
                    Text("الاعتماد " + personalDate(doc.acceptedAt) + " • القيد بتاريخ الترحيل المحلي")
                    Text(doc.note)
                    doc.lines.forEach { Text(it.name + " × " + it.quantity + " • سعر الوحدة " + it.price + " ر.ي • مجاني " + it.free + " • خصم " + it.discount) }
                    if (doc.personal) {
                        if (personal == null) Text("الحساب الشخصي غير متاح")
                        else if (doc.invoice) Text("تُسجّل مديونية آجلة دون حركة نقدية.")
                        else {
                            Text("اختر الدين المطابق")
                            val choices = doc.debts(personal)
                            if (choices.isEmpty()) Text("لا يوجد دين مطابق للرقم والاتجاه والرصيد.")
                            choices.forEach { d ->
                                FilterChip(selected = debt == d.id, onClick = { debt = d.id; checked = false },
                                    label = { Text(d.name + " • " + d.id + " • " + personal.money(personal.debtBalance(d.id))) })
                            }
                            Text("اختر المحفظة")
                            personal.wallets.forEach { w ->
                                FilterChip(selected = wallet == w.id, onClick = { wallet = w.id; checked = false },
                                    label = { Text(w.name) })
                            }
                        }
                    } else if (party == null) Text("يلزم عميل أو مورد واحد مطابق للرقم ونوع الحركة.")
                    else {
                        Text("الطرف المحلي • " + party.name)
                        if (doc.invoice) {
                            if (doc.items(business) == null) Text("راجع أسماء الأصناف المفقودة أو المكررة.")
                            else doc.items(business)?.forEach { row ->
                                val p = business.products.single { it.id == row.productId }
                                Text("المخزن الرئيسي • " + p.name + " • " + p.unit + " • " + p.barcode)
                            }
                        } else BusinessRepository.FundsAccount.entries.forEach { f ->
                            FilterChip(selected = funds == f, onClick = { funds = f; checked = false },
                                label = { Text(f.title) })
                        }
                    }
                    if (valid) FilterChip(selected = checked, onClick = { checked = !checked },
                        label = { Text("راجعت الحساب والتفاصيل ولم أسجلها يدويًا") })
                }
                if (busy) LinearProgressIndicator()
                Text(status)
            }
        },
        confirmButton = {
            if (!done) Button(enabled = !busy && (if (doc == null) Regex("[0-9a-f]{32}").matches(token) else valid && checked),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            if (doc == null) {
                                posting = ConnectPosting.parse(read(token))
                                token = ""
                                status = if (posting == null) "تعذر التحقق. اطلب رمزًا جديدًا وراجع الاتصال." else ""
                            } else {
                                done = if (doc.personal) personal?.perform { doc.postPersonal(this, debt, wallet) } == true
                                    else doc.postBusiness(business, funds ?: BusinessRepository.FundsAccount.CASH, party!!.id)
                                status = if (done) "تم الحفظ في الدفتر المحلي." else "لم يُرحّل. راجع التكرار والحساب والرصيد والمخزون وفترة القفل."
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { status = "تعذر إكمال العملية. تحقق من السجل قبل إعادة المحاولة." }
                        finally { busy = false }
                    }
                }) { Text(if (doc == null) "تحقق" else "ترحيل") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = close) { Text("إغلاق") } }
    )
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
                parts[1]=="1",if(book=="business")owner.takeIf { it!="none" } else null) }.getOrNull()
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
            if (current.stopped) { call("device|forget|$book");session.value = null; break }
            kotlinx.coroutines.delay(20000)
        }
    }
}

@Composable
private fun SyncPanel(individual: Boolean, link: BookLink) {
    val scope=rememberCoroutineScope()
    val book=if(individual)"personal" else "business"
    val session = link.session
    val status = link.message
    val title = if (individual) "الشخصي" else "التجاري"
    var show by remember { mutableStateOf(false) }
    val call = postingReader()
    MenuRow("مزامنة الدفتر $title","cloud",{show=true},status.value.ifEmpty { "ربط هذا الجهاز" })
    if (!show) return
    var code by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var persist by remember { mutableStateOf(false) }
    var automatic by remember { mutableStateOf(false) }
    var again by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { show = false }, title = { Text("مزامنة الدفتر $title") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (status.value.isNotEmpty()) Text(status.value)
            if (session.value == null) {
                Text("أنشئ رمزًا من Connect لنفس الحساب والدفتر. استخدم كلمة تشفير واحدة على الجهازين. يبدأ الربط الثاني بدفتر فارغ أو مطابق. يعمل أثناء فتح التطبيق حتى إنهاء الجلسة.")
                Row { Checkbox(persist,{persist=it});Text("تذكّر الربط على جهازي الخاص حتى انتهاء الجلسة") }
                Row { Checkbox(automatic,{automatic=it});Text(if(individual)"ترحيل المعتمد عند وجود دين ومحفظة وحيدين، والفواتير كدين" else "ترحيل المعتمد تلقائيًا للصندوق أو البنك أو محفظة جيب والفواتير للمخزن الرئيسي") }
                OutlinedTextField(code,{ code = it.trim().take(64) },label = { Text("رمز الجهاز") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(pass,{ pass = it.take(128) },label = { Text("كلمة تشفير الدفتر") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(again,{ again = it.take(128) },label = { Text("تأكيد الكلمة") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true)
            }
        } },
        confirmButton = {
            if (session.value != null) TextButton(onClick = { session.value=null; status.value="توقفت"; show=false
                scope.launch { if(call("device|forget|$book")!="ok") status.value="تعذر حذف الربط. افصل الأجهزة من Connect" } }) { Text("إيقاف") }
            else Button(enabled = Regex("[a-f0-9]{64}").matches(code) && pass.length>=12 && pass==again, onClick = {
                scope.launch {
                val owner=call("device|read|owner")
                if(owner=="error"){status.value="تعذر التحقق من الجهاز";return@launch}
                val result=if(persist)call("device|save|$book|$code|${if(automatic)1 else 0}|$pass") else call("device|forget|$book")
                if(result!="ok"){status.value="تعذر تحديث الربط المحفوظ";return@launch}
                session.value = LedgerSync(book,code,pass,call,
                    { data,pwd -> encryptPersonalBackup(data,pwd) }, { data,pwd -> decryptPersonalBackup(data,pwd) },automatic,
                    if(!individual)owner.takeIf { it!="none" } else null)
                status.value="تجري المطابقة";show=false
                }
            }) { Text("ربط ومزامنة") }
        },dismissButton = { TextButton(onClick = { show=false }) { Text("إغلاق") } })
}
