package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoGradientBrush
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import com.oyoplast.myoyobusinessapp.ui.theme.OyoType

// ---------------------------------------------------------------------------
// Quick operations — port of src/routes/quick.tsx
// ---------------------------------------------------------------------------

private data class QuickActionRow(val label: String, val icon: String, val target: Int?)

private val QuickActionsList = listOf(
    QuickActionRow("بيع سريع", "calculator", 1),
    QuickActionRow("فاتورة بيع", "receipt", 19),
    QuickActionRow("مرتجع بيع", "transfer", null),
    QuickActionRow("فاتورة شراء", "box", 20),
    QuickActionRow("قبض دين", "coins", null),
    QuickActionRow("صرف نقدي", "wallet", null),
    QuickActionRow("تحويل مخزني", "transfer", null),
    QuickActionRow("جرد سريع", "list", null),
    QuickActionRow("إضافة عميل", "person", 4),
    QuickActionRow("طباعة فاتورة", "receipt", null),
)

@Composable
internal fun QuickOperationsScreen(repository: BusinessRepository, onOpen: (Int) -> Unit) {
    val invoicesToday = remember(repository.invoices) {
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        repository.invoices.count { invoice ->
            invoice.type == com.oyoplast.myoyobusinessapp.model.Invoice.InvoiceType.SALE &&
                com.oyoplast.myoyobusinessapp.data.personalDate(invoice.timestamp) ==
                com.oyoplast.myoyobusinessapp.data.personalDate(now)
        }
    }
    Column(Modifier.fillMaxSize().background(OyoCss.background).verticalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text("العمليات السريعة", fontSize = OyoType.screenTitle, fontWeight = FontWeight.Bold,
                color = OyoCss.foreground)
            Text("ابدأ عملية جديدة خلال ثوانٍ", fontSize = 13.sp, color = OyoCss.mutedForeground)
        }

        Row(Modifier.fillMaxWidth().clip(OyoRadius.cardShape).background(OyoGradientBrush)
            .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Glyph("store", Color.White, Modifier.size(20.dp))
                Text("فواتير اليوم", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                Text(invoicesToday.toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Glyph("calendar", Color.White, Modifier.size(20.dp))
                Text("عمليات معلقة", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                Text("0", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Glyph("cloud", Color.White, Modifier.size(20.dp))
                Text("المزامنة", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                Text("غير مفعّلة بعد", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // Reference: grid-cols-2 gap-3 ActionTile items.
        QuickActionsList.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { action ->
                    ActionTile(action.icon, action.label, onClick = {
                        if (action.target != null) onOpen(action.target)
                    }, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) Column(Modifier.weight(1f)) {}
            }
        }

        Heading("آخر اختصاراتك")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickActionsList.filter { it.label in listOf("بيع سريع", "قبض دين", "فاتورة شراء") }
                .forEach { action ->
                    ActionTile(action.icon, action.label, onClick = {
                        if (action.target != null) onOpen(action.target)
                    }, small = true, modifier = Modifier.weight(1f))
                }
        }
    }
}

// ---------------------------------------------------------------------------
// Sections directory — port of src/routes/sections.tsx
// ---------------------------------------------------------------------------

private data class SectionRow(val label: String, val hint: String, val icon: String, val target: Int?)

private val SectionsList = listOf(
    SectionRow("لوحة التحكم", "نظرة عامة على أداء اليوم", "chart", 0),
    SectionRow("الكاشير (POS)", "بيع سريع وإصدار الفواتير", "calculator", 1),
    SectionRow("المبيعات", "الفواتير وآخر العمليات", "receipt", 9),
    SectionRow("المنتجات", "الأصناف والأسعار", "box", 2),
    SectionRow("المخزون", "الكميات والجرد", "boxes", 2),
    SectionRow("المشتريات", "أوامر الشراء والموردون", "cart", 20),
    SectionRow("العملاء", "الحسابات والديون", "people", 4),
    SectionRow("المحاسبة", "الصناديق والقيود", "coins", 8),
    SectionRow("الفروع", "إدارة الفروع", "store", null),
    SectionRow("الموظفين", "الموظفون والصلاحيات", "people", null),
    SectionRow("وكيل AI المحلي", "مساعد ذكي للأعمال", "grid", 18),
    SectionRow("الإعدادات", "إعدادات النظام", "gear", null),
)

@Composable
internal fun SectionsScreen(onOpen: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().background(OyoCss.background).verticalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text("أقسام النظام", fontSize = OyoType.screenTitle, fontWeight = FontWeight.Bold,
                color = OyoCss.foreground)
            Text("الوصول السريع إلى جميع أقسام النظام", fontSize = 13.sp, color = OyoCss.mutedForeground)
        }
        SectionsList.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { section -> SectionCard(section, onOpen, Modifier.weight(1f)) }
                if (pair.size == 1) Column(Modifier.weight(1f)) {}
            }
        }
    }
}

@Composable
private fun SectionCard(section: SectionRow, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier = modifier, onClick = { if (section.target != null) onOpen(section.target) }) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(OyoRadius.md)).background(OyoCss.primarySoft),
            contentAlignment = Alignment.Center) {
            Glyph(section.icon, OyoCss.primary, Modifier.size(22.dp))
        }
        Text(section.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(section.hint, fontSize = 11.sp, color = OyoCss.mutedForeground,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
