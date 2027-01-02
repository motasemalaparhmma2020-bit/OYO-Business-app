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
import androidx.compose.material3.AlertDialog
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
import com.oyoplast.myoyobusinessapp.engine.ChartAccount
import com.oyoplast.myoyobusinessapp.engine.OyoChart
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-CHART-01/02: the accounting tree with rolled-up balances, and the accountant's own sub-accounts. */
@Composable
internal fun ChartOfAccountsScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val custom = repository.customAccounts
    val balances = repository.accountingEngine.getAccounts().associate { it.id to it.balance }
    val totals = OyoChart.rollup(balances, custom)
    val rows = OyoChart.ordered(custom)
    val groups = remember { OyoChart.all().filter { !it.postable } }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ChartAccount?>(null) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("دليل الحسابات", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("الشجرة المحاسبية وأرصدة الحسابات", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.primarySoft)
                .oyoTap(onClick = { adding = true; error = ""; message = "" }), contentAlignment = Alignment.Center) {
                Glyph("plus", OyoCss.primary, Modifier.size(18.dp))
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (message.isNotBlank()) Text(message, color = OyoCss.success, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            rows.forEach { (node, depth) ->
                val total = totals[node.code] ?: 0L
                val mine = node.postable && custom.any { it.code == node.code }
                Panel(Modifier.fillMaxWidth().padding(start = (depth * 14).dp)
                    .then(if (mine) Modifier.oyoTap(onClick = { renaming = node; error = ""; message = "" }) else Modifier)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (node.postable) {
                            Text(node.code, fontSize = 11.sp, color = OyoCss.mutedForeground)
                            Text(node.name, Modifier.weight(1f), fontSize = 14.sp, color = OyoCss.foreground)
                        } else {
                            Text(node.name, Modifier.weight(1f), fontSize = if (depth == 0) 15.sp else 14.sp,
                                fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                        }
                        Text(total.rials(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("المجموعات للعرض والتجميع فقط ولا تُرحّل عليها قيود؛ رصيد المجموعة = مجموع حساباتها الفرعية. اضغط على أي حساب أضفته لتعديل اسمه.",
                fontSize = 11.5.sp, color = OyoCss.mutedForeground)
            Spacer(Modifier.height(16.dp))
        }
    }

    if (adding) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var parent by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { adding = false },
            title = { Text("إضافة حساب فرعي", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(code, { code = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("رمز الحساب (3-6 أرقام)") }, singleLine = true)
                    OutlinedTextField(name, { name = it.take(60) }, label = { Text("اسم الحساب") }, singleLine = true)
                    Text("المجموعة الأب", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        groups.chunked(3).forEach { line ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                line.forEach { group ->
                                    FilterChip(selected = parent == group.code, onClick = { parent = group.code },
                                        label = { Text(group.name, fontSize = 11.sp, maxLines = 1) })
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val group = groups.firstOrNull { it.code == parent }
                    when {
                        group == null -> error = "اختر المجموعة الأب أولاً."
                        !OyoChart.validCustom(custom, code, name, group.type, parent) ->
                            error = "رمز الحساب مستخدم أو غير صالح (3-6 أرقام) أو الاسم فارغ."
                        repository.addAccount(code, name, group.type, parent) -> {
                            message = "تمت إضافة الحساب " + code.trim() + " — " + name.trim()
                            adding = false
                        }
                        else -> error = "تعذرت الإضافة: صلاحيتك لا تسمح بتعديل الدليل."
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("إلغاء") } })
    }

    renaming?.let { account ->
        var name by remember(account.code) { mutableStateOf(account.name) }
        AlertDialog(onDismissRequest = { renaming = null },
            title = { Text("تعديل اسم الحساب " + account.code, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("اسم الحساب") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (repository.renameAccount(account.code, name)) {
                        message = "تم تعديل اسم الحساب " + account.code
                        renaming = null
                    } else error = "تعذر التعديل: الاسم فارغ أو لا تملك الصلاحية."
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (repository.removeAccount(account.code)) {
                        message = "تم حذف الحساب " + account.code
                        renaming = null
                    } else error = "لا يمكن حذف حساب له حركات — يمكن تعديل اسمه فقط."
                }) { Text("حذف الحساب") }
            })
    }
}
