package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.*
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.model.Invoice
import kotlin.time.Instant
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.platformDocShareActions
import com.oyoplast.myoyobusinessapp.ui.platformDocumentAction
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

internal enum class InvoiceGroup(val label:String) {
    ALL("الكل"), SALES("المبيعات"), PURCHASES("المشتريات")
}

@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
internal fun InvoiceControlsScreen(repository: BusinessRepository, initialGroup:InvoiceGroup = InvoiceGroup.ALL, onBack: () -> Unit) {
    var nativeVoucher by remember{mutableStateOf<String?>(null)}
    var group by remember(initialGroup) { mutableStateOf(initialGroup) }
    var search by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Invoice?>(null) }
    var cancelling by remember { mutableStateOf<Invoice?>(null) }
    var cancelReason by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf<Invoice?>(null) }
    val documentAction = platformDocumentAction()
    val shareActions = platformDocShareActions()
    val books = LocalDeviceBooks.current
    val letterhead = remember(books) { ShopLetterhead.load(books) }
    var showLock by remember { mutableStateOf(false) }
    var lockCutoff by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf("") }
    var partialError by remember { mutableStateOf(false) }
    val latest = (repository.accountingEngine.getJournalEntries().map { it.timestamp } +
        repository.stockTransfers.map { it.timestamp }).maxOrNull()
    fun time(value: Long) = Instant.fromEpochMilliseconds(value).toString()
    val visible = repository.invoices.asReversed().filter {
        val matches = when(group) {
            InvoiceGroup.ALL -> true
            InvoiceGroup.SALES -> it.type == Invoice.InvoiceType.SALE || it.type == Invoice.InvoiceType.SALE_RETURN
            InvoiceGroup.PURCHASES -> it.type == Invoice.InvoiceType.PURCHASE || it.type == Invoice.InvoiceType.PURCHASE_RETURN
        }
        matches && (it.id.contains(search.trim(), ignoreCase = true) || it.contactName.orEmpty().contains(search.trim()))
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("الفواتير والرقابة", Modifier.weight(1f), fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        TextButton(onClick = { showLock = !showLock }) { Text(if (showLock) "إخفاء رقابة الفترة" else "إدارة قفل الفترة") }
        if (showLock) {
        Text(if (repository.closedThrough < 0) "لا توجد فترة مقفلة"
            else "قفل الترحيل حتى " + time(repository.closedThrough))
        OutlinedButton(onClick = { lockCutoff = latest }, enabled = latest != null && latest > repository.closedThrough,
            modifier = Modifier.fillMaxWidth()) { Text("قفل الحركات حتى آخر قيد أو تحويل") }
        Text("القفل يمنع تعديل أو عكس فواتير الفترة المقفلة، وليس إقفالاً سنوياً للأرباح.",
            style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            items(InvoiceGroup.entries) { option ->
                OyoChip(option.label, group==option) { group=option }
            }
        }
        OyoSearchField(search, { search = it }, "رقم الفاتورة أو اسم الحساب")
        Text("الفواتير المطابقة: ${visible.size}", style = MaterialTheme.typography.bodySmall, color = OyoCss.mutedForeground)
        if (message.isNotBlank()) Text(message)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (visible.isEmpty()) item { Text("لا توجد فواتير مطابقة.") }
            items(visible, key = { it.id }) { invoice ->
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        val kind = when (invoice.type) {
                            Invoice.InvoiceType.SALE -> "بيع"
                            Invoice.InvoiceType.PURCHASE -> "شراء"
                            Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
                            Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
                        }
                        Text(kind + " — " + invoice.id, fontWeight = FontWeight.Bold)
                        Text(invoice.contactName.orEmpty())
                        val debt=repository.invoiceDebt(invoice.id)
                        if(debt==null)Text(invoice.totalAmount.rials())else{
                            val catalog=repository.currencyCatalog
                            Text(catalog.nativeMoney(debt.terms.code,debt.terms.total),fontWeight=FontWeight.Bold,color=OyoCss.primary)
                            Text("مدفوع: "+catalog.nativeMoney(debt.terms.code,debt.terms.total-debt.native)+" • متبقي: "+catalog.nativeMoney(debt.terms.code,debt.native))
                            Text("سعر الفاتورة: "+formatFx(debt.terms.rate,4)+" ر.ي",fontSize=12.sp)
                            if(debt.native>0)TextButton({nativeVoucher=invoice.id}){Text("تسوية الفاتورة")}
                            Text("مرتجع العملة الأجنبية غير متاح بعد",fontSize=12.sp,color=OyoCss.mutedForeground)
                        }
                        if (shareActions != null || documentAction != null) {
                            val party = invoice.contactId?.let { id -> repository.contacts.firstOrNull { it.id == id } }
                            val partyPhone = party?.phone.orEmpty()
                            val (invCard, invMsg) = DocShareTemplate.forInvoice(
                                letterhead = letterhead,
                                invoice = invoice,
                                date = personalDate(invoice.timestamp),
                                balanceMinor = party?.balance ?: 0L,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = {
                                    if (shareActions != null) shareActions.print(invCard)
                                    else documentAction?.invoke("print", "فاتورة " + invoice.id, invoiceDocument(invoice))
                                }) { Text("طباعة") }
                                if (shareActions != null) {
                                    TextButton(onClick = { shareActions.sharePdf(invCard) }) { Text("مشاركة PDF") }
                                    TextButton(onClick = { shareActions.sendWhatsApp(partyPhone, invMsg, invCard) }) { Text("واتساب") }
                                    TextButton(onClick = { shareActions.sendSms(partyPhone, invMsg) }) { Text("رسالة") }
                                }
                            }
                        }
                        if (invoice.status == Invoice.InvoiceStatus.CANCELLED) {
                            Text("ملغاة" + (if (invoice.cancelReason.isNotBlank()) " — " + invoice.cancelReason else ""),
                                color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        } else if (invoice.type == Invoice.InvoiceType.SALE || invoice.type == Invoice.InvoiceType.PURCHASE) {
                            val returned = repository.isFullyReturned(invoice.id)
                            if (returned) Text("مرتجعة بالكامل")
                            else if (invoice.timestamp <= repository.closedThrough) Text("الفترة مقفلة")
                            else if (invoice.status == Invoice.InvoiceStatus.COMPLETED && debt==null) {
                                Row {
                                    TextButton(onClick = { pending = invoice; message = "" }) { Text("إرجاع المتبقي") }
                                    TextButton(onClick = { partial = invoice; message = ""; partialError = false }) { Text("مرتجع جزئي") }
                                }
                                TextButton(onClick = { cancelling = invoice; cancelReason = ""; message = "" }) {
                                    Text("إلغاء الفاتورة", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    nativeVoucher?.let{NativeDebtVoucherEditor(repository,it){nativeVoucher=null}}
    pending?.let { invoice ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("تأكيد المرتجع الكامل") },
            text = { Text("إرجاع جميع الكميات المتبقية من الفاتورة " + invoice.id + "، مع تسوية المبالغ بحسب الدفع الأصلي. يبقى أصل الفاتورة محفوظاً.") },
            confirmButton = { TextButton(onClick = {
                val saved = repository.returnInvoice(invoice.id)
                message = if (saved) "تم ترحيل المرتجع." else "رفض المرتجع: تحقق من المخزون والتكلفة والتسويات اللاحقة ورصيد الرد والقفل."
                pending = null
            }) { Text("تأكيد الترحيل") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("إلغاء") } })
    }
    partial?.let { invoice ->
        val inputs = remember(invoice.id) { mutableStateMapOf<String, String>() }
        val requestId = remember(invoice.id) {
            val prefix = "RET-P-" + invoice.id + "-"
            val max = repository.invoices.mapNotNull { if (it.id.startsWith(prefix))
                it.id.removePrefix(prefix).toLongOrNull() else null }.maxOrNull() ?: 9999L
            if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        }
        fun parse(raw: String): Double? = raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }
            .joinToString("").replace('٫', '.').ifBlank { "0" }.toDoubleOrNull()
        val parsed = invoice.items.associate { it.productId to parse(inputs[it.productId].orEmpty()) }
        val valid = parsed.all { (id, value) -> value != null && value.isFinite() && value >= 0.0 &&
            value <= repository.remainingReturnQuantity(invoice.id, id) } && parsed.values.any { it != null && it > 0.0 }
        AlertDialog(onDismissRequest = { partial = null }, title = { Text("مرتجع جزئي — " + invoice.id) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أدخل الكمية المطلوب إرجاعها فقط. الخصم والمدفوع والآجل توزع تراكمياً وفق الفاتورة الأصلية.")
                    if (partialError) Text("تعذر الترحيل. راجع الكمية والرصيد أو التكلفة والتسويات.", color = MaterialTheme.colorScheme.error)
                    invoice.items.forEach { item ->
                        val remaining = repository.remainingReturnQuantity(invoice.id, item.productId)
                        if (remaining > 0.0) {
                            Text(item.productName + " — المتبقي: " + remaining)
                            OutlinedTextField(inputs[item.productId].orEmpty(), { inputs[item.productId] = it.take(20); partialError = false },
                                Modifier.fillMaxWidth(), singleLine = true, label = { Text("كمية المرتجع") })
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = valid && requestId.isNotBlank(), onClick = {
                val quantities = parsed.mapNotNull { (id, value) -> if (value != null && value > 0.0) id to value else null }.toMap()
                val saved = repository.returnInvoicePart(requestId, invoice.id, quantities)
                message = if (saved) "تم ترحيل المرتجع الجزئي." else "رفض المرتجع: تحقق من الكمية والتكلفة والرصيد والتسويات والفترة."
                if (saved) partial = null else partialError = true
            }) { Text("ترحيل المرتجع") } },
            dismissButton = { TextButton(onClick = { partial = null }) { Text("إلغاء") } })
    }
    cancelling?.let { invoice ->
        AlertDialog(onDismissRequest = { cancelling = null }, title = { Text("إلغاء الفاتورة " + invoice.id) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("يُعكس قيد الفاتورة بالكامل، ويعود المخزون والرصيد كما كانا قبلها، وتبقى الفاتورة في السجل بحالة «ملغاة» مع سبب الإلغاء. لا يمكن الإلغاء إذا كان للفاتورة مرتجع أو سند سداد مرتبط بها.")
                    OutlinedTextField(cancelReason, { cancelReason = it.take(200) }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("سبب الإلغاء") })
                }
            },
            confirmButton = { TextButton(enabled = cancelReason.isNotBlank(), onClick = {
                val saved = repository.cancelInvoice(invoice.id, cancelReason)
                message = if (saved) "تم إلغاء الفاتورة وعكس قيدها." else "رفض الإلغاء: تحقق من وجود مرتجع أو سداد أو قفل فترة."
                cancelling = null
            }) { Text("تأكيد الإلغاء") } },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text("رجوع") } })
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


/** OYO-DOC-01 (B6): a printable document for any invoice, sale or purchase, straight from the list. */
private fun invoiceDocument(invoice: Invoice): String = buildString {
    val title = when (invoice.type) {
        Invoice.InvoiceType.SALE -> "فاتورة بيع"
        Invoice.InvoiceType.PURCHASE -> "فاتورة شراء"
        Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
        Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
    }
    appendLine(title + " " + invoice.id)
    appendLine("التاريخ: " + personalDate(invoice.timestamp))
    appendLine("الطرف: " + (invoice.contactName ?: "عميل نقدي"))
    appendLine()
    invoice.items.forEach { appendLine("- " + it.productName + " × " + it.quantity + " = " + it.total.rials()) }
    appendLine()
    appendLine("الإجمالي: " + invoice.totalAmount.rials())
    if (invoice.discount > 0L) appendLine("الخصم: " + invoice.discount.rials())
    if (invoice.taxAmount > 0L) appendLine("الضريبة: " + invoice.taxAmount.rials())
    appendLine("المدفوع: " + invoice.paidAmount.rials())
    appendLine("المتبقي: " + (invoice.totalAmount - invoice.paidAmount).rials())
    invoice.dueDate?.let { appendLine("تاريخ الاستحقاق: " + personalDate(it)) }
    if (invoice.notes.isNotBlank()) appendLine("ملاحظات: " + invoice.notes)
    if (invoice.status == Invoice.InvoiceStatus.CANCELLED) appendLine("ملغاة — السبب: " + invoice.cancelReason)
}
