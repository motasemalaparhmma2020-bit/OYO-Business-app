package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** باقة اشتراك — الأسعار بالريال اليمني (وحدات صغرى 1/100). */
internal data class SubscriptionPlan(
    val code: String,
    val name: String,
    val flag: String?,
    val pricesMinor: Map<Int, Long>, // المدة بالأشهر -> السعر
    val features: List<String>
)

internal data class SubscriptionRequest(
    val id: String,
    val planName: String,
    val durationMonths: Int,
    val finalPriceMinor: Long,
    val transferNumber: String,
    val note: String,
    val status: String
)

internal val subscriptionPlans = listOf(
    SubscriptionPlan("basic", "المحاسبي", "الأساس", mapOf(3 to 250_000L, 6 to 450_000L, 12 to 800_000L), listOf(
        "المحاسبة الكاملة", "فواتير البيع والشراء", "سندات القبض والصرف", "المرتجعات والقيود اليومية", "التقارير المالية"
    )),
    SubscriptionPlan("pro", "الاحترافي", "الأكثر طلباً", mapOf(3 to 400_000L, 6 to 720_000L, 12 to 1_200_000L), listOf(
        "كل مزايا المحاسبي", "المزامنة التلقائية بين المشتركين", "القيد العكسي عند الموافقة", "مشاركة السندات والفواتير"
    )),
    SubscriptionPlan("premium", "الشامل", null, mapOf(3 to 600_000L, 6 to 1_080_000L, 12 to 1_800_000L), listOf(
        "كل مزايا الاحترافي", "وكلاء AI يعملون دون إنترنت", "الماسح الذكي للفواتير", "دعم بأولوية"
    ))
)

private fun dailyRials(priceMinor: Long): Long = priceMinor / 100 / 365

/** تبويب «الاشتراك»: اختيار الباقة ← طلب (حوالة + ملاحظة + إثبات) ← حالة الطلب. */
@Composable
internal fun SubscriptionScreen() {
    var step by remember { mutableStateOf(0) }
    var plan by remember { mutableStateOf(subscriptionPlans[1]) }
    var duration by remember { mutableStateOf(12) }
    var transfer by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var request by remember { mutableStateOf<SubscriptionRequest?>(null) }

    when (step) {
        0 -> PlansStep(selected = plan, onPick = { plan = it; step = 1 })
        1 -> OrderStep(plan, duration, onDuration = { duration = it }, transfer, onTransfer = { transfer = it },
            note, onNote = { note = it }, onBack = { step = 0 }, onSubmit = {
                val price = plan.pricesMinor[duration] ?: 0L
                request = SubscriptionRequest(
                    id = "SUB-" + (1000..9999).random(),
                    planName = plan.name, durationMonths = duration, finalPriceMinor = price,
                    transferNumber = transfer.ifBlank { "—" }, note = note, status = "pending"
                )
                step = 2
            })
        2 -> StatusStep(request)
    }
}

@Composable
private fun PlansStep(selected: SubscriptionPlan, onPick: (SubscriptionPlan) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الاشتراك", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        Text("اختر الباقة والمدة المناسبة لنشاطك — تُفعَّل بعد مراجعة الإدارة", fontSize = 13.sp, color = OyoCss.mutedForeground)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft).padding(12.dp)) {
            Text("اشتراكك الحالي: باقة المحاسبي — سنوي · ينتهي 2026-12-31", fontSize = 12.5.sp, color = OyoCss.primary)
        }
        subscriptionPlans.forEach { p ->
            PlanCard(p, selected = p.code == selected.code, onPick = { onPick(p) })
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PlanCard(p: SubscriptionPlan, selected: Boolean, onPick: () -> Unit) {
    val annual = p.pricesMinor[12] ?: 0L
    Panel(Modifier.fillMaxWidth().border(2.dp, if (selected) OyoCss.primary else OyoCss.border, RoundedCornerShape(14.dp))) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p.flag != null) {
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(OyoCss.primary).padding(horizontal = 10.dp, vertical = 2.dp)) {
                    Text(p.flag, fontSize = 11.sp, color = Color.White)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, modifier = Modifier.weight(1f))
            }
            Text(annual.rials() + " / سنة", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
            Text("≈ ${dailyRials(annual)} ر.ي يومياً", fontSize = 12.sp, color = OyoCss.mutedForeground)
            p.features.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("✓", color = OyoCss.success, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(f, fontSize = 13.sp, color = OyoCss.foreground)
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) OyoCss.primary else OyoCss.primarySoft)
                .oyoTap(onClick = onPick).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text("اختر هذه الباقة", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (selected) OyoCss.primaryForeground else OyoCss.primary)
            }
        }
    }
}

