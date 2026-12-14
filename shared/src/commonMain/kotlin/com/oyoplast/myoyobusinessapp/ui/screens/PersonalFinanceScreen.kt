package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

import com.oyoplast.myoyobusinessapp.data.PersonalRepository
import com.oyoplast.myoyobusinessapp.data.PersonalKind

@Composable
fun PersonalFinanceScreen(repository: PersonalRepository) {
    val entries = repository.entries
    var pendingKind by remember { mutableStateOf<PersonalKind?>(null) }
    var error by remember { mutableStateOf(false) }
    val totals = repository.totals
    val totalExpense = totals.expense
    val totalOwed = totals.owed
    val totalReceivable = totals.receivable
    val netBalance = totals.cash

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("الحساب الشخصي والعائلي", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("الرصيد النقدي", "$netBalance ر.ي", OyoPrimary, Modifier.weight(1f))
            MetricCard("المصروفات", "$totalExpense ر.ي", Color(0xFFFF4D4F), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("ديون عليّ", "$totalOwed ر.ي", Color(0xFFFA8C16), Modifier.weight(1f))
            MetricCard("ديون لي", "$totalReceivable ر.ي", Color(0xFF52C41A), Modifier.weight(1f))
        }

        if (!repository.durable) Text("وضع معاينة: البيانات غير محفوظة بعد الإغلاق.")
        Spacer(modifier = Modifier.height(4.dp))
        Text("عمليات سريعة", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { error = false; pendingKind = PersonalKind.INCOME }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary)) { Text("إضافة دخل") }
            Button(onClick = { error = false; pendingKind = PersonalKind.EXPENSE }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D4F))) { Text("تسجيل مصروف") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { error = false; pendingKind = PersonalKind.BORROW }, modifier = Modifier.weight(1f)) { Text("تسجيل دين عليّ") }
            OutlinedButton(onClick = { error = false; pendingKind = PersonalKind.LEND }, modifier = Modifier.weight(1f)) { Text("تسجيل دين لي") }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { error = false; pendingKind = PersonalKind.REPAY }, modifier = Modifier.weight(1f)) { Text("سداد دين") }
            OutlinedButton(onClick = { error = false; pendingKind = PersonalKind.RECEIVE }, modifier = Modifier.weight(1f)) { Text("تحصيل دين") }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("سجل الحركات الشخصية", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entries.isEmpty()) {
                    item { Text("لا توجد حركات شخصية مسجلة بعد.", color = Color(0xFF6B7280)) }
                } else {
                    items(entries.asReversed()) { entry ->
                        Row(modifier = Modifier.fillMaxWidth().background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp)).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(entry.kind.title, fontWeight = FontWeight.Bold)
                                if (entry.note.isNotBlank()) Text(entry.note, fontSize = 12.sp, color = Color(0xFF6B7280))
                            }
                            Text("${entry.amount} ر.ي", fontWeight = FontWeight.Bold, color = OyoPrimary)
                        }
                    }
                }
            }
        }
    }

    pendingKind?.let { kind ->
        var amountText by remember(kind) { mutableStateOf("") }
        val requestId = remember(kind) {
            val max = entries.mapNotNull { it.id.toLongOrNull() }.maxOrNull() ?: 9999L
            if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        }
        val amount = amountText.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("").toLongOrNull()
        var noteText by remember(kind) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingKind = null },
            title = { Text(kind.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it.take(19); error = false }, label = { Text("المبلغ (ريال)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = noteText, onValueChange = { noteText = it.take(240); error = false }, label = { Text("ملاحظة") }, modifier = Modifier.fillMaxWidth())
                    if (error) Text("رفض الحفظ: تحقق من الرصيد والدين أو التخزين.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(enabled = amount != null && amount > 0L && requestId.isNotBlank(), onClick = {
                    if (amount != null && repository.post(requestId, kind, amount, noteText)) {
                        pendingKind = null; error = false
                    } else error = true
                }) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingKind = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
fun MetricCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, fontSize = 13.sp, color = Color(0xFF6B7280))
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
