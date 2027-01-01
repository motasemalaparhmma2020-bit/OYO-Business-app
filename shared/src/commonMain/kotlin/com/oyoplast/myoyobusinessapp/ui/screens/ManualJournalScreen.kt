package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessAction
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.parseFxDecimal
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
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
        OyoFormHeader("قيد يومي", onClose)
        Panel(Modifier.fillMaxWidth()) {
            Text("القيد المزدوج: يُسجَّل المبلغ مدينًا على حساب ودائنًا على الحساب المقابل بنفس القيمة.",
                fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            OyoFormField("البيان", description, { description = it.take(120); error = "" })
            OyoFormField("المبلغ (ريال)", amountText, { amountText = it.take(18); error = "" }, decimal = true)
            OyoPickerField("الحساب المدين", debit?.let { "${it.id} — ${it.name}" } ?: "اختر الحساب",
                debit != null) { picker = "debit" }
            OyoPickerField("الحساب الدائن", credit?.let { "${it.id} — ${it.name}" } ?: "اختر الحساب",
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
        OyoPickerSheet(title, accounts.map { it.id to "${it.id} — ${it.name}" },
            if (picker == "debit") debitAccount else creditAccount, onDismiss = { picker = "" }) { chosen ->
            if (picker == "debit") debitAccount = chosen else creditAccount = chosen
            picker = ""
        }
    }
}
