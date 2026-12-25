@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.engine.expensesByAccount
import com.oyoplast.myoyobusinessapp.engine.periodIncome
import com.oyoplast.myoyobusinessapp.engine.purchasesBySupplier
import com.oyoplast.myoyobusinessapp.engine.reportAt
import com.oyoplast.myoyobusinessapp.engine.salesByCustomer
import com.oyoplast.myoyobusinessapp.engine.salesByItem
import com.oyoplast.myoyobusinessapp.engine.stockAlerts
import com.oyoplast.myoyobusinessapp.ui.platformDocumentAction
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

/** OYO-REPORT-03 (B7): period income, trial balance, position and operational reports in one place. */
@Composable
internal fun AnalyticalReportsScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    var period by remember { mutableStateOf(ReportPeriod.MONTH) }
    val from = reportPeriodStart(now, period)
    val ledger = repository.accountingEngine
    val income = runCatching { ledger.periodIncome(from, now) }.getOrNull()
    val position = runCatching { ledger.reportAt(now) }.getOrNull()
    val expenses = runCatching { ledger.expensesByAccount(from, now) }.getOrNull().orEmpty()
    val items = remember(period, repository.invoices.size) { salesByItem(repository.invoices, from, now) }
    val customers = remember(period, repository.invoices.size) { salesByCustomer(repository.invoices, from, now) }
    val suppliers = remember(period, repository.invoices.size) { purchasesBySupplier(repository.invoices, from, now) }
    val alerts = remember(repository.products.size, repository.invoices.size) {
        stockAlerts(repository.products, repository.invoices, now)
    }
    val documentAction = platformDocumentAction()
    val range = personalDate(from) + " إلى " + personalDate(now)

    fun printText(): String = buildString {
        appendLine("التقارير التحليلية — " + period.label)
        appendLine("الفترة: " + range)
        appendLine()
        appendLine("قائمة الدخل")
        appendLine("الإيرادات: " + (income?.revenue?.rials() ?: "—"))
        appendLine("تكلفة المبيعات: " + (income?.costOfSales?.rials() ?: "—"))
        appendLine("المصروفات التشغيلية: " + (income?.operatingExpenses?.rials() ?: "—"))
        appendLine("صافي الربح: " + (income?.netProfit?.rials() ?: "—"))
        appendLine()
        if (position != null) {
            appendLine("المركز المالي كما في " + personalDate(now))
            appendLine("الأصول: " + position.assets.rials())
            appendLine("الالتزامات: " + position.liabilities.rials())
            appendLine("رأس المال والمسحوبات: " + position.capital.rials())
            appendLine("الأرباح المحتجزة: " + position.retainedEarnings.rials())
            appendLine("حقوق الملكية مع ربح الفترة: " + position.equityIncludingProfit.rials())
            appendLine("ميزان المراجعة: " + if (position.trialBalanced) "متوازن" else "غير متوازن")
            appendLine("المركز المالي: " + if (position.positionBalanced) "متوازن" else "غير متوازن")
            appendLine()
        }
        appendLine("المبيعات حسب الصنف")
        items.take(15).forEach { appendLine("- " + it.name + " | كمية " + it.quantity + " | " + it.revenue.rials()) }
        appendLine()
        appendLine("المبيعات حسب العميل")
        customers.take(15).forEach { appendLine("- " + it.name + " | " + it.total.rials()) }
        appendLine()
        appendLine("المشتريات حسب المورد")
        suppliers.take(15).forEach { appendLine("- " + it.name + " | " + it.total.rials()) }
        appendLine()
        appendLine("المصروفات حسب البند")
        expenses.forEach { appendLine("- " + it.name + " | " + it.amount.rials()) }
        appendLine()
        appendLine("تنبيهات المخزون")
        appendLine("تحت الحد الأدنى: " + alerts.belowMinimum.joinToString("، ") { it.name }.ifBlank { "لا يوجد" })
        appendLine("راكدة منذ 60 يومًا: " + alerts.idle.joinToString("، ") { it.name }.ifBlank { "لا يوجد" })
    }

    fun csvText(): String = buildString {
        appendLine("القسم,البند,القيمة")
        income?.let {
            appendLine("قائمة الدخل,الإيرادات," + it.revenue)
            appendLine("قائمة الدخل,تكلفة المبيعات," + it.costOfSales)
            appendLine("قائمة الدخل,المصروفات التشغيلية," + it.operatingExpenses)
            appendLine("قائمة الدخل,صافي الربح," + it.netProfit)
        }
        items.forEach { appendLine("المبيعات حسب الصنف," + it.name.replace(",", " ") + "," + it.revenue) }
        customers.forEach { appendLine("المبيعات حسب العميل," + it.name.replace(",", " ") + "," + it.total) }
        suppliers.forEach { appendLine("المشتريات حسب المورد," + it.name.replace(",", " ") + "," + it.total) }
        expenses.forEach { appendLine("المصروفات حسب البند," + it.name.replace(",", " ") + "," + it.amount) }
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("التقارير التحليلية", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("الفترة: " + range, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReportPeriod.entries.forEach { option ->
                    OyoChip(option.label, period == option) { period = option }
                }
            }
            if (income == null || position == null) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("تعذر احتساب التقارير ضمن حدود القيم المالية.", fontSize = 13.sp,
                        color = OyoCss.mutedForeground)
                }
            } else {
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("قائمة الدخل")
                    ReportLine("الإيرادات", income.revenue)
                    ReportLine("تكلفة المبيعات", income.costOfSales)
                    ReportLine("المصروفات التشغيلية", income.operatingExpenses)
                    ReportLine("صافي الربح", income.netProfit, bold = true)
                }
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("المركز المالي كما في " + personalDate(now))
                    ReportLine("الأصول", position.assets)
                    ReportLine("الالتزامات", position.liabilities)
                    ReportLine("رأس المال والمسحوبات", position.capital)
                    ReportLine("الأرباح المحتجزة", position.retainedEarnings)
                    ReportLine("حقوق الملكية مع ربح الفترة", position.equityIncludingProfit, bold = true)
                    Text(if (position.trialBalanced && position.positionBalanced) "الميزان والمركز متوازنان"
                        else "تحذير: الميزان أو المركز غير متوازن — راجع التدقيق",
                        fontSize = 12.5.sp,
                        color = if (position.trialBalanced && position.positionBalanced) OyoCss.mutedForeground
                        else OyoCss.destructive)
                }
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("المبيعات حسب الصنف")
                    if (items.isEmpty()) MutedHint("لا مبيعات في هذه الفترة.")
                    items.take(10).forEach { ReportLine(it.name + " · " + it.quantity, it.revenue) }
                }
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("المبيعات حسب العميل")
                    if (customers.isEmpty()) MutedHint("لا مبيعات آجلة في هذه الفترة.")
                    customers.take(10).forEach { ReportLine(it.name + " · " + it.count + " فاتورة", it.total) }
                }
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("المشتريات حسب المورد")
                    if (suppliers.isEmpty()) MutedHint("لا مشتريات في هذه الفترة.")
                    suppliers.take(10).forEach { ReportLine(it.name + " · " + it.count + " فاتورة", it.total) }
                }
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("المصروفات حسب البند")
                    if (expenses.isEmpty()) MutedHint("لا مصروفات في هذه الفترة.")
                    expenses.forEach { ReportLine(it.name, it.amount) }
                }
                Panel(Modifier.fillMaxWidth()) {
                    ReportTitle("تنبيهات المخزون")
                    MutedHint("تحت الحد الأدنى: " + alerts.belowMinimum.take(8).joinToString("، ") { it.name + " (" + it.stockQuantity + ")" }
                        .ifBlank { "لا يوجد" })
                    MutedHint("راكدة منذ 60 يومًا: " + alerts.idle.take(8).joinToString("، ") { it.name }
                        .ifBlank { "لا يوجد" })
                }
                if (documentAction != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton(onClick = { runCatching { documentAction("print", "التقارير التحليلية", printText()) } },
                            variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                            Text("طباعة / PDF", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        BigButton(onClick = { runCatching { documentAction("share", "التقارير التحليلية CSV", csvText()) } },
                            variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                            Text("تصدير CSV", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            CostCenterPanel(repository)
            ActivityPanel(repository)
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ReportTitle(text: String) {
    Text(text, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
}

@Composable
private fun MutedHint(text: String) {
    Text(text, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
}

@Composable
private fun ReportLine(label: String, amount: Long, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) OyoCss.foreground else OyoCss.mutedForeground)
        Text(amount.rials(), fontSize = 13.5.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = if (amount < 0L) OyoCss.destructive else OyoCss.foreground)
    }
}
