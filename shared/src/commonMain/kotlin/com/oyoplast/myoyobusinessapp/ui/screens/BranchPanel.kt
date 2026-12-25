package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.interBranchElimination
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-BRANCH-04 (B12 step 4): local branch register, transfers and the consolidated picture. */
@Composable
internal fun BranchPanel(repository: BusinessRepository) {
    var adding by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val branches = repository.branches
    val report = remember(repository.invoices.size, repository.vouchers.size, branches.size) {
        runCatching { repository.accountingEngine.financialReport() }.getOrNull()
    }
    val elimination = remember(repository.invoices.size, repository.vouchers.size) {
        runCatching { repository.accountingEngine.interBranchElimination() }.getOrNull() ?: 0L
    }
    val activity = remember(repository.invoices.size, repository.vouchers.size, branches.size) {
        branches.map { b ->
            val docs = repository.invoices.filter { it.branchId == b.id && it.status == Invoice.InvoiceStatus.COMPLETED }
            val sales = docs.filter { it.type == Invoice.InvoiceType.SALE }.fold(0L) { s, i -> s + i.totalAmount }
            val purchases = docs.filter { it.type == Invoice.InvoiceType.PURCHASE }.fold(0L) { s, i -> s + i.totalAmount }
            Triple(b, sales, purchases)
        }
    }

    Panel(Modifier.fillMaxWidth()) {
        Text("الفروع", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = OyoCss.foreground)
        Text("كل مستند يُوسم بفرعه. التحويل بين الفروع يُسجَّل على حسابي التسوية 126/226 ويُلغى عند التجميع.",
            fontSize = 12.sp, color = OyoCss.mutedForeground)
        branches.forEach { b ->
            val stat = activity.firstOrNull { it.first.id == b.id }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(b.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    Text(b.id, fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
                Text("مبيعات: ${(stat?.second ?: 0L).rials()}   ·   مشتريات: ${(stat?.third ?: 0L).rials()}",
                    fontSize = 12.sp, color = OyoCss.mutedForeground)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { adding = true; message = "" }) { Text("إضافة فرع") }
            if (branches.size > 1) TextButton(onClick = { transferring = true; message = "" }) { Text("تحويل بين فرعين") }
        }
        if (message.isNotBlank()) Text(message, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error)
    }

    if (report != null) {
        Panel(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("القوائم الموحّدة", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = OyoCss.foreground)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("إجمالي الأصول", fontSize = 13.sp, color = OyoCss.foreground)
                Text(report.assets.rials(), fontSize = 13.sp, color = OyoCss.foreground)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("إجمالي الالتزامات", fontSize = 13.sp, color = OyoCss.foreground)
                Text(report.liabilities.rials(), fontSize = 13.sp, color = OyoCss.foreground)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("إلغاء التسوية بين الفروع", fontSize = 13.sp, color = OyoCss.mutedForeground)
                Text("- " + elimination.rials(), fontSize = 13.sp, color = OyoCss.mutedForeground)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("أصول المجموعة بعد الإلغاء", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Text((report.assets - elimination).rials(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("التزامات المجموعة بعد الإلغاء", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Text((report.liabilities - elimination).rials(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("صافي الربح", fontSize = 13.sp, color = OyoCss.foreground)
                Text(report.netProfit.rials(), fontSize = 13.sp, color = OyoCss.foreground)
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text("إضافة فرع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("اسم الفرع") })
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    message = if (repository.addBranch(name)) "تمت إضافة الفرع." else "رفض: الاسم فارغ أو مكرر."
                    adding = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("إلغاء") } })
    }

    if (transferring) {
        var from by remember { mutableStateOf(branches.first().id) }
        var to by remember { mutableStateOf(branches.getOrElse(1) { branches.first() }.id) }
        var amount by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { transferring = false }, title = { Text("تحويل بين فرعين") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("من الفرع", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        branches.forEach { b ->
                            OyoChip(b.name, from == b.id) { from = b.id }
                        }
                    }
                    Text("إلى الفرع", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        branches.forEach { b -> OyoChip(b.name, to == b.id) { to = b.id } }
                    }
                    OutlinedTextField(amount, { amount = it.take(14) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("المبلغ (ريال)") })
                    OutlinedTextField(note, { note = it.take(120) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("ملاحظة") })
                }
            },
            confirmButton = {
                TextButton(enabled = amount.isNotBlank(), onClick = {
                    val value = parsePersonalMoney(amount)?.times(10L) ?: 0L
                    val ok = repository.transferBetweenBranches(from, to, value, note)
                    message = if (ok) "تم تسجيل التحويل بين الفرعين." else "رفض: نفس الفرع أو مبلغ غير صالح."
                    transferring = false
                }) { Text("تحويل") }
            },
            dismissButton = { TextButton(onClick = { transferring = false }) { Text("إلغاء") } })
    }
}
