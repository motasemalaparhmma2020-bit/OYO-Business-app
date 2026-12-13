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
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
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

/** Reference 053 extended to three ledger accounts; visual extension pending approval. */
@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
fun CashStatementScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var action by remember { mutableStateOf<CashKind?>(null) }
    var requestId by remember { mutableStateOf("") }
    var account by remember { mutableStateOf(FundsAccount.CASH) }
    var transferring by remember { mutableStateOf(false) }
    val entries = repository.fundsJournal(account)
    val cashLines = entries.flatMap { it.lines }.filter { it.accountId == account.accountId }
    val incoming = runCatching { cashLines.fold(0L) { sum, line -> checkedAdd(sum, line.debit) } }.getOrNull()
    val outgoing = runCatching { cashLines.fold(0L) { sum, line -> checkedAdd(sum, line.credit) } }.getOrNull()

    fun begin(kind: CashKind) {
        val max = repository.accountingEngine.getJournalEntries().mapNotNull { e ->
            if (e.id.startsWith("CASH-")) e.id.removePrefix("CASH-").toLongOrNull() else null
        }.maxOrNull() ?: 9999L
        requestId = if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        action = kind
    }

    Column(Modifier.fillMaxSize().background(Color(0xFFF5F7FA))) {
        Surface(color = OyoPrimary, contentColor = Color.White) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الصناديق والمحافظ والبنوك", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("المقبوضات والمدفوعات والأرصدة", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onBack, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("رجوع") }
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FundsAccount.entries.forEach { option ->
                        FilterChip(selected = account == option, onClick = { account = option },
                            label = { Text(when (option) {
                                FundsAccount.CASH -> "الصندوق"
                                FundsAccount.WALLET -> "المحفظة"
                                FundsAccount.BANK -> "البنك"
                            }) })
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(account.title, fontWeight = FontWeight.Bold)
                        Text("جميع الحركات المسجلة", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { CashMetric("إجمالي المقبوضات", incoming, CashGreen) }
            item { CashMetric("إجمالي المدفوعات", outgoing, CashRed) }
            item { CashMetric("الرصيد الحالي", repository.fundsBalance(account), OyoPrimary) }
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
            item {
                OutlinedButton(onClick = { transferring = true }, modifier = Modifier.fillMaxWidth()) { Text("تسجيل تحويل داخلي") }
                Text("تسجيل محاسبي فقط؛ لا ينفذ حوالة لدى البنك أو المحفظة.", style = MaterialTheme.typography.bodySmall)
            }
            item { Text("الحركات الأخيرة", fontWeight = FontWeight.Bold) }
            if (entries.isEmpty()) item { Text("لا توجد حركات نقدية مسجلة.") }
            items(entries.asReversed(), key = { it.id }) { entry ->
                val delta = entry.lines.filter { it.accountId == account.accountId }.fold(0L) { sum, line ->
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

    if (transferring) {
        var target by remember(account) { mutableStateOf(FundsAccount.entries.first { it != account }) }
        var raw by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }
        val id = remember {
            val max = repository.accountingEngine.getJournalEntries()
                .mapNotNull { if (it.id.startsWith("TRF-")) it.id.removePrefix("TRF-").toLongOrNull() else null }
                .maxOrNull() ?: 9999L
            if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        }
        val amount = cashMinor(raw)
        AlertDialog(onDismissRequest = { transferring = false }, title = { Text("تسجيل تحويل داخلي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("من: " + account.title + " — " + repository.fundsBalance(account).toFormattedMoney())
                    Text("إلى:")
                    FundsAccount.entries.filter { it != account }.forEach { option ->
                        FilterChip(selected = target == option, onClick = { target = option }, label = { Text(option.title) })
                    }
                    OutlinedTextField(raw, { raw = it.take(24); error = false }, label = { Text("المبلغ بالريال") }, singleLine = true)
                    OutlinedTextField(note, { note = it.take(200); error = false }, label = { Text("البيان") })
                    Text("لا يتم إرسال أموال فعلياً عبر التطبيق.", style = MaterialTheme.typography.bodySmall)
                    if (error) Text("تعذر الترحيل: تحقق من الرصيد أو التخزين.", color = CashRed)
                }
            },
            confirmButton = {
                TextButton(enabled = amount != null && amount > 0L && note.isNotBlank() && id.isNotBlank(),
                    onClick = {
                        if (amount != null && repository.transferFunds(id, account, target, amount, note)) transferring = false
                        else error = true
                    }) { Text("ترحيل") }
            }, dismissButton = { TextButton(onClick = { transferring = false }) { Text("إلغاء") } })
    }

    action?.let { kind ->
        var raw by remember(kind) { mutableStateOf("") }
        var note by remember(kind) { mutableStateOf("") }
        var error by remember(kind) { mutableStateOf(false) }
        val amount = cashMinor(raw)
        AlertDialog(onDismissRequest = { action = null }, title = { Text(kind.title()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الرصيد المتاح: " + repository.fundsBalance(account).toFormattedMoney())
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
                        if (amount != null && repository.postFunds(requestId, account, kind, amount, note)) action = null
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
