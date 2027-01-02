@file:OptIn(kotlin.time.ExperimentalTime::class)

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
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Cheque
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

private fun bankMoney(text: String): Long? = parsePersonalMoney(text)?.let { it * 10L }

/** OYO-BANK-01 (B11): cheques in and out, and the bank statement reconciled to the books. */
@Composable
internal fun BankScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    var creating by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf<Cheque?>(null) }
    var statement by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val bank = FundsAccount.BANK
    val statementValue = bankMoney(statement)
    val check = statementValue?.let { runCatching { repository.reconcileBank(bank.accountId, it) }.getOrNull() }
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text("التسوية البنكية", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("الشيكات لا تتحرك إلا عند تحصيلها", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
            TextButton(onClick = { creating = true }) { Text("شيك جديد") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (message.isNotBlank()) Panel(Modifier.fillMaxWidth()) { Text(message, fontSize = 13.sp, color = OyoCss.foreground) }
            Panel(Modifier.fillMaxWidth()) {
                Text("مطابقة كشف البنك", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("رصيد الدفاتر: " + repository.fundsBalance(bank).rials(), fontSize = 13.sp, color = OyoCss.foreground)
                OutlinedTextField(statement, { statement = it.take(15) }, label = { Text("رصيد كشف البنك") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                if (check != null) {
                    Text("الفرق: " + check.difference.rials(), fontSize = 13.sp, color = OyoCss.foreground)
                    Text("شيكات صادرة معلقة: " + check.pendingOutgoing.rials() +
                        " · واردة معلقة: " + check.pendingIncoming.rials(), fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    Text(if (check.balanced) "التسوية مطابقة ✓" else "غير مطابقة: راجع الشيكات أو الحركات غير المسجلة",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = if (check.balanced) OyoCss.primaryDeep else OyoCss.destructive)
                }
            }
            Panel(Modifier.fillMaxWidth()) {
                Text("سجل الشيكات", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                if (repository.cheques.isEmpty()) Text("لا شيكات مسجلة.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                repository.cheques.sortedByDescending { it.timestamp }.take(30).forEach { cheque ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text((if (cheque.incoming) "وارد" else "صادر") + " · " + cheque.number + " · " +
                            cheque.amount.rials() + " · " + (cheque.contactName ?: ""), fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                        Text(if (cheque.clearedAt != null) "محصّل " + personalDate(cheque.clearedAt)
                            else if (cheque.returnedAt != null) "مرتجع: " + cheque.returnReason
                            else "معلق", fontSize = 12.sp, color = OyoCss.mutedForeground)
                        if (cheque.open) Row {
                            BigButton(onClick = {
                                message = if (repository.clearCheque(cheque.id)) "تم تحصيل الشيك " + cheque.number
                                else "تعذر التحصيل: الرصيد لا يكفي أو الطرف غير مطابق."
                            }, variant = OyoButtonVariant.Outline) { Text("تحصيل", fontSize = 13.sp) }
                            TextButton(onClick = { returning = cheque; message = "" }) {
                                Text("ارتجاع", color = OyoCss.destructive)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
    if (creating) ChequeDialog(repository) { ok, text -> message = text; if (ok) creating = false }
    returning?.let { cheque -> ReturnChequeDialog(repository, cheque) { ok, text -> message = text; if (ok) returning = null } }
}

@Composable
private fun ChequeDialog(repository: BusinessRepository, onDone: (Boolean, String) -> Unit) {
    var incoming by remember { mutableStateOf(true) }
    var number by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val contacts = repository.contacts.filter {
        it.type == if (incoming) com.oyoplast.myoyobusinessapp.model.Contact.ContactType.CUSTOMER
        else com.oyoplast.myoyobusinessapp.model.Contact.ContactType.SUPPLIER
    }
    AlertDialog(onDismissRequest = { onDone(false, "") }, title = { Text("شيك جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OyoChip("وارد", incoming) { incoming = true }
                    OyoChip("صادر", !incoming) { incoming = false }
                }
                OutlinedTextField(number, { number = it.take(40) }, label = { Text("رقم الشيك") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it.take(15) }, label = { Text("المبلغ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(if (contacts.isEmpty()) "أضف " + (if (incoming) "عميلًا" else "موردًا") + " أولًا." else "اختر الطرف:", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                contacts.take(6).forEach { contact ->
                    OyoChip(contact.name, party == contact.id) { party = contact.id }
                }
                if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 12.5.sp)
            }
        },
        confirmButton = { TextButton(onClick = {
            val value = bankMoney(amount)
            val contact = contacts.firstOrNull { it.id == party }
            if (value == null || number.isBlank() || contact == null) error = "أكمل الرقم والمبلغ والطرف."
            else {
                val record = Cheque("chq-" + number.trim() + "-" + value, incoming, contact.id, contact.name, value,
                    number.trim(), Clock.System.now().toEpochMilliseconds(), FundsAccount.BANK.accountId,
                    Clock.System.now().toEpochMilliseconds())
                if (repository.registerCheque(record)) onDone(true, "تم تسجيل الشيك " + number.trim() + " دون تحريك النقدية.")
                else error = "تعذر التسجيل: رقم مكرر أو بيانات غير صالحة."
            }
        }) { Text("تسجيل") } },
        dismissButton = { TextButton(onClick = { onDone(false, "") }) { Text("إلغاء") } })
}

@Composable
private fun ReturnChequeDialog(repository: BusinessRepository, cheque: Cheque, onDone: (Boolean, String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { onDone(false, "") }, title = { Text("ارتجاع الشيك " + cheque.number) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الشيك المرتجع لم يكن مالًا، فلا يُرحَّل أي قيد؛ يُغلق السجل فقط بسبب الارتجاع.")
                OutlinedTextField(reason, { reason = it.take(200) }, label = { Text("سبب الارتجاع") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 12.5.sp)
            }
        },
        confirmButton = { TextButton(onClick = {
            if (repository.returnCheque(cheque.id, reason)) onDone(true, "تم تسجيل ارتجاع الشيك.")
            else error = "اكتب سبب الارتجاع."
        }) { Text("تأكيد") } },
        dismissButton = { TextButton(onClick = { onDone(false, "") }) { Text("رجوع") } })
}
