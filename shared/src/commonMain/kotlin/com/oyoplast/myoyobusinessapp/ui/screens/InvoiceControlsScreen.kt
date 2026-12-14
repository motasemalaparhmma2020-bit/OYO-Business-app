package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import kotlin.time.Instant

@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
internal fun InvoiceControlsScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Invoice?>(null) }
    var lockCutoff by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf("") }
    val latest = repository.accountingEngine.getJournalEntries().maxOfOrNull { it.timestamp }
    fun time(value: Long) = Instant.fromEpochMilliseconds(value).toString()
    val visible = repository.invoices.asReversed().filter {
        it.id.contains(search.trim(), ignoreCase = true) || it.contactName.orEmpty().contains(search.trim())
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("الفواتير والرقابة", Modifier.weight(1f), fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Text(if (repository.closedThrough < 0) "لا توجد فترة مقفلة"
            else "قفل الترحيل حتى " + time(repository.closedThrough))
        OutlinedButton(onClick = { lockCutoff = latest }, enabled = latest != null && latest > repository.closedThrough,
            modifier = Modifier.fillMaxWidth()) { Text("قفل الحركات حتى آخر قيد") }
        Text("القفل يمنع تعديل أو عكس فواتير الفترة المقفلة، وليس إقفالاً سنوياً للأرباح.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("رقم الفاتورة أو اسم الحساب") })
        if (message.isNotBlank()) Text(message)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (visible.isEmpty()) item { Text("لا توجد فواتير مطابقة.") }
            items(visible, key = { it.id }) { invoice ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        val kind = when (invoice.type) {
                            Invoice.InvoiceType.SALE -> "بيع"
                            Invoice.InvoiceType.PURCHASE -> "شراء"
                            Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
                            Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
                        }
                        Text(kind + " — " + invoice.id, fontWeight = FontWeight.Bold)
                        Text(invoice.contactName.orEmpty())
                        Text(invoice.totalAmount.toFormattedMoney())
                        if (invoice.type == Invoice.InvoiceType.SALE || invoice.type == Invoice.InvoiceType.PURCHASE) {
                            val returned = repository.isFullyReturned(invoice.id)
                            if (returned) Text("مرتجعة بالكامل")
                            else if (invoice.timestamp <= repository.closedThrough) Text("الفترة مقفلة")
                            else if (invoice.status == Invoice.InvoiceStatus.COMPLETED) {
                                TextButton(onClick = { pending = invoice; message = "" }) { Text("مرتجع كامل") }
                            }
                        }
                    }
                }
            }
        }
    }
    pending?.let { invoice ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("تأكيد المرتجع الكامل") },
            text = { Text("عكس الفاتورة " + invoice.id + " بكامل كمياتها ومبلغها، مع رد المبلغ المدفوع إلى حسابه الأصلي. يبقى أصل الفاتورة محفوظاً.") },
            confirmButton = { TextButton(onClick = {
                val saved = repository.returnInvoice(invoice.id)
                message = if (saved) "تم ترحيل المرتجع." else "رفض المرتجع: تحقق من المخزون والتكلفة والتسويات اللاحقة ورصيد الرد والقفل."
                pending = null
            }) { Text("تأكيد الترحيل") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("إلغاء") } })
    }
    lockCutoff?.let { cutoff ->
        AlertDialog(onDismissRequest = { lockCutoff = null }, title = { Text("تأكيد قفل الفترة") },
            text = { Text("قفل القيود حتى " + time(cutoff) + ". لا يمكن إلغاء هذا القفل من النسخة الحالية. احفظ نسخة احتياطية قبل التأكيد.") },
            confirmButton = { TextButton(onClick = {
                message = if (repository.lockPeriodThrough(cutoff)) "تم حفظ القفل." else "تعذر حفظ القفل."
                lockCutoff = null
            }) { Text("قفل نهائي") } },
            dismissButton = { TextButton(onClick = { lockCutoff = null }) { Text("إلغاء") } })
    }
}
