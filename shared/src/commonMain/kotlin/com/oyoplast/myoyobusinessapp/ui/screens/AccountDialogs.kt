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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

/** حوار إضافة قيد سريع على حساب: مبلغ + ملاحظات + عملة + عليكم/لكم، ويُرحَّل فعليًا في الدفتر. */
@Composable
internal fun AddEntryDialog(
    title: String,
    accountCode: String,
    repository: BusinessRepository,
    onDismiss: () -> Unit,
    initialAmount: String = "",
    initialNote: String = "",
) {
    var amountText by remember { mutableStateOf(initialAmount) }
    var note by remember { mutableStateOf(initialNote) }
    var currency by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf("") }
    // OYO-CUR-01: 0 = YER (book currency), 1 = USD, 2 = SAR.
    val entryCurrency = listOf("YER", "USD", "SAR")[currency]
    val amount = amountText.toLongOrNull() ?: 0L
    val timestamp = remember { Clock.System.now().toEpochMilliseconds() }
    val date = remember { personalDate(timestamp) }
    val books = LocalDeviceBooks.current
    val limits = parseAccountLimits(books?.setting("accounts.limits").orEmpty())[accountCode]
    val debitLimit = limits?.first?.toLongOrNull() ?: 0L
    val creditLimit = limits?.second?.toLongOrNull() ?: 0L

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
            if (error.isNotBlank()) Text(error, fontSize = 12.sp, color = OyoCss.destructive)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    if (amount <= 0L) { error = "أدخل مبلغًا صحيحًا"; return@Button }
                    if (creditLimit > 0L && amount > creditLimit) {
                        error = "تجاوز سقف الدائن المسموح ($creditLimit)"; return@Button
                    }
                    if (repository.postManualEntry(timestamp, note.ifBlank { "قيد يدوي" },
                            AccountingEngine.ACC_EXPENSES, accountCode, amount, entryCurrency)) onDismiss()
                    else error = "تعذر الترحيل"
                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoCss.destructive)) {
                    Text("عليكم ▼", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Button(onClick = {
                    if (amount <= 0L) { error = "أدخل مبلغًا صحيحًا"; return@Button }
                    if (debitLimit > 0L && amount > debitLimit) {
                        error = "تجاوز سقف المدين المسموح ($debitLimit)"; return@Button
                    }
                    if (repository.postManualEntry(timestamp, note.ifBlank { "قيد يدوي" },
                            accountCode, AccountingEngine.ACC_SALES, amount, entryCurrency)) onDismiss()
                    else error = "تعذر الترحيل"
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
    onPdf: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    currency: String = "YER",
    originalAmount: Long = 0L,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Text("المبلغ: " + amount.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = if (amount >= 0) OyoCss.success else OyoCss.destructive)
            if (currency != "YER" && originalAmount > 0L)
                Text("الأصل: $originalAmount $currency (سُجّل بالدفتر بسعر اليوم)", fontSize = 12.sp, color = OyoCss.mutedForeground)
            Text("التاريخ: " + personalDate(timestamp), fontSize = 13.sp, color = OyoCss.mutedForeground)
            Text(description.ifBlank { "قيد" }, fontSize = 13.sp, color = OyoCss.foreground)
            if (onPdf != null) Button(onClick = onPdf, modifier = Modifier.fillMaxWidth()) { Text("PDF قيود يومية") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("موافقة") }
                TextButton(onClick = { onEdit?.invoke() ?: onDismiss() }, modifier = Modifier.weight(1f)) { Text("تعديل") }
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
    val books = LocalDeviceBooks.current
    var error by remember { mutableStateOf("") }
    val fromLimit = parseAccountLimits(books?.setting("accounts.limits").orEmpty())[fromCode]
    val fromCreditLimit = fromLimit?.second?.toLongOrNull() ?: 0L
    val toLimit = parseAccountLimits(books?.setting("accounts.limits").orEmpty())[toCode]
    val toDebitLimit = toLimit?.first?.toLongOrNull() ?: 0L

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
            if (error.isNotBlank()) Text(error, fontSize = 12.sp, color = OyoCss.destructive)
            Button(onClick = {
                error = ""
                if (amount <= 0L || toCode.isBlank()) { error = "اختر الحساب وأدخل مبلغًا صحيحًا"; return@Button }
                if (fromCreditLimit > 0L && amount > fromCreditLimit) {
                    error = "تجاوز سقف الدائن للحساب المُحوِّل ($fromCreditLimit)"; return@Button
                }
                if (toDebitLimit > 0L && amount > toDebitLimit) {
                    error = "تجاوز سقف المدين للحساب المستقبل ($toDebitLimit)"; return@Button
                }
                if (repository.postManualEntry(Clock.System.now().toEpochMilliseconds(),
                        note.ifBlank { "تحويل من $fromName إلى $toName" }, toCode, fromCode, amount)) onBack()
                else error = "تعذر الترحيل"
            }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("حفظ", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Box(Modifier.height(24.dp))
        }
    }
}

/** شاشة سداد مبلغ: تبويب حساب الصندوق/الصندوق + الاسم + المبلغ + خصم + ملاحظات + عليكم/لكم. */
@Composable
internal fun PaymentScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amount = amountText.toLongOrNull() ?: 0L
    val discount = discountText.toLongOrNull() ?: 0L
    val timestamp = remember { Clock.System.now().toEpochMilliseconds() }
    val date = remember { personalDate(timestamp) }
    val fundAccount = if (tab == 0) AccountingEngine.ACC_CASH else AccountingEngine.ACC_BANK
    val books = LocalDeviceBooks.current
    var error by remember { mutableStateOf("") }
    val limits = parseAccountLimits(books?.setting("accounts.limits").orEmpty())[fundAccount]
    val debitLimit = limits?.first?.toLongOrNull() ?: 0L
    val creditLimit = limits?.second?.toLongOrNull() ?: 0L

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Text("سداد مبلغ", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("حساب الصندوق", fontSize = 13.sp) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("الصندوق", fontSize = 13.sp) })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("الإسم") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(amountText, { value -> amountText = value.filter { it.isDigit() } },
                label = { Text("المبلغ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(discountText, { value -> discountText = value.filter { it.isDigit() } },
                label = { Text("خصم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
            Text("التاريخ: $date", fontSize = 12.sp, color = OyoCss.mutedForeground)
            val net = (amount - discount).coerceAtLeast(0L).let { if (it > 0L) it else amount }
            val desc = listOf("سداد", name, note).filter { it.isNotBlank() }.joinToString(" - ")
            if (error.isNotBlank()) Text(error, fontSize = 12.sp, color = OyoCss.destructive)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    error = ""
                    if (net <= 0L) { error = "أدخل مبلغًا صحيحًا"; return@Button }
                    if (creditLimit > 0L && net > creditLimit) {
                        error = "تجاوز سقف الدائن المسموح ($creditLimit)"; return@Button
                    }
                    if (repository.postManualEntry(timestamp, desc.ifBlank { "سداد" },
                            AccountingEngine.ACC_EXPENSES, fundAccount, net)) onBack() else error = "تعذر الترحيل"
                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoCss.destructive)) {
                    Text("عليكم ▼", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Button(onClick = {
                    error = ""
                    if (net <= 0L) { error = "أدخل مبلغًا صحيحًا"; return@Button }
                    if (debitLimit > 0L && net > debitLimit) {
                        error = "تجاوز سقف المدين المسموح ($debitLimit)"; return@Button
                    }
                    if (repository.postManualEntry(timestamp, desc.ifBlank { "سداد" },
                            fundAccount, AccountingEngine.ACC_SALES, net)) onBack() else error = "تعذر الترحيل"
                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = OyoCss.success)) {
                    Text("لكم ▲", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.height(24.dp))
        }
    }
}

internal fun parseAccountLimits(raw: String): Map<String, Pair<String, String>> {
    val out = HashMap<String, Pair<String, String>>()
    raw.split(';').forEach { part ->
        val pieces = part.split('|')
        if (pieces.size == 3) out[pieces[0]] = pieces[1] to pieces[2]
    }
    return out
}

/** شاشة سقف الحسابات: جدول (الحساب | سقف مدين | سقف دائن) قابل للتعديل والحفظ. */
@Composable
internal fun AccountLimitsScreen(group: AccountGroup, repository: BusinessRepository, onBack: () -> Unit) {
    val books = LocalDeviceBooks.current
    val accounts = remember(group.key, repository) {
        AccountGroups.rows(repository, group).filter { it.contact == null }
    }
    var values by remember {
        mutableStateOf(parseAccountLimits(books?.setting("accounts.limits").orEmpty()))
    }
    var saved by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Text("سقف الحسابات", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("الحساب", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.mutedForeground,
                modifier = Modifier.weight(1f))
            Text("سقف مدين", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.mutedForeground,
                modifier = Modifier.width(96.dp))
            Text("سقف دائن", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.mutedForeground,
                modifier = Modifier.width(96.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            accounts.forEach { row ->
                val pair = values[row.code]
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(row.name, fontSize = 13.sp, color = OyoCss.foreground,
                            modifier = Modifier.weight(1f), maxLines = 2)
                        OutlinedTextField(pair?.first.orEmpty(), { value ->
                            values = values + (row.code to (value.filter { it.isDigit() } to (pair?.second.orEmpty())))
                            saved = false
                        }, modifier = Modifier.width(96.dp), singleLine = true)
                        OutlinedTextField(pair?.second.orEmpty(), { value ->
                            values = values + (row.code to ((pair?.first.orEmpty()) to value.filter { it.isDigit() }))
                            saved = false
                        }, modifier = Modifier.width(96.dp), singleLine = true)
                    }
                }
            }
            if (accounts.isEmpty()) Text("لا توجد حسابات في هذه المجموعة.", fontSize = 13.sp,
                color = OyoCss.mutedForeground, modifier = Modifier.padding(12.dp))
            Button(onClick = {
                val raw = values.entries.joinToString(";") { (code, pair) -> "$code|${pair.first}|${pair.second}" }
                books?.saveSetting("accounts.limits", raw)
                saved = true
            }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (saved) "تم الحفظ ✓" else "حفظ", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.height(24.dp))
        }
    }
}
