package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import kotlin.time.Instant

private val CashGreen = Color(0xFF16803D)
private val CashRed = Color(0xFFCF2929)

private fun CashKind.title(): String = when (this) {
    CashKind.CAPITAL_DEPOSIT -> "إيداع رأس مال"
    CashKind.OTHER_INCOME -> "إيراد آخر"
    CashKind.EXPENSE -> "مصروف تشغيلي"
    CashKind.OWNER_WITHDRAWAL -> "مسحوبات المالك"
}

/** Reference 053: single cashbox, all-time statement. No fictitious date range or export. */
@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
fun CashStatementScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var action by remember { mutableStateOf<CashKind?>(null) }
    var requestId by remember { mutableStateOf("") }
    val entries = repository.cashJournal()
    val cashLines = entries.flatMap { it.lines }.filter { it.accountId == AccountingEngine.ACC_CASH }
    val incoming = runCatching { cashLines.fold(0L) { sum, line -> checkedAdd(sum, line.debit) } }.getOrNull()
    val outgoing = runCatching { cashLines.fold(0L) { sum, line -> checkedAdd(sum, line.credit) } }.getOrNull()

    fun begin(kind: CashKind) {
        val max = entries.mapNotNull { e ->
            if (e.id.startsWith("CASH-")) e.id.removePrefix("CASH-").toLongOrNull() else null
        }.maxOrNull() ?: 9999L
        requestId = if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        action = kind
    }

    Column(Modifier.fillMaxSize().background(Color(0xFFF5F7FA))) {
        Surface(color = OyoPrimary, contentColor = Color.White) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("كشف حركة الصندوق", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("المقبوضات والمدفوعات والأرصدة", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onBack, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("رجوع") }
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("الصندوق الرئيسي", fontWeight = FontWeight.Bold)
                        Text("جميع الحركات المسجلة", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { CashMetric("إجمالي المقبوضات", incoming, CashGreen) }
            item { CashMetric("إجمالي المدفوعات", outgoing, CashRed) }
            item { CashMetric("الرصيد الحالي", repository.cashBalance, OyoPrimary) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { begin(CashKind.CAPITAL_DEPOSIT) }, modifier = Modifier.weight(1f)) { Text("إيداع رأس مال") }
                    OutlinedButton(onClick = { begin(CashKind.OTHER_INCOME) }, modifier = Modifier.weight(1f)) { Text("إيراد آخر") }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { begin(CashKind.EXPENSE) }, modifier = Modifier.weight(1f)) { Text("مصروف") }
                    OutlinedButton(onClick = { begin(CashKind.OWNER_WITHDRAWAL) }, modifier = Modifier.weight(1f)) { Text("مسحوبات") }
                }
            }
            item { Text("الحركات الأخيرة", fontWeight = FontWeight.Bold) }
            if (entries.isEmpty()) item { Text("لا توجد حركات نقدية مسجلة.") }
            items(entries.asReversed(), key = { it.id }) { entry ->
                val delta = entry.lines.filter { it.accountId == AccountingEngine.ACC_CASH }.fold(0L) { sum, line ->
                    checkedAdd(sum, line.debit - line.credit)
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.description, fontWeight = FontWeight.Medium)
                            Text(entry.id, style = MaterialTheme.typography.bodySmall)
                            Text(Instant.fromEpochMilliseconds(entry.timestamp).toString().take(16).replace('T', ' ') + " UTC",
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Text((if (delta > 0) "+" else "") + delta.toFormattedMoney(),
                            color = if (delta >= 0) CashGreen else CashRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    action?.let { kind ->
        var raw by remember(kind) { mutableStateOf("") }
        var note by remember(kind) { mutableStateOf("") }
        var error by remember(kind) { mutableStateOf(false) }
        val amount = cashMinor(raw)
        AlertDialog(onDismissRequest = { action = null }, title = { Text(kind.title()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الرصيد المتاح: " + repository.cashBalance.toFormattedMoney())
                    OutlinedTextField(raw, { raw = it.take(24); error = false }, label = { Text("المبلغ بالريال") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(note, { note = it.take(200); error = false }, label = { Text("البيان") },
                        modifier = Modifier.fillMaxWidth())
                    if (error) Text("تعذر حفظ الحركة. تحقق من الرصيد أو أعد فتح التطبيق.", color = CashRed)
                }
            },
            confirmButton = {
                TextButton(enabled = amount != null && amount > 0L && note.isNotBlank() && requestId.isNotBlank(),
                    onClick = {
                        if (amount != null && repository.postCash(requestId, kind, amount, note)) action = null
                        else error = true
                    }) { Text("ترحيل") }
            }, dismissButton = { TextButton(onClick = { action = null }) { Text("إلغاء") } })
    }
}

@Composable
private fun CashMetric(label: String, amount: Long?, color: Color) {
    Surface(color = Color(0xFFE6F0FF), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text(amount?.toFormattedMoney() ?: "يتجاوز الحد", color = color, fontWeight = FontWeight.Bold)
        }
    }
}

private fun cashMinor(raw: String): Long? {
    val parts = raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("").replace('٫', '.').split('.')
    if (parts.size !in 1..2 || parts[0].isEmpty() || parts[0].any { it !in '0'..'9' }) return null
    val whole = parts[0].toLongOrNull() ?: return null
    if (whole > Long.MAX_VALUE / 100L) return null
    val fraction = parts.getOrNull(1).orEmpty()
    if (fraction.length > 2 || fraction.any { it !in '0'..'9' }) return null
    return runCatching { checkedAdd(whole * 100L, fraction.padEnd(2, '0').toLong()) }.getOrNull()
}
