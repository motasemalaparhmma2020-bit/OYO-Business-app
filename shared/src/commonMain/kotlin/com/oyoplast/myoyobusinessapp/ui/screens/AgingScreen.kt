package com.oyoplast.myoyobusinessapp.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.AgingBucket
import com.oyoplast.myoyobusinessapp.engine.receivableAging
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-AGING-02 (B5): ageing of customer debts, FIFO receipts, derived from documents. */
@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
internal fun AgingScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val asOf = remember { kotlin.time.Clock.System.now().toEpochMilliseconds() }
    val rows = receivableAging(repository.invoices, repository.vouchers, asOf,
        repository.accountingEngine.getJournalEntries())
    val totalCurrent = rows.sumOf { it.current }
    val total31 = rows.sumOf { it.days31 }
    val total61 = rows.sumOf { it.days61 }
    val total91 = rows.sumOf { it.days91 }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("أعمار الديون", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("السندات تُخصَّص على أقدم فاتورة أولاً", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Panel(Modifier.fillMaxWidth()) {
                Text("إجمالي الذمم", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                AgingLine("حتى 30 يوماً", totalCurrent)
                AgingLine("31 - 60 يوماً", total31)
                AgingLine("61 - 90 يوماً", total61)
                AgingLine("أكثر من 90 يوماً", total91)
                AgingLine("الإجمالي", totalCurrent + total31 + total61 + total91, bold = true)
            }
            if (rows.isEmpty()) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("لا توجد ذمم عملاء مفتوحة.", fontSize = 13.sp, color = OyoCss.mutedForeground)
                }
            }
            rows.forEach { row -> Panel(Modifier.fillMaxWidth()) { ContactAging(row) } }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun AgingLine(label: String, amount: Long, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) OyoCss.foreground else OyoCss.mutedForeground)
        Text(amount.rials(), fontSize = if (bold) 14.sp else 13.sp, fontWeight = FontWeight.Bold,
            color = if (bold) OyoCss.primaryDeep else OyoCss.foreground)
    }
}

@Composable
private fun ContactAging(row: AgingBucket) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(row.contactName.ifBlank { row.contactId }, Modifier.weight(1f), fontSize = 14.sp,
                fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Text(row.total.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
        }
        if (row.current > 0L) AgingLine("حتى 30 يوماً", row.current)
        if (row.days31 > 0L) AgingLine("31 - 60 يوماً", row.days31)
        if (row.days61 > 0L) AgingLine("61 - 90 يوماً", row.days61)
        if (row.days91 > 0L) AgingLine("أكثر من 90 يوماً", row.days91)
    }
}
