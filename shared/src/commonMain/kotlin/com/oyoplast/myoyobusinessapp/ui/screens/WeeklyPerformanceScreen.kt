package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.rials
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

private const val PERF_DAY = 86_400_000L
private const val PERF_OFFSET = 10_800_000L
private fun perfDayStart(now: Long) = ((now + PERF_OFFSET) / PERF_DAY) * PERF_DAY - PERF_OFFSET
private fun Long.perfMoney() = rials().substringBefore(" ") + " ريال"

@Composable
internal fun WeeklyPerformanceScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val now = Clock.System.now().toEpochMilliseconds()
    val today = perfDayStart(now)
    fun dayNet(start: Long): Long = repository.invoices.filter {
        it.status == Invoice.InvoiceStatus.COMPLETED && it.timestamp in start until start + PERF_DAY
    }.sumOf { invoice ->
        when (invoice.type) {
            Invoice.InvoiceType.SALE -> invoice.totalAmount
            Invoice.InvoiceType.SALE_RETURN -> -invoice.totalAmount
            else -> 0L
        }
    }
    val days = (6 downTo 0).map { d -> dayNet(today - d * PERF_DAY) }
    val previous = (13 downTo 7).map { d -> dayNet(today - d * PERF_DAY) }
    val currentTotal = days.sum()
    val previousTotal = previous.sum()
    val change = if (previousTotal > 0) (((currentTotal - previousTotal) * 100) / previousTotal).toInt() else null
    val invoices = repository.invoices.count {
        it.status == Invoice.InvoiceStatus.COMPLETED && it.type == Invoice.InvoiceType.SALE &&
            it.timestamp in today - 6 * PERF_DAY until today + PERF_DAY
    }
    val best = days.maxOrNull() ?: 0L
    val average = if (days.isEmpty()) 0L else currentTotal / days.size
    val labels = listOf("السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
    val max = best.coerceAtLeast(1L)

    Column(Modifier.fillMaxSize().background(OyoCss.background).verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("أداء متجرك هذا الأسبوع", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("ملخص المبيعات فقط", fontSize = 13.sp, color = OyoCss.mutedForeground)
            }
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = OyoCss.primary)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("مبيعات الأسبوع", color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
                Text(currentTotal.perfMoney(), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(if (change == null) "لا توجد بيانات كافية للأسبوع الماضي"
                    else (if (change >= 0) "↑ " else "↓ ") + kotlin.math.abs(change) + "% مقارنة بالأسبوع الماضي",
                    color = Color.White.copy(alpha = .9f), fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PerformanceMetric("الفواتير", invoices.toString(), "receipt", Modifier.weight(1f))
            PerformanceMetric("متوسط اليوم", average.perfMoney(), "chart", Modifier.weight(1f))
            PerformanceMetric("أفضل يوم", best.perfMoney(), "trend", Modifier.weight(1f))
        }
        Panel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("المبيعات اليومية", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                days.forEachIndexed { index, value ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(labels[index], Modifier.width(58.dp), fontSize = 12.sp, color = OyoCss.mutedForeground)
                        Box(Modifier.weight(1f).height(10.dp).background(OyoCss.muted, RoundedCornerShape(50))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth((value.toFloat() / max).coerceIn(0f, 1f))
                                .background(OyoCss.primary, RoundedCornerShape(50)))
                        }
                        Text(value.perfMoney(), Modifier.widthIn(min = 82.dp), fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    }
                }
            }
        }
        Text("لا توجد إعدادات في هذه الصفحة؛ تُحدّث الأرقام تلقائيًا من المبيعات المسجلة.",
            fontSize = 12.sp, color = OyoCss.mutedForeground)
    }
}

@Composable
private fun PerformanceMetric(label: String, value: String, icon: String, modifier: Modifier) {
    Column(modifier.oyoCard().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Glyph(icon, OyoCss.primary, Modifier.size(22.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 2)
        Text(label, fontSize = 11.sp, color = OyoCss.mutedForeground)
    }
}
