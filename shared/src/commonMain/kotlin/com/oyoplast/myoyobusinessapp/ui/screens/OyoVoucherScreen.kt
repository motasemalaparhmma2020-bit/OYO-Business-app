@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

/** OYO-UI-02: سند قبض/صرف بالتصميم الموحّد: نموذج ← مراجعة ← تأكيد. لا يُرحَّل شيء قبل المراجعة. */
@Composable
internal fun OyoVoucherScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var kind by remember { mutableStateOf(0) }            // 0 قبض، 1 صرف
    val receipt = kind == 0
    var partyId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var funds by remember { mutableStateOf(BusinessRepository.FundsAccount.CASH) }
    var review by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val parties = repository.contacts.filter {
        it.type == if (receipt) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
    }
    val party = parties.firstOrNull { it.id == partyId }
    val amount = (parsePersonalMoney(amountText) ?: 0L) * 10L
    val ready = party != null && amount > 0L

    Column(Modifier.fillMaxSize().background(OyoCss.background).verticalScroll(rememberScrollState())) {
        OyoTopBar(if (receipt) "سند قبض" else "سند صرف", onBack)
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OyoSegmented(listOf("قبض", "صرف"), kind) { kind = it; partyId = null; review = false; message = "" }
            if (review && party != null) {
                OyoKpiCard((amount / 10L).rials(), if (receipt) "المبلغ المقبوض" else "المبلغ المصروف")
                Panel(Modifier.fillMaxWidth()) {
                    OyoRow("الطرف", party.name)
                    OyoRow("الصندوق", funds.title)
                    OyoRow("البيان", note.ifBlank { if (receipt) "سند قبض" else "سند صرف" })
                }
                OyoPrimaryButton("تأكيد السند") {
                    val clock = Clock.System.now().toEpochMilliseconds()
                    val id = "V-" + (repository.vouchers.size + 1000)
                    val voucher = Voucher(id, if (receipt) Voucher.VoucherType.RECEIPT else Voucher.VoucherType.PAYMENT,
                        party.id, party.name, amount, clock, note.trim().ifEmpty { if (receipt) "سند قبض" else "سند صرف" })
                    val ok = repository.addVoucher(voucher, funds)
                    message = if (ok) "تم حفظ السند $id بمبلغ ${(amount / 10L).rials()} — رصيد ${party.name} الآن ${(party.balance / 10L).rials()}"
                    else "تعذر الحفظ: تحقق من المبلغ أو من رصيد الصندوق."
                    if (ok) { review = false; amountText = ""; note = ""; partyId = null }
                }
            } else {
                OyoField("المبلغ (ريال)", amountText, { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } }, numeric = true, hint = "0")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (receipt) "من العميل" else "إلى المورد", fontSize = 13.sp, color = OyoCss.mutedForeground)
                    if (parties.isEmpty()) Text("لا يوجد " + (if (receipt) "عملاء" else "موردون") + " — أضفهم من «العملاء والموردون».",
                        fontSize = 13.sp, color = OyoCss.foreground)
                    parties.forEach { c ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.card)
                            .clickable { partyId = c.id }.padding(12.dp)) {
                            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(c.name, fontSize = 14.sp, fontWeight = if (partyId == c.id) FontWeight.Bold else FontWeight.Normal, color = OyoCss.foreground)
                                Text((c.balance / 10L).rials(), fontSize = 13.sp, color = if (partyId == c.id) OyoCss.primary else OyoCss.mutedForeground)
                            }
                        }
                    }
                }
                OyoField("البيان", note, { note = it }, hint = if (receipt) "سداد دفعة" else "سداد مورد")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BusinessRepository.FundsAccount.entries.forEach { f ->
                        OyoChip(f.title, funds == f) { funds = f }
                    }
                }
                OyoPrimaryButton("مراجعة " + (if (receipt) "السند" else "السند"), enabled = ready) { review = true }
            }
            if (message.isNotBlank()) Text(message, fontSize = 13.sp, color = OyoCss.primary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable private fun OyoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = OyoCss.mutedForeground)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}
