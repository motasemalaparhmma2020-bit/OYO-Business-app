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
import kotlinx.coroutines.launch

@Composable internal expect fun connectLauncher(): (() -> Unit)?

@Composable
internal fun OyoTools(business: BusinessRepository, personal: PersonalRepository?) {
    val open = connectLauncher()
    var dialog by remember { mutableStateOf(false) }
    var individual by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var unavailable by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { unavailable = open == null || runCatching { open.invoke() }.isFailure }) {
                Text("OYO Connect")
            }
            TextButton(onClick = { dialog = true }) { Text("مساعد أويو المحلي") }
        }
        if (unavailable) Text("لم يُضبط رابط خدمة أويو الآمن لهذا الإصدار.", Modifier.padding(8.dp))
    }
    if (dialog) {
        fun close() { dialog = false; query = ""; answer = "" }
        AlertDialog(onDismissRequest = { close() },
            title = { Text("بحث وتحليل محلي") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("إجابات محسوبة من بيانات الجهاز وفق قواعد محددة.")
                    Row {
                        FilterChip(selected = individual, onClick = { individual = true; answer = ""; query = "" },
                            label = { Text("الشخصي") })
                        FilterChip(selected = !individual, onClick = { individual = false; answer = ""; query = "" },
                            label = { Text("التجاري") })
                    }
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
