package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun ReportsScreen(repository: BusinessRepository) {
    var tab by remember { mutableStateOf(0) }
    var showControls by remember { mutableStateOf(false) }
    var showFinancialControl by remember { mutableStateOf(false) }
    if (showFinancialControl) {
        FinancialControlScreen(repository) { showFinancialControl = false }
        return
    }
    if (showControls) {
        InvoiceControlsScreen(repository) { showControls = false }
        return
    }
    val ledger = repository.accountingEngine
    val report = runCatching { ledger.financialReport() }.getOrNull()
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (report == null) {
            Text("تعذر احتساب التقرير ضمن حدود القيم المالية.", color = MaterialTheme.colorScheme.error)
            return@Column
        }
        Panel(Modifier.fillMaxWidth()){
            MenuRow("الفواتير والمرتجعات","receipt",{ showControls=true },"البحث في الفواتير وقفل الفترة")
            HorizontalDivider()
            MenuRow("الرقابة المالية","chart",{ showFinancialControl=true },"الإقفال ومراجعة الأرصدة")
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("الدخل", "المركز", "المراجعة", "اليومية").forEachIndexed { index, title ->
                FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(title) })
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { AmountBanner("نتيجة النشاط منذ آخر إقفال مالي",report.netProfit.rials(),"chart") }
            when (tab) {
                0 -> item {
                    ReportCard("قائمة الدخل") {
                        ReportLine("الإيرادات (شاملة فروق الصرف)", report.revenue)
                        ReportLine("منها أرباح فروق الصرف", ledger.getAccounts().first{it.id==com.oyoplast.myoyobusinessapp.engine.AccountingEngine.ACC_FX_GAIN}.balance)
                        ReportLine("تكلفة المبيعات", report.costOfSales)
                        ReportLine("المصروفات (شاملة فروق الصرف)", report.operatingExpenses)
                        ReportLine("منها خسائر فروق الصرف", ledger.getAccounts().first{it.id==com.oyoplast.myoyobusinessapp.engine.AccountingEngine.ACC_FX_LOSS}.balance)
                        HorizontalDivider()
                        ReportLine("صافي الربح / الخسارة", report.netProfit)
                    }
                }
                1 -> item {
                    ReportCard("المركز المالي") {
                        ReportLine("الأصول", report.assets)
                        ReportLine("الالتزامات", report.liabilities)
                        ReportLine("رأس المال وصافي المسحوبات", report.capital)
                        ReportLine("الأرباح والخسائر المرحلة", report.retainedEarnings)
                        ReportLine("نتيجة النشاط", report.netProfit)
                        ReportLine("حقوق الملكية", report.equityIncludingProfit)
                        Text(if (report.positionBalanced) "المركز المالي متوازن" else "المركز المالي غير متوازن",
                            color = if (report.positionBalanced) Color(0xFF16803D) else MaterialTheme.colorScheme.error)
                    }
                }
                2 -> {
                    item {
                        ReportCard("ميزان المراجعة بالأرصدة") {
                            ReportLine("إجمالي المدين", report.totalDebit)
                            ReportLine("إجمالي الدائن", report.totalCredit)
                            Text(if (report.trialBalanced) "متوازن" else "غير متوازن",
                                color = if (report.trialBalanced) Color(0xFF16803D) else MaterialTheme.colorScheme.error)
                        }
                    }
                    items(report.trialBalance, key = { it.account.id }) { row ->
                        ReportCard(row.account.id + " — " + row.account.name) {
                            ReportLine("مدين", row.debit)
                            ReportLine("دائن", row.credit)
                        }
                    }
                }
                else -> {
                    val entries = ledger.getJournalEntries()
                    if (entries.isEmpty()) item { Text("لا توجد قيود مرحلة.") }
                    items(entries.asReversed(), key = { it.id }) { entry ->
                        ReportCard(entry.description) {
                            Text(entry.id, style = MaterialTheme.typography.bodySmall)
                            entry.lines.forEach { line ->
                                Text(line.accountName, fontWeight = FontWeight.Medium)
                                ReportLine("مدين", line.debit)
                                ReportLine("دائن", line.credit)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun ReportLine(label: String, value: Money) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f))
        Text(value.rials(), color = OyoPrimary, fontWeight = FontWeight.Medium)
    }
}
