@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put
import kotlin.time.Clock

/** OYO-VCH-01: the six-screen voucher journey — choose type, enter data, review, execute, receipt.
 *  Nothing is posted before the review step confirms it, and the voucher goes through the same
 *  addVoucher path as before so existing books and balances are untouched. */
@Composable
internal fun OyoVoucherFlow(repository: BusinessRepository, call: (suspend (String) -> String)? = null, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var sent by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(0) }              // 0 النوع، 1 البيانات، 2 المراجعة، 3 الإيصال
    var kind by remember { mutableStateOf(0) }              // 0 قبض، 1 صرف، 2 تحصيل
    val receipt = kind != 1
    var search by remember { mutableStateOf("") }
    var partyId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var funds by remember { mutableStateOf(BusinessRepository.FundsAccount.CASH) }
    var wa by remember { mutableStateOf(true) }
    var sms by remember { mutableStateOf(false) }
    var pdf by remember { mutableStateOf(true) }
    var savedId by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf("") }

    val parties = repository.contacts.filter { it.type == if (receipt) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER }
        .filter { search.isBlank() || it.name.contains(search) || it.phone.contains(search) }
    val party = parties.firstOrNull { it.id == partyId }
    val amount = (parsePersonalMoney(amountText) ?: 0L) * 10L
    val label = if (kind == 0) "سند قبض" else if (kind == 1) "سند صرف" else "تحصيل"

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                if (step == 0) onBack() else { step -= 1; failed = "" }
            }.padding(6.dp)) { Glyph("back", OyoCss.foreground, Modifier.height(22.dp)) }
            Text(if (step == 0) "سند جديد" else if (step == 3) "إيصال العملية" else label, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, color = OyoCss.foreground, modifier = Modifier.padding(start = 6.dp))
        }
        Column(Modifier.padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (step) {
                0 -> {
                    listOf("سند قبض" to "استلام نقدية من عميل", "سند صرف" to "دفع نقدية لمورد", "تحصيل" to "تحصيل مستحق من عميل").forEachIndexed { i, (t, sub) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card)
                            .border(if (kind == i) 1.5.dp else 1.dp, if (kind == i) OyoCss.primary else OyoCss.border, RoundedCornerShape(16.dp))
                            .clickable { kind = i }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                                Text(sub, fontSize = 12.sp, color = OyoCss.mutedForeground)
                            }
                            Text(if (kind == i) "✓" else "", fontSize = 16.sp, color = OyoCss.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    VBtn("متابعة") { step = 1 }
                }
                1 -> {
                    VField("العملة", "ريال يمني")
                    VField("البحث أو رقم الموبايل", search, { search = it }, hint = "اكتب الاسم أو الرقم")
                    if (party == null) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (parties.isEmpty()) Text("لا يوجد " + (if (receipt) "عملاء" else "موردون") + " مطابق — أضفهم من «العملاء والموردون».",
                            fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                        parties.take(6).forEach { c ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.card)
                                .clickable { partyId = c.id }.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(c.name, fontSize = 14.sp, color = OyoCss.foreground)
                                Text(c.phone.ifBlank { (c.balance / 10L).rials() }, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.primarySoft)
                            .clickable { partyId = null }.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column { Text(party.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                                Text(party.phone, fontSize = 12.sp, color = OyoCss.mutedForeground) }
                            Text("تغيير", fontSize = 12.5.sp, color = OyoCss.primary)
                        }
                    }
                    VField("المبلغ", amountText, { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } }, hint = "0")
                    if (amount > 0L) Text("الإجمالي: " + (amount / 10L).rials(), fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BusinessRepository.FundsAccount.entries.forEach { f -> OyoChip(f.title, funds == f) { funds = f } }
                    }
                    VField("البيان", note, { note = it }, hint = if (receipt) "سداد دفعة" else "سداد مورد")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OyoChip("واتساب", wa) { wa = !wa }
                        OyoChip("رسالة", sms) { sms = !sms }
                        OyoChip("PDF", pdf) { pdf = !pdf }
                    }
                    VBtn("مراجعة السند", enabled = party != null && amount > 0L) { step = 2; failed = "" }
                }
                2 -> {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OyoCss.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("بيانات الحركة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                            modifier = Modifier.align(Alignment.CenterHorizontally))
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.secondary).padding(14.dp), contentAlignment = Alignment.Center) {
                            Text((amount / 10L).rials() + "  ريال يمني", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                        }
                        KV("العملية", label)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, OyoCss.border, RoundedCornerShape(14.dp)).padding(12.dp)) {
                            Text(party?.name ?: "", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                            Text(party?.phone ?: "", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                        }
                        KV("الصندوق", funds.title)
                        KV("ملاحظات", note.ifBlank { "—" })
                        Text("يرجى التحقق من البيانات كون العملية لا يمكن إلغاؤها بعد التنفيذ", fontSize = 12.sp, color = OyoCss.destructive)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VSecondary("إلغاء", Modifier.weight(1f)) { step = 1 }
                            VBtn("تنفيذ", Modifier.weight(1f)) {
                                val clock = Clock.System.now().toEpochMilliseconds()
                                var index = repository.vouchers.size + 1000
                                while (repository.vouchers.any { it.id == "V-" + index }) index++
                                val id = "V-" + index
                                val voucher = Voucher(id, if (receipt) Voucher.VoucherType.RECEIPT else Voucher.VoucherType.PAYMENT,
                                    party?.id, party?.name, amount, clock, note.trim().ifEmpty { label })
                                if (repository.addVoucher(voucher, funds)) {
                                    savedId = id; step = 3
                                    // OYO-NOTICE-02: tell the other device by phone (in-app bell + external push).
                                    val phone = party?.phone.orEmpty()
                                    val c = call
                                    if (c != null && phone.length >= 9) scope.launch {
                                        val payload = kotlinx.serialization.json.buildJsonObject {
                                            put("label", label); put("amount", amount / 10L)
                                            put("note", note); put("party", party?.name ?: "")
                                            put("receipt", receipt); put("from", repository.contacts.size.toString())
                                        }.toString()
                                        sent = runCatching {
                                            api(c, req("noticeSend") { put("id", "NV-" + id); put("toPhone", phone); put("payload", payload) })
                                            "أُرسل الإشعار إلى " + (party?.name ?: phone)
                                        }.getOrElse { "لم يُرسل الإشعار: " + (it.message ?: "تحقق من الرقم") }
                                    } else sent = "لم يُرسل إشعار: لا يوجد رقم هاتف للطرف"
                                }
                                else failed = "تعذر التنفيذ: تحقق من رصيد الصندوق أو المبلغ."
                            }
                        }
                        if (failed.isNotBlank()) Text(failed, fontSize = 12.5.sp, color = OyoCss.destructive)
                    }
                }
                else -> {
                    val saved = repository.vouchers.firstOrNull { it.id == savedId }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OyoCss.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.secondary).padding(14.dp), contentAlignment = Alignment.Center) {
                            Text((amount / 10L).rials() + "  ريال يمني", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                        }
                        KV("رقم مرجع العملية", savedId)
                        KV("العملية", label)
                        KV("التاريخ", personalDate(saved?.timestamp ?: Clock.System.now().toEpochMilliseconds()))
                        KV("الطرف", party?.name ?: "—")
                        KV("الصندوق", funds.title)
                        KV("ملاحظات", note.ifBlank { "—" })
                        KV("الإشعارات", listOfNotNull("واتساب".takeIf { wa }, "رسالة".takeIf { sms }, "PDF".takeIf { pdf }).joinToString(" · ").ifBlank { "بلا إشعار" })
                        if (sent.isNotBlank()) Text(sent, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                        Text("سُجّل السند في الدفاتر، ورصيد ${party?.name ?: "الطرف"} الآن " +
                            ((repository.contacts.firstOrNull { it.id == party?.id }?.balance ?: 0L) / 10L).rials(), fontSize = 12.5.sp, color = OyoCss.success)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VSecondary("الرئيسية", Modifier.weight(1f)) { onBack() }
                            VBtn("سند جديد", Modifier.weight(1f)) {
                                step = 0; partyId = null; amountText = ""; note = ""; search = ""; savedId = ""; sent = ""
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable private fun VField(label: String, value: String, onChange: ((String) -> Unit)? = null, hint: String = "") {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, fontSize = 11.5.sp, color = OyoCss.mutedForeground)
        if (onChange == null) Text(value, fontSize = 14.sp, color = OyoCss.foreground)
        else androidx.compose.foundation.text.BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, fontSize = 14.sp, color = OyoCss.mutedForeground); inner() } })
    }
}

@Composable private fun KV(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}

@Composable private fun VBtn(text: String, modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(if (enabled) OyoCss.primary else OyoCss.border)
        .clickable(enabled = enabled) { onClick() }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
    }
}

@Composable private fun VSecondary(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(OyoCss.card).border(1.dp, OyoCss.border, RoundedCornerShape(14.dp))
        .clickable { onClick() }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}
