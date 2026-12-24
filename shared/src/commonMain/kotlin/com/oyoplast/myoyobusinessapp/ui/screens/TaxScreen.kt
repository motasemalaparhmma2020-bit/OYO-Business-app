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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-TAX-02: shop VAT settings and the running tax position from the journal. */
@Composable
internal fun TaxScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var ratePercent by remember { mutableStateOf(repository.taxRateBp / 100L) }
    var inclusive by remember { mutableStateOf(repository.taxInclusive) }
    var message by remember { mutableStateOf("") }
    val entries = repository.accountingEngine.getJournalEntries()
    fun collected() = entries.sumOf { e ->
        e.lines.filter { it.accountId == AccountingEngine.ACC_TAX_PAYABLE }.sumOf { it.credit - it.debit }
    }
    fun input() = entries.sumOf { e ->
        e.lines.filter { it.accountId == AccountingEngine.ACC_TAX_INPUT }.sumOf { it.debit - it.credit }
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("الضريبة", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("نسبة الضريبة ووضعها المحاسبي", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Panel(Modifier.fillMaxWidth()) {
                Text("إعداد الضريبة", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("تُطبَّق على الفواتير الجديدة فقط، ولا تغيّر فاتورة سابقة.", fontSize = 11.5.sp,
                    color = OyoCss.mutedForeground)
                OutlinedTextField(ratePercent.toString(), {
                    val digits = it.filter { ch -> ch.isDigit() }.take(2)
                    ratePercent = digits.toLongOrNull() ?: 0L
                }, label = { Text("النسبة %") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !inclusive, onClick = { inclusive = false }, label = { Text("تُضاف على السعر") })
                    FilterChip(selected = inclusive, onClick = { inclusive = true }, label = { Text("الأسعار شاملة") })
                }
                TextButton(onClick = {
                    message = if (repository.setTax(ratePercent * 100L, inclusive)) "تم حفظ إعداد الضريبة."
                        else "تعذر الحفظ: النسبة يجب أن تكون بين 0 و50."
                }) { Text("حفظ") }
                if (message.isNotBlank()) Text(message, fontSize = 12.5.sp, color = OyoCss.success,
                    fontWeight = FontWeight.SemiBold)
            }
            Panel(Modifier.fillMaxWidth()) {
                Text("الموقف الضريبي التراكمي", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Row(Modifier.fillMaxWidth()) {
                    Text("ضريبة المبيعات المُحصّلة", Modifier.weight(1f), fontSize = 13.sp, color = OyoCss.mutedForeground)
                    Text(collected().rials(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("ضريبة المشتريات (مدخلات)", Modifier.weight(1f), fontSize = 13.sp, color = OyoCss.mutedForeground)
                    Text(input().rials(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("المستحق للجهة الضريبية", Modifier.weight(1f), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text((collected() - input()).rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
