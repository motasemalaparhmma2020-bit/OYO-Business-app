package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.window.Dialog
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.Account
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

/** حوار إضافة قيد سريع على حساب: مبلغ + ملاحظات + عملة + عليكم/لكم، ويُرحَّل فعليًا في الدفتر. */
@Composable
internal fun AddEntryDialog(
    title: String,
    accountCode: String,
    repository: BusinessRepository,
    onDismiss: () -> Unit,
) {
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(0) }
    val amount = amountText.toLongOrNull() ?: 0L
    val timestamp = remember { Clock.System.now().toEpochMilliseconds() }
    val date = remember { personalDate(timestamp) }

    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            OutlinedTextField(amountText, { value -> amountText = value.filter { it.isDigit() } },
                label = { Text("المبلغ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("ريال", "دولار", "سعودي").forEachIndexed { index, label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = currency == index, onClick = { currency = index })
                        Text(label, fontSize = 12.sp, color = OyoCss.foreground)
                    }
                }
            }
            Text("التاريخ: $date", fontSize = 12.sp, color = OyoCss.mutedForeground)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    if (amount > 0L) repository.postManualEntry(timestamp, note.ifBlank { "قيد يدوي" },
                        AccountingEngine.ACC_EXPENSES, accountCode, amount)
                    if (amount > 0L) onDismiss()
                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoCss.destructive)) {
                    Text("عليكم ▼", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Button(onClick = {
                    if (amount > 0L) repository.postManualEntry(timestamp, note.ifBlank { "قيد يدوي" },
                        accountCode, AccountingEngine.ACC_SALES, amount)
                    if (amount > 0L) onDismiss()
                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoCss.success)) {
                    Text("لكم ▲", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** حوار تفاصيل القيد: المبلغ، التاريخ، التفاصيل، أزرار موافقة/تعديل. */
@Composable
internal fun EntryDetailsDialog(
    title: String,
    amount: Long,
    timestamp: Long,
    description: String,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Text("المبلغ: " + amount.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = if (amount >= 0) OyoCss.success else OyoCss.destructive)
            Text("التاريخ: " + personalDate(timestamp), fontSize = 13.sp, color = OyoCss.mutedForeground)
            Text(description.ifBlank { "قيد" }, fontSize = 13.sp, color = OyoCss.foreground)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("موافقة") }
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("تعديل") }
            }
        }
    }
}

/** شاشة تحويل بين حسابين: من (محدد) → إلى (اختيار) + مبلغ + ملاحظات. */
@Composable
internal fun TransferScreen(
    fromCode: String,
    fromName: String,
    repository: BusinessRepository,
    onBack: () -> Unit,
) {
    var toCode by remember { mutableStateOf("") }
    var toName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amount = amountText.toLongOrNull() ?: 0L
    val targets = remember(fromCode) {
        repository.accountingEngine.getAccounts().filter { it.id != fromCode && it.type == Account.AccountType.ASSET }
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Text("تحويل من حساب إلى حساب", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(fromName, {}, label = { Text("من حساب") }, singleLine = true,
                enabled = false, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(if (toName.isBlank()) "" else toName, {}, label = { Text("إلى حساب (اختر من القائمة)") },
                singleLine = true, enabled = false, modifier = Modifier.fillMaxWidth())
            targets.forEach { account ->
                val selected = toCode == account.id
                Panel(Modifier.fillMaxWidth().oyoTap(onClick = { toCode = account.id; toName = account.name })) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Glyph("check", if (selected) OyoCss.primary else OyoCss.mutedForeground, Modifier.size(18.dp))
                        Text(account.name, fontSize = 14.sp, color = OyoCss.foreground, modifier = Modifier.weight(1f))
                        Text(account.balance.rials(), fontSize = 12.sp, color = OyoCss.mutedForeground)
                    }
                }
            }
            OutlinedTextField(amountText, { value -> amountText = value.filter { it.isDigit() } },
                label = { Text("المبلغ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (amount > 0L && toCode.isNotBlank()) {
                    val ok = repository.postManualEntry(Clock.System.now().toEpochMilliseconds(),
                        note.ifBlank { "تحويل من $fromName إلى $toName" }, toCode, fromCode, amount)
                    if (ok) onBack()
                }
            }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("حفظ", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Box(Modifier.height(24.dp))
        }
    }
}
