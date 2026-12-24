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
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.OyoChart
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlin.time.Instant

private val CashGreen = OyoCss.success
private val CashRed = OyoCss.destructive

private fun CashKind.title(): String = when (this) {
    CashKind.CAPITAL_DEPOSIT -> "إيداع رأس مال"
    CashKind.OTHER_INCOME -> "إيراد آخر"
    CashKind.EXPENSE -> "مصروف تشغيلي"
    CashKind.OWNER_WITHDRAWAL -> "مسحوبات المالك"
}

/** Reference 053 extended to three ledger accounts; visual extension pending approval. */
@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
fun CashStatementScreen(repository: BusinessRepository, initialAccount: FundsAccount = FundsAccount.CASH, startExpense: Boolean = false, onBack: () -> Unit) {
    var action by remember { mutableStateOf<CashKind?>(null) }
    var requestId by remember { mutableStateOf("") }
    var account by remember(initialAccount) { mutableStateOf(initialAccount) }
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

    LaunchedEffect(startExpense) { if (startExpense) begin(CashKind.EXPENSE) }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Surface(color = OyoCss.background, contentColor = OyoCss.foreground) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الصناديق والمحافظ والبنوك", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("المقبوضات والمدفوعات والأرصدة", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onBack, colors = ButtonDefaults.textButtonColors(contentColor = OyoCss.primary)) { Text("رجوع") }
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FundsAccount.entries.forEach { option ->
                        OyoChip(when (option) {
                            FundsAccount.CASH -> "الصندوق"
                            FundsAccount.WALLET -> "المحفظة"
                            FundsAccount.BANK -> "البنك"
                        }, account == option) { account = option }
                    }
                }
            }
            item {
                AmountBanner(account.title, repository.fundsBalance(account).rials(), "wallet")
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { CashMetric("المقبوضات", incoming, CashGreen) }
                    Box(Modifier.weight(1f)) { CashMetric("المدفوعات", outgoing, CashRed) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton({ begin(CashKind.CAPITAL_DEPOSIT) }, Modifier.weight(1f)) { Text("إيداع رأس مال", fontWeight = FontWeight.Bold) }
                    BigButton({ begin(CashKind.OTHER_INCOME) }, Modifier.weight(1f), variant = OyoButtonVariant.Outline) { Text("إيراد آخر", fontWeight = FontWeight.Bold) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton({ begin(CashKind.EXPENSE) }, Modifier.weight(1f)) { Text("مصروف", fontWeight = FontWeight.Bold) }
                    BigButton({ begin(CashKind.OWNER_WITHDRAWAL) }, Modifier.weight(1f), variant = OyoButtonVariant.Outline) { Text("مسحوبات", fontWeight = FontWeight.Bold) }
                }
            }
            item {
                BigButton({ transferring = true }, Modifier.fillMaxWidth(), variant = OyoButtonVariant.Outline) { Text("تسجيل تحويل داخلي", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(4.dp))
                Text("تسجيل محاسبي فقط؛ لا ينفذ حوالة لدى البنك أو المحفظة.", style = MaterialTheme.typography.bodySmall, color = OyoCss.mutedForeground)
            }
            item { SectionTitle("الحركات الأخيرة") }
            if (entries.isEmpty()) item { EmptyState("لا توجد حركات نقدية مسجلة", icon = "wallet") }
            items(entries.asReversed(), key = { it.id }) { entry ->
                val delta = entry.lines.filter { it.accountId == account.accountId }.fold(0L) { sum, line ->
                    checkedAdd(sum, line.debit - line.credit)
                }
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Glyph(if (delta >= 0) "arrowDown" else "arrowUp", if (delta >= 0) CashGreen else CashRed, Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.description, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Text(entry.id + " · " + Instant.fromEpochMilliseconds(entry.timestamp).toString().take(16).replace('T', ' '),
                                style = MaterialTheme.typography.labelSmall, color = OyoCss.mutedForeground)
                        }
                        Text((if (delta > 0) "+" else "") + delta.rials(),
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
                    Text("من: " + account.title + " — " + repository.fundsBalance(account).rials())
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
        var category by remember(kind) { mutableStateOf("") }
        val amount = cashMinor(raw)
        AlertDialog(onDismissRequest = { action = null }, title = { Text(kind.title()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الرصيد المتاح: " + repository.fundsBalance(account).rials())
                    OutlinedTextField(raw, { raw = it.take(24); error = false }, label = { Text("المبلغ بالريال") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (kind == CashKind.EXPENSE) {
                        Text("بند المصروف", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.mutedForeground)
                        (OyoChart.expenseCategories + repository.customAccounts.filter { it.type == com.oyoplast.myoyobusinessapp.model.Account.AccountType.EXPENSE && it.parent == "G52" }).chunked(3).forEach { rowOptions ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowOptions.forEach { option ->
                                    FilterChip(selected = category == option.code, onClick = { category = option.code },
                                        label = { Text(option.name) })
                                }
                            }
                        }
                    }
                    OutlinedTextField(note, { note = it.take(200); error = false }, label = { Text("البيان") },
                        modifier = Modifier.fillMaxWidth())
                    if (error) Text("تعذر حفظ الحركة. تحقق من الرصيد أو أعد فتح التطبيق.", color = CashRed)
                }
            },
            confirmButton = {
                TextButton(enabled = amount != null && amount > 0L && note.isNotBlank() && requestId.isNotBlank(),
                    onClick = {
                        if (amount != null && repository.postFunds(requestId, account, kind, amount, note,
                                category.takeIf { it.isNotBlank() })) action = null
                        else error = true
                    }) { Text("ترحيل") }
            }, dismissButton = { TextButton(onClick = { action = null }) { Text("إلغاء") } })
    }
}

@Composable
private fun CashMetric(label: String, amount: Long?, color: Color) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontWeight = FontWeight.Medium, color = OyoCss.foreground)
            Text(amount?.rials() ?: "يتجاوز الحد", color = color, fontWeight = FontWeight.Bold)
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