@Composable
private fun OrderStep(
    plan: SubscriptionPlan, duration: Int, onDuration: (Int) -> Unit,
    transfer: String, onTransfer: (String) -> Unit, note: String, onNote: (String) -> Unit,
    onBack: () -> Unit, onSubmit: () -> Unit
) {
    val price = plan.pricesMinor[duration] ?: 0L
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(OyoCss.primarySoft).oyoTap(onClick = onBack), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.primary, Modifier.size(18.dp))
            }
            Text("طلب اشتراك", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
        Panel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("الباقة: ${plan.name} — ${duration} شهر", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Text("المدة", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3 to "3 أشهر", 6 to "6 أشهر", 12 to "سنة").forEach { (m, label) ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (duration == m) OyoCss.primary else OyoCss.primarySoft)
                            .border(1.5.dp, if (duration == m) OyoCss.primary else Color.Transparent, RoundedCornerShape(10.dp))
                            .oyoTap(onClick = { onDuration(m) }).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (duration == m) OyoCss.primaryForeground else OyoCss.primary)
                        }
                    }
                }
                Text("السعر: ${price.rials()} · ≈ ${dailyRials(price)} ر.ي يومياً", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                Field("رقم الحوالة / المرجع", transfer, onTransfer, "مثال: 889234-2026")
                Field("ملاحظة (اختياري)", note, onNote, "أي تفاصيل إضافية", multiline = true)
                Text("إثبات الدفع", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(2.dp, OyoCss.border, RoundedCornerShape(12.dp))
                    .padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
                    Text("اسحب صورة الحوالة هنا أو اضغط للرفع", fontSize = 13.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center)
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primary).oyoTap(onClick = onSubmit)
                    .padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text("إرسال الطلب", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                }
            }
        }
    }
}

@Composable
private fun StatusStep(request: SubscriptionRequest?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("حالة الاشتراك", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        Panel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (request == null) {
                    Text("لا يوجد طلب بعد", color = OyoCss.mutedForeground, fontSize = 14.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("طلب ${request.id}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                        Text(if (request.status == "pending") "معلّق المراجعة" else request.status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.warning)
                    }
                    Text("الباقة: ${request.planName} — ${request.durationMonths} شهر · ${request.finalPriceMinor.rials()}", fontSize = 13.sp, color = OyoCss.mutedForeground)
                    TimelineStep("أُرسل الطلب — باقة ${request.planName}", done = true)
                    TimelineStep("استُلم إثبات الدفع", done = true)
                    TimelineStep("بانتظار موافقة الإدارة", done = false)
                    TimelineStep("التفعيل (بعد الموافقة)", done = false)
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft).padding(10.dp)) {
                        Text("ستصلك إشعارات داخل التطبيق عند كل تحديث للحالة.", fontSize = 12.sp, color = OyoCss.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, placeholder: String, multiline: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontSize = 12.5.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = !multiline,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(OyoCss.background)
                .border(1.5.dp, OyoCss.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
            textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, fontSize = 14.sp, color = OyoCss.mutedForeground)
                inner()
            }
        )
    }
}

@Composable
private fun TimelineStep(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (done) OyoCss.success else OyoCss.primary))
        Text(label, fontSize = 13.sp, color = if (done) OyoCss.foreground else OyoCss.mutedForeground)
    }
}
