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
import com.oyoplast.myoyobusinessapp.engine.cashAt
import com.oyoplast.myoyobusinessapp.engine.cashFlow
import com.oyoplast.myoyobusinessapp.ui.platformDocumentAction
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock
import kotlin.time.Instant

/** OYO-REPORT-01 (B7): direct cash flow over a chosen range, tied to opening and closing cash. */
private enum class CashPeriod(val label: String) {
    TODAY("اليوم"), WEEK("آخر 7 أيام"), MONTH("هذا الشهر"), QUARTER("هذا الربع"), YEAR("هذه السنة"), ALL("كل الفترات")
}

private const val OYO_TZ = 10_800_000L      // Yemen is UTC+3 with no daylight saving
private const val OYO_DAY = 86_400_000L

private fun two(value: Int): String = if (value < 10) "0" + value else value.toString()

/** Local midnight of an ISO date (YYYY-MM-DD) in Yemen time. */
private fun oyoMidnight(date: String): Long? =
    runCatching { Instant.parse(date + "T00:00:00Z").toEpochMilliseconds() - OYO_TZ }.getOrNull()

private fun periodStart(now: Long, period: CashPeriod): Long {
    val today = personalDate(now)                       // YYYY-MM-DD in Yemen time
    val year = today.take(4).toIntOrNull() ?: return 0L
    val month = today.substring(5, 7).toIntOrNull() ?: return 0L
    return when (period) {
        CashPeriod.TODAY -> ((now + OYO_TZ) / OYO_DAY) * OYO_DAY - OYO_TZ
        CashPeriod.WEEK -> ((now + OYO_TZ) / OYO_DAY) * OYO_DAY - OYO_TZ - 6 * OYO_DAY
        CashPeriod.MONTH -> oyoMidnight(year.toString() + "-" + two(month) + "-01") ?: 0L
        CashPeriod.QUARTER -> oyoMidnight(year.toString() + "-" + two(((month - 1) / 3) * 3 + 1) + "-01") ?: 0L
        CashPeriod.YEAR -> oyoMidnight(year.toString() + "-01-01") ?: 0L
        CashPeriod.ALL -> 0L
    }
}

@Composable
internal fun CashFlowScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    var period by remember { mutableStateOf(CashPeriod.MONTH) }
    val from = periodStart(now, period)
    val ledger = repository.accountingEngine
    val flow = runCatching { ledger.cashFlow(from, now) }.getOrNull()
    val opening = runCatching { ledger.cashAt(from, before = true) }.getOrNull()
    val closing = runCatching { ledger.cashAt(now) }.getOrNull()
    val documentAction = platformDocumentAction()

    fun reportText(): String = buildString {
        appendLine("قائمة التدفقات النقدية — " + period.label)
        appendLine("من " + personalDate(from) + " إلى " + personalDate(now))
        appendLine("الرصيد الافتتاحي: " + (opening?.rials() ?: "—"))
        appendLine("التدفقات التشغيلية: " + (flow?.operating?.rials() ?: "—"))
        appendLine("التدفقات الاستثمارية: " + (flow?.investing?.rials() ?: "—"))
        appendLine("التدفقات التمويلية: " + (flow?.financing?.rials() ?: "—"))
        appendLine("صافي التغير في النقدية: " + (flow?.net?.rials() ?: "—"))
        appendLine("الرصيد الختامي: " + (closing?.rials() ?: "—"))
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("التدفقات النقدية", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("من " + personalDate(from) + " إلى " + personalDate(now), fontSize = 12.5.sp,
                    color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CashPeriod.entries.forEach { option ->
                    OyoChip(option.label, period == option) { period = option }
                }
            }
            if (flow == null || opening == null || closing == null) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("تعذر احتساب التدفقات ضمن حدود القيم المالية.", fontSize = 13.sp,
                        color = OyoCss.mutedForeground)
                }
            } else {
                Panel(Modifier.fillMaxWidth()) {
                    Text("النقدية والصناديق", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    CashLine("الرصيد الافتتاحي", opening)
                    CashLine("التدفقات التشغيلية", flow.operating)
                    CashLine("التدفقات الاستثمارية", flow.investing)
                    CashLine("التدفقات التمويلية", flow.financing)
                    CashLine("صافي التغير في النقدية", flow.net, bold = true)
                    CashLine("الرصيد الختامي", closing, bold = true)
                }
                Panel(Modifier.fillMaxWidth()) {
                    Text("كيف يُحسب", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("النقدية تشمل الصندوق والمحفظة والبنك ونقديات العملات الأجنبية بقيمتها الدفترية. " +
                        "رأس المال والمسحوبات تُصنَّف تمويلية، وما عداها تشغيلي. الأصول الثابتة لم تُفعَّل بعد " +
                        "لذلك التدفقات الاستثمارية صفر.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                }
                if (documentAction != null) {
                    BigButton(onClick = { runCatching { documentAction("print", "التدفقات النقدية", reportText()) } },
                        variant = OyoButtonVariant.Outline, modifier = Modifier.fillMaxWidth()) {
                        Text("طباعة / PDF", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun CashLine(label: String, amount: Long, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) OyoCss.foreground else OyoCss.mutedForeground)
        Text(amount.rials(), fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = when {
                amount < 0L -> OyoCss.destructive
                bold -> OyoCss.primaryDeep
                else -> OyoCss.foreground
            })
    }
}
