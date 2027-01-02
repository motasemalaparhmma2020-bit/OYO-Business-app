package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessAction
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.parseFxDecimal
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlin.time.Clock

/** Manual double-entry journal: debit one account and credit another with the same amount. */
@Composable
internal fun ManualJournalScreen(repository: BusinessRepository, onClose: () -> Unit) {
    val accounts = remember(repository.accountingEngine) { repository.accountingEngine.getAccounts() }
    var description by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var debitAccount by remember { mutableStateOf("") }
    var creditAccount by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val amount = parseFxDecimal(amountText, 0)
    val debit = accounts.firstOrNull { it.id == debitAccount }
    val credit = accounts.firstOrNull { it.id == creditAccount }
    val canPost = repository.hasDurableStore && repository.canPerform(BusinessAction.FUNDS) &&
        description.isNotBlank() && amount != null && amount > 0L && debit != null && credit != null && debitAccount != creditAccount

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onClose), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Text("قيد يومي", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("القيد المزدوج: يُسجَّل المبلغ مدينًا على حساب ودائنًا على الحساب المقابل بنفس القيمة.",
                fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            OutlinedTextField(description, { description = it.take(120); error = "" }, Modifier.fillMaxWidth(),
                label = { Text("البيان") }, singleLine = true)
            OutlinedTextField(amountText, { amountText = it.take(18); error = "" }, Modifier.fillMaxWidth(),
                label = { Text("المبلغ (ريال)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            AccountPickerField("الحساب المدين", debit?.let { "${it.id} — ${it.name}" } ?: "اختر الحساب",
                debit != null) { picker = "debit" }
            AccountPickerField("الحساب الدائن", credit?.let { "${it.id} — ${it.name}" } ?: "اختر الحساب",
                credit != null) { picker = "credit" }
            BigButton(onClick = {
                error = ""
                val value = amount
                if (value == null || value <= 0L) { error = "أدخل مبلغًا صحيحًا أكبر من صفر."; return@BigButton }
                if (debit == null || credit == null) { error = "اختر الحساب المدين والدائن."; return@BigButton }
                if (debitAccount == creditAccount) { error = "لا يمكن أن يكون الحسابان متطابقين."; return@BigButton }
                if (repository.postManualEntry(Clock.System.now().toEpochMilliseconds(), description, debitAccount, creditAccount, value)) {
                    message = "تم ترحيل القيد بنجاح: ${value.rials()} — ${debit.name} / ${credit.name}"
                    description = ""; amountText = ""; debitAccount = ""; creditAccount = ""
                } else {
                    error = if (!repository.canPerform(BusinessAction.FUNDS)) "ليست لديك صلاحية القيد المحاسبي."
                        else "تعذر ترحيل القيد. تحقق من البيانات أو من قفل الفترة."
                }
            }, enabled = canPost) { Text("ترحيل القيد", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (message.isNotBlank()) Text(message, color = OyoCss.success, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (picker.isNotBlank()) {
        val title = if (picker == "debit") "الحساب المدين" else "الحساب الدائن"
        OyoSheet(onDismiss = { picker = "" }, title = title) {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                SheetOptions(accounts.map { it.id to "${it.id} — ${it.name}" }, if (picker == "debit") debitAccount else creditAccount) { chosen ->
                    if (picker == "debit") debitAccount = chosen else creditAccount = chosen
                    picker = ""
                }
            }
        }
    }
}

@Composable
private fun AccountPickerField(label: String, value: String, selected: Boolean, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().clip(OyoRadius.cardShape).background(OyoCss.card)
                .border(1.2.dp, OyoCss.border, OyoRadius.cardShape)
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value, Modifier.weight(1f), fontSize = 14.5.sp, maxLines = 1,
                color = if (selected) OyoCss.foreground else OyoCss.mutedForeground,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Glyph("chevronDown", OyoCss.mutedForeground, Modifier.size(18.dp))
        }
    }
}
