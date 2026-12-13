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

private enum class PersonalKind(val title: String) {
    INCOME("إضافة دخل"), EXPENSE("إضافة مصروف"),
    BORROW("اقتراض (دين عليّ)"), LEND("إقراض (دين لي)"),
    REPAY("سداد دين عليّ"), RECEIVE("استلام دين لي")
}

private data class PersonalEntry(val kind: PersonalKind, val amount: Long, val note: String)

@Composable
fun PersonalFinanceScreen() {
    val entries = remember { mutableStateListOf<PersonalEntry>() }
    var pendingKind by remember { mutableStateOf<PersonalKind?>(null) }

    val totalIncome = entries.filter { it.kind == PersonalKind.INCOME }.sumOf { it.amount }
    val totalExpense = entries.filter { it.kind == PersonalKind.EXPENSE }.sumOf { it.amount }
    val totalOwed = entries.filter { it.kind == PersonalKind.BORROW }.sumOf { it.amount } - entries.filter { it.kind == PersonalKind.REPAY }.sumOf { it.amount }
    val totalReceivable = entries.filter { it.kind == PersonalKind.LEND }.sumOf { it.amount } - entries.filter { it.kind == PersonalKind.RECEIVE }.sumOf { it.amount }
    val netBalance = totalIncome - totalExpense + totalOwed - totalReceivable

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

        Spacer(modifier = Modifier.height(4.dp))
        Text("عمليات سريعة", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pendingKind = PersonalKind.INCOME }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary)) { Text("إضافة دخل") }
            Button(onClick = { pendingKind = PersonalKind.EXPENSE }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D4F))) { Text("تسجيل مصروف") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pendingKind = PersonalKind.BORROW }, modifier = Modifier.weight(1f)) { Text("تسجيل دين عليّ") }
            OutlinedButton(onClick = { pendingKind = PersonalKind.LEND }, modifier = Modifier.weight(1f)) { Text("تسجيل دين لي") }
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
        var amountText by remember { mutableStateOf("") }
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingKind = null },
            title = { Text(kind.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("المبلغ (ريال)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("ملاحظة") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    if (amt > 0L) {
                        entries.add(PersonalEntry(kind, amt, noteText))
                        pendingKind = null
                    }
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
