package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository

@Composable
internal fun BusinessBackupScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var output by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("النسخ الاحتياطي", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Text("نسخة تجارية نصية غير مشفرة. احفظها خارج التطبيق في مكان خاص. لا تشاركها مع الآخرين.")
        Button(onClick = {
            output = runCatching { repository.exportBusinessBackup() }.getOrNull()
            message = if (output == null) "تعذر تجهيز النسخة." else "حدد النص كاملاً وانسخه إلى ملف خاص."
        }, modifier = Modifier.fillMaxWidth()) { Text("تجهيز نسخة نصية") }
        output?.let { payload ->
            Text("عدد المحارف: " + payload.length)
            SelectionContainer {
                Text(payload, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()))
            }
            TextButton(onClick = { output = null }) { Text("إخفاء النسخة") }
        }
        HorizontalDivider()
        Text("الاستعادة إلى حساب تجاري فارغ فقط. لن تُستبدل بيانات قائمة.")
        OutlinedTextField(input, { input = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 220.dp),
            label = { Text("ألصق نص النسخة كاملاً") })
        OutlinedButton(onClick = { confirm = true }, enabled = input.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("استعادة") }
        if (message.isNotBlank()) Text(message)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("تأكيد الاستعادة") },
        text = { Text("سيتم التحقق من النسخة قبل حفظها. لن يتم حذف أو استبدال بيانات قائمة.") },
        confirmButton = { TextButton(onClick = {
            val ok = repository.restoreBusinessBackupIntoEmpty(input)
            message = if (ok) "تمت الاستعادة." else "رفض الاستعادة: البيانات غير فارغة أو النسخة غير صالحة أو التخزين غير متاح."
            if (ok) input = ""
            confirm = false
        }) { Text("تأكيد") } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } })
}
