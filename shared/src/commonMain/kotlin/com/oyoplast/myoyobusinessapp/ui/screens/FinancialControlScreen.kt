package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.*
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
internal fun FinancialControlScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var confirm by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf("") }
    val ledger = repository.accountingEngine
    val entries = ledger.getJournalEntries()
    val report = runCatching { ledger.financialReport() }.getOrNull()
    val findings = repository.auditBusiness()
    val closings = entries.filter { it.id.startsWith("CLOSE-") }.sortedBy { it.timestamp }
    val hasNominal = ledger.getAccounts().any {
        (it.type == com.oyoplast.myoyobusinessapp.model.Account.AccountType.REVENUE ||
            it.type == com.oyoplast.myoyobusinessapp.model.Account.AccountType.EXPENSE) && it.balance != 0L
    }
    fun date(value: Long) = Instant.fromEpochMilliseconds(value).toString()
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("الإقفال والرقابة المالية", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("مطابقة البيانات المحلية", fontWeight = FontWeight.Bold)
                        if (findings.isEmpty()) Text("لم تظهر اختلافات في الفحوصات الحالية.")
                        else findings.forEach { finding ->
                            Text(finding.code + " — " + finding.detail,
                                color = if (finding.severity == AuditSeverity.ERROR) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface)
                        }
                        Text("هذا فحص محلي وليس تدقيقاً مستقلاً أو إثباتاً ضد التلاعب.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("إقفال نتيجة النشاط", fontWeight = FontWeight.Bold)
                        Text("النتيجة غير المقفلة: " + (report?.netProfit?.toFormattedMoney() ?: "غير متاحة"))
                        Text("الأرباح والخسائر المرحلة: " + (report?.retainedEarnings?.toFormattedMoney() ?: "غير متاحة"))
                        Text(if (repository.closedThrough < 0L) "لا يوجد قفل سابق" else "مقفل حتى " + date(repository.closedThrough))
                        Text("يُنقل الرصيد الاسمي إلى الأرباح المرحلة ويُقفل الترحيل حتى وقت العملية. احفظ نسخة احتياطية أولاً.")
                        Button(onClick = { confirm = Clock.System.now().toEpochMilliseconds() },
                            enabled = hasNominal && report != null && findings.none { it.severity == AuditSeverity.ERROR },
                            modifier = Modifier.fillMaxWidth()) { Text("إقفال الفترة الحالية") }
                        if (message.isNotBlank()) Text(message)
                    }
                }
            }
            item { Text("سجل الإقفالات", fontWeight = FontWeight.Bold) }
            if (closings.isEmpty()) item { Text("لا توجد إقفالات مالية سابقة.") }
            closings.indices.reversed().forEach { index ->
                val entry = closings[index]
                val from = if (index == 0) 0L else closings[index - 1].timestamp + 1L
                val income = runCatching { ledger.periodIncome(from, entry.timestamp) }.getOrNull()
                val position = runCatching { ledger.reportAt(entry.timestamp) }.getOrNull()
                item(key = entry.id) {
                    Panel(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(date(entry.timestamp), fontWeight = FontWeight.Bold)
                            Text("الإيرادات: " + (income?.revenue?.toFormattedMoney() ?: "غير متاح"))
                            Text("صافي نتيجة الفترة: " + (income?.netProfit?.toFormattedMoney() ?: "غير متاح"))
                            Text("الأرباح المرحلة: " + (position?.retainedEarnings?.toFormattedMoney() ?: "غير متاح"))
                        }
                    }
                }
            }
        }
    }
    confirm?.let { cutoff ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("تأكيد الإقفال المالي") },
            text = { Text("إقفال جميع الأرصدة الاسمية حتى " + date(cutoff) +
                ". لا يوجد إلغاء أو إعادة فتح في هذا الإصدار. لا تستخدمه على بيانات حقيقية قبل اعتماد الاختبارات.") },
            confirmButton = { TextButton(onClick = {
                message = if (repository.closeFinancialPeriod(cutoff)) "تم ترحيل الإقفال وحفظه." else "رُفض الإقفال؛ راجع التوقيت والأرصدة والتخزين."
                confirm = null
            }) { Text("تأكيد الإقفال") } }, dismissButton = { TextButton(onClick = { confirm = null }) { Text("إلغاء") } })
    }
}
