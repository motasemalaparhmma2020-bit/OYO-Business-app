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
}

@Composable
internal fun OyoTools(business: BusinessRepository, personal: PersonalRepository?,
    link: BookLink, individual: Boolean) {
    // OYO-SYNC-01: the pairing-code, sync-password and manual token-redemption
    // screens are retired. Previously saved device links are left untouched and
    // continue to sync automatically through SyncRunner.
    val open = connectLauncher()
    var dialog by remember { mutableStateOf(false) }

    var unavailable by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Heading(if(individual)"خدمات الحساب الشخصي" else "خدمات النشاط التجاري")
        Panel(Modifier.fillMaxWidth()){
            MenuRow("OYO Connect","transfer",{ unavailable=open==null || runCatching{open.invoke()}.isFailure },"ابحث برقم الهاتف وأرسل العمليات بالريال اليمني")
            if(unavailable) Text("لم يُضبط رابط الخدمة الآمن لهذا الإصدار.",color=OyoCss.destructive)
            HorizontalDivider()
            MenuRow("مساعد أويو","spark",{dialog=true},if(individual)"اسأل عن المصروفات والادخار" else "اسأل عن الأرباح والمبيعات")
        }
        Panel(Modifier.fillMaxWidth()){
            Text("التبادل في OYO Connect بالرقم، وتُحفظ الرسائل المعلقة حتى عودة الإنترنت. تُعتمد القيود في كشف التبادل بعد موافقة الطرف الآخر.",
                color = OyoCss.mutedForeground, fontSize = 13.sp)
        }
    }
    if (dialog) OyoAssistantChat(business, personal, individual) { dialog = false }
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
