package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.engine.PeriodIncome
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.engine.periodIncome
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlin.time.Clock

private const val DASH_DAY = 86_400_000L
private const val DASH_OFFSET = 10_800_000L
private fun dashDayStart(now: Long): Long = ((now + DASH_OFFSET) / DASH_DAY) * DASH_DAY - DASH_OFFSET
private fun dashDelta(current: Long?, previous: Long?): Int? =
    if (current != null && previous != null && previous > 0) (((current - previous) * 100) / previous).toInt() else null
private fun dashMoney(value: Long?): String =
    if (value == null) "غير متاح" else value.rials().substringBefore(" ").substringBefore(".") + " ريال"

/** Main control dashboard opened from the "أداء متجرك هذا الأسبوع" card. */
@Composable
internal fun ControlDashboardScreen(repository: BusinessRepository, open: (Int) -> Unit, onBack: () -> Unit,
                                   demoMode: Boolean = false) {
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    val today = dashDayStart(now)
    val elapsed = now - today
    val invoices = repository.invoices
    val journal = repository.accountingEngine.getJournalEntries()
    val kpis = remember(journal, now) {
        listOf(
            runCatching { repository.accountingEngine.periodIncome(today, now) }.getOrNull(),
            runCatching { repository.accountingEngine.periodIncome(today - DASH_DAY, today - DASH_DAY + elapsed) }.getOrNull(),
            runCatching { repository.accountingEngine.periodIncome(today - 6 * DASH_DAY, now) }.getOrNull(),
            runCatching { repository.accountingEngine.periodIncome(today - 13 * DASH_DAY, today - 7 * DASH_DAY) }.getOrNull(),
        )
    }
    val todayIn = kpis[0]
    val yesterdayIn = kpis[1]
    val weekIn = kpis[2]
    val prevWeekIn = kpis[3]

    val series = remember(invoices, today) {
        (6 downTo 0).map { d ->
            val start = today - d * DASH_DAY
            invoices.filter {
                it.status == Invoice.InvoiceStatus.COMPLETED && it.timestamp in start until start + DASH_DAY
            }.sumOf { invoice ->
                when (invoice.type) {
                    Invoice.InvoiceType.SALE -> invoice.totalAmount
                    Invoice.InvoiceType.SALE_RETURN -> -invoice.totalAmount
                    else -> 0L
                }
            }.coerceAtLeast(0L)
        }
    }
    val labels = remember(today) {
        (6 downTo 0).map { d ->
            val text = personalDate(today - d * DASH_DAY)
            if (text.length >= 10) text.substring(5, 10) else text
        }
    }

    val products = repository.products
    val totalSkus = products.size
    val inStock = products.count { it.stockQuantity > 0.0 }
    val pct = if (totalSkus > 0) (inStock * 100 / totalSkus).coerceIn(0, 100) else 0
    val stockValue = runCatching {
        products.fold(0L) { sum, p -> checkedAdd(sum, (p.stockQuantity * p.buyPrice).toLong()) }
    }.getOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("لوحة التحكم الرئيسية", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("نظرة عامة على أداء أعمالك اليوم", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard("مبيعات اليوم", dashMoney(todayIn?.revenue), "receipt",
                dashDelta(todayIn?.revenue, yesterdayIn?.revenue), "مقارنة بالأمس", Modifier.weight(1f))
            KpiCard("مبيعات آخر 7 أيام", dashMoney(weekIn?.revenue), "cart",
                dashDelta(weekIn?.revenue, prevWeekIn?.revenue), "مقارنة بالأسبوع الماضي", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard("إجمالي المصروفات", dashMoney(todayIn?.operatingExpenses), "wallet",
                dashDelta(todayIn?.operatingExpenses, yesterdayIn?.operatingExpenses), "مقارنة بالأمس", Modifier.weight(1f))
            KpiCard("صافي الربح", dashMoney(todayIn?.netProfit), "trend",
                dashDelta(todayIn?.netProfit, yesterdayIn?.netProfit), "مقارنة بالأمس", Modifier.weight(1f))
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("حركة المبيعات (آخر 7 أيام)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            SalesLineChart(series, labels)
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("مستوى المخزون", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        val inset = stroke / 2
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(Color(0xFFE5E9F0), -90f, 360f, false,
                            topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(OyoCss.primary, -90f, 360f * pct / 100f, false,
                            topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Text("$pct%", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(OyoCss.successSoft), contentAlignment = Alignment.Center) {
                            Glyph("check", OyoCss.success, Modifier.size(12.dp))
                        }
                        Text("متوفر", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.success)
                    }
                    Text("من إجمالي الأصناف", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Spacer(Modifier.height(4.dp))
                    Text("المخزون الحالي", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(dashMoney(stockValue), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        Box(Modifier.clip(OyoRadius.pillShape).background(OyoCss.secondary).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("$totalSkus صنف", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primaryDeep)
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("الاختصارات السريعة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Row(Modifier.clip(OyoRadius.pillShape).oyoTap({ open(15) }).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("الكل", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("نقطة البيع\n(POS)", "calculator", true, { open(1) }, Modifier.weight(1f))
            QuickTile("المخزون والأصناف", "boxes", false, { open(2) }, Modifier.weight(1f))
            QuickTile("العملاء والديون", "people", false, { open(4) }, Modifier.weight(1f))
            QuickTile("الموردون والمشتريات", "truck", false, { open(3) }, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("التقارير والتحليلات", "report", false, { open(5) }, Modifier.weight(1f))
            QuickTile("المخزون والجرد", "clipboard", false, { open(27) }, Modifier.weight(1f))
            QuickTile("المحاسبة والمالية", "coins", false, { open(7) }, Modifier.weight(1f))
            QuickTile("الإعدادات والصلاحيات", "gear", false, { open(24) }, Modifier.weight(1f))
        }
        if (demoMode) {
            Text("الأرقام المعروضة بيانات تجريبية", fontSize = 12.sp, color = OyoCss.mutedForeground,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun KpiCard(title: String, value: String, icon: String, delta: Int?, compare: String, modifier: Modifier = Modifier) {
    Column(modifier.oyoCard().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 12.sp, color = OyoCss.mutedForeground, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                Glyph(icon, OyoCss.primary, Modifier.size(17.dp))
            }
        }
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (delta != null) {
                val up = delta >= 0
                Glyph(if (up) "arrowUp" else "arrowDown", if (up) OyoCss.success else OyoCss.destructive, Modifier.size(12.dp))
                Text((if (up) "+" else "") + delta + "%", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = if (up) OyoCss.success else OyoCss.destructive)
            }
            Text(compare, fontSize = 10.sp, color = OyoCss.mutedForeground, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuickTile(label: String, icon: String, highlight: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.oyoTap(onClick).oyoCard(OyoRadius.cardShape, color = if (highlight) OyoCss.primary else OyoCss.card)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Glyph(icon, if (highlight) Color.White else OyoCss.primaryDeep, Modifier.size(24.dp))
        Text(label, fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (highlight) Color.White else OyoCss.foreground, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun SalesLineChart(values: List<Long>, labels: List<String>) {
    val line = OyoCss.primary
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 6.dp)) {
            if (values.size < 2) return@Canvas
            val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
            val w = size.width
            val h = size.height
            val pad = 6.dp.toPx()
            val stepX = (w - pad * 2) / (values.size - 1)
            fun px(i: Int) = pad + stepX * i
            fun py(v: Long) = h - pad - ((v / max) * (h - pad * 2))
            for (g in 0..3) {
                val y = pad + (h - pad * 2) * g / 3f
                drawLine(Color(0xFFE5E9F0), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            val pts = values.mapIndexed { i, v -> Offset(px(i), py(v)) }
            val path = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val area = Path().apply {
                addPath(path)
                lineTo(pts.last().x, h - pad)
                lineTo(pts.first().x, h - pad)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.26f), line.copy(alpha = 0.02f)), startY = 0f, endY = h))
            drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            pts.forEach { drawCircle(line, radius = 3.5.dp.toPx(), center = it) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, fontSize = 10.sp, color = OyoCss.mutedForeground) }
        }
    }
}
