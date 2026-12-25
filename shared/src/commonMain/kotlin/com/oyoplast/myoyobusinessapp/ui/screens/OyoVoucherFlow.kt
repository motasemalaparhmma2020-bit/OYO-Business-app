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
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.data.voucherAmountMinor
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put
import kotlin.time.Clock

/** OYO-VCH-02: the home tile opens this form directly (no type screen). Three taps:
 *  tile → «استمرار» → «تنفيذ». Fields are short like a wallet app; the voucher still posts
 *  through addVoucher, so books and balances are untouched. */
@Composable
internal fun OyoVoucherFlow(
    repository: BusinessRepository,
    call: (suspend (String) -> String)? = null,
    initialKind: Int = 0,
    books: DeviceBooks? = null,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(1) }              // 1 البيانات، 2 تأكيد، 3 الإيصال
    var kind by remember { mutableStateOf(if (initialKind == 1) 1 else 0) }
    val receipt = kind != 1
    var currency by remember { mutableStateOf(0) }
    var showCurrency by remember { mutableStateOf(false) }
    var rateText by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var phoneOpen by remember { mutableStateOf(false) }
    var partyId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var attachRef by remember { mutableStateOf<String?>(null) }
    var favs by remember { mutableStateOf(books?.setting("voucher.favs").orEmpty()) }
    var funds by remember { mutableStateOf(BusinessRepository.FundsAccount.CASH) }
    var wa by remember { mutableStateOf(false) }
    var sms by remember { mutableStateOf(false) }
    var savedId by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf("") }
    val pickAttachment = rememberVoucherAttachmentPicker { ref -> attachRef = ref }
    val favList = favs.split(',').filter { it.isNotBlank() }
    val digits = phone.filter { it.isDigit() }
    val wanted = if (receipt) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
    fun isFav(p: String): Boolean = p.length >= 9 && favList.any { p.endsWith(it) }
    fun matches(c: Contact): Boolean {
        if (c.type != wanted) return false
        if (digits.isEmpty()) return true
        val p = c.phone.filter { it.isDigit() }
        return p.endsWith(digits) || (digits.endsWith(p) && p.length >= 9) || c.name.contains(digits)
    }
    val hits = repository.contacts.filter { matches(it) }
        .sortedByDescending { isFav(it.phone.filter { ch -> ch.isDigit() }) }.take(5)
    val party = repository.contacts.firstOrNull { it.id == partyId }
    val units = parsePersonalMoney(amountText) ?: 0L
    val rate = rateText.toDoubleOrNull() ?: 0.0
    val entered = if (currency == 0) units else (units * rate).toLong()
    val amount = voucherAmountMinor(amountText, rate, currency != 0) ?: 0L
    val title = if (kind == 0) "سند قبض" else "سند صرف"
    val currencyName = listOf("ريال يمني", "ريال سعودي", "دولار أمريكي")[currency]
    val ready = digits.length >= 6 && units > 0L && (currency == 0 || rate > 0.0)

    Box(Modifier.fillMaxSize().background(OyoCss.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                    if (step == 1) onBack() else { step -= 1; failed = ""; sent = "" }
                }.padding(6.dp)) { Glyph("back", OyoCss.foreground, Modifier.height(22.dp)) }
                Text(if (step == 3) "إيصال العملية" else title, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, color = OyoCss.foreground, modifier = Modifier.padding(start = 6.dp))
            }
            Column(Modifier.padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (step) {
                    1 -> {
                        // OYO-VCH-03: one tap flips the voucher type; the tile decides the opening type.
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(OyoCss.card).padding(3.dp)) {
                            listOf("قبض", "صرف").forEachIndexed { i, t ->
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                    .background(if (kind == i) OyoCss.primary else OyoCss.card)
                                    .clickable { if (kind != i) { kind = i; partyId = null; failed = "" } }
                                    .padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                        color = if (kind == i) OyoCss.primaryForeground else OyoCss.foreground)
                                }
                            }
                        }
                        VField("العملة", currencyName, onClick = { showCurrency = true })
                        if (currency != 0) VField("سعر الصرف (ريال يمني للوحدة)", rateText, { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } }, hint = "0")
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.weight(1f)) {
                                VField("رقم الهاتف", phone, { phone = it.filter { ch -> ch.isDigit() }; partyId = null; phoneOpen = true }, hint = "7xxxxxxxx")
                            }
                            // OYO-VCH-06: the heart saves the number to favourites, the square scans a code.
                            VSquare(onClick = {
                                val key = (party?.phone ?: phone).filter { it.isDigit() }.takeLast(9)
                                if (key.length >= 9) {
                                    val next = if (favList.any { it == key }) favList - key else favList + key
                                    favs = next.joinToString(",")
                                    books?.saveSetting("voucher.favs", favs)
                                }
                            }, active = isFav((party?.phone ?: phone).filter { it.isDigit() })) {
                                Text("♥", fontSize = 20.sp, color = if (isFav((party?.phone ?: phone).filter { it.isDigit() })) OyoCss.primary else OyoCss.mutedForeground)
                            }
                            ProductBarcodeScanner(compact = true) { code -> phone = code.filter { it.isDigit() }.takeLast(9) }
                        }
                        if (party != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(party.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                            Text(if (isFav(party.phone.filter { it.isDigit() })) "مفضل ✓" else "✓", fontSize = 12.5.sp, color = OyoCss.primary)
                        } else if ((phoneOpen || digits.isNotEmpty()) && hits.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.card).padding(vertical = 2.dp)) {
                                hits.forEach { c ->
                                    Row(Modifier.fillMaxWidth().clickable { phone = c.phone; partyId = c.id; phoneOpen = false }
                                        .padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(c.name, fontSize = 13.5.sp, color = OyoCss.foreground)
                                        Text(c.phone + if (isFav(c.phone.filter { it.isDigit() })) "  ♥" else "", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                    }
                                }
                            }
                        }
                        VField("المبلغ", amountText, { amountText = it.filter { ch -> ch.isDigit() } }, hint = "0")
                        if (units > 0L) Text(
                            arabicAmount((if (currency == 0) units else entered) / 100L) + " " + currencyName,
                            fontSize = 12.sp, color = OyoCss.mutedForeground)
                        if (attachRef == null) {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.card)
                                .clickable { pickAttachment() }.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("إرفاق إشعار", fontSize = 14.sp, color = OyoCss.foreground)
                                Text("إضافة", fontSize = 13.sp, color = OyoCss.primary)
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.card).padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProductImagePreview(attachRef, Modifier.size(44.dp))
                                Text("إشعار مرفق", fontSize = 13.5.sp, color = OyoCss.foreground, modifier = Modifier.weight(1f))
                                Text("إزالة", fontSize = 12.5.sp, color = OyoCss.primary, modifier = Modifier.clickable { attachRef = null })
                            }
                        }
                        VField("ملاحظة", note, { note = it }, hint = if (receipt) "سداد دفعة" else "سداد مورد")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // The in-app notice is always on: it is what carries the voucher to the other device.
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(OyoCss.primary).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                Text("إشعار تلقائي", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primaryForeground)
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { OyoChip("واتساب", wa) { wa = !wa } }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { OyoChip("رسالة", sms) { sms = !sms } }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BusinessRepository.FundsAccount.entries.forEach { f ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    OyoChip(f.title.substringBefore(" "), funds == f) { funds = f }
                                }
                            }
                        }
                        VBtn("استمرار", enabled = ready) { step = 2; failed = "" }
                        if (digits.length in 1..5) Text("أكمل رقم الهاتف", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    }
                    2 -> {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OyoCss.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("بيانات الحركة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                                modifier = Modifier.align(Alignment.CenterHorizontally))
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.secondary).padding(14.dp), contentAlignment = Alignment.Center) {
                                Text((entered / 100L).rials() + "  " + currencyName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                            }
                            KV("العملية", title)
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, OyoCss.border, RoundedCornerShape(14.dp)).padding(12.dp)) {
                                Text(party?.name ?: ("طرف غير مسجَّل — " + phone), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                                Text(phone, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                            }
                            if (currency != 0) KV("ما يعادله بالريال", amount.rials())
                            KV("الصندوق", funds.title)
                            KV("ملاحظات", note.ifBlank { "—" })
                            if (attachRef != null) KV("المرفق", "صورة إشعار")
                            Text("يرجى التحقق من البيانات كون العملية لا يمكن إلغاؤها بعد التنفيذ", fontSize = 12.sp, color = OyoCss.destructive)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                VSecondary("إلغاء", Modifier.weight(1f)) { step = 1 }
                                VBtn("تنفيذ", Modifier.weight(1f)) {
                                    val clock = Clock.System.now().toEpochMilliseconds()
                                    // OYO-VCH-04: a number that is not in the book yet becomes a party on the spot.
                                    var target = party
                                    if (target == null) {
                                        var n = repository.contacts.size + 1000
                                        while (repository.contacts.any { it.id == "C-$n" }) n++
                                        val fresh = Contact("C-$n", "عميل " + phone, phone, wanted, 0)
                                        if (repository.addContact(fresh)) target = fresh
                                    }
                                    var index = repository.vouchers.size + 1000
                                    while (repository.vouchers.any { it.id == "V-$index" }) index++
                                    val id = "V-$index"
                                    val memo = listOf(note.trim(), rateText.takeIf { currency != 0 }?.let { currencyName + " × " + it },
                                        "إشعار مرفق".takeIf { attachRef != null }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
                                    val voucher = Voucher(id, if (receipt) Voucher.VoucherType.RECEIPT else Voucher.VoucherType.PAYMENT,
                                        target?.id, target?.name, amount, clock, memo.ifEmpty { title })
                                    if (target != null && repository.addVoucher(voucher, funds)) {
                                        savedId = id; step = 3
                                        // OYO-NOTICE-02: the auto notice leaves to the party's phone.
                                        val c = call
                                        if (c != null && phone.filter { it.isDigit() }.length >= 9) scope.launch {
                                            val payload = kotlinx.serialization.json.buildJsonObject {
                                                put("label", title); put("amount", entered / 100L)
                                                put("currency", currencyName)
                                                put("note", note); put("party", target.name)
                                                put("receipt", receipt); put("attach", attachRef != null)
                                            }.toString()
                                            sent = runCatching {
                                                api(c, req("noticeSend") { put("id", "NV-" + id); put("toPhone", phone); put("payload", payload) })
                                                "أُرسل إشعار تلقائي إلى " + target.name
                                            }.getOrElse { "لم يُرسل الإشعار: " + (it.message ?: "تحقق من الرقم") }
                                        } else sent = "لم يُرسل إشعار: الرقم غير صالح للإرسال"
                                    } else failed = "تعذر التنفيذ: تحقق من رصيد الصندوق أو المبلغ."
                                }
                            }
                            if (failed.isNotBlank()) Text(failed, fontSize = 12.5.sp, color = OyoCss.destructive)
                        }
                    }
                    else -> {
                        val saved = repository.vouchers.firstOrNull { it.id == savedId }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OyoCss.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.align(Alignment.CenterHorizontally).size(64.dp).clip(RoundedCornerShape(32.dp)).background(OyoCss.success), contentAlignment = Alignment.Center) {
                                Text("✓", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                            }
                            Text("تم إنشاء السند", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                                modifier = Modifier.align(Alignment.CenterHorizontally))
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.secondary).padding(14.dp), contentAlignment = Alignment.Center) {
                                Text((entered / 100L).rials() + "  " + currencyName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                            }
                            KV("العملية", title)
                            KV("إلى", party?.name ?: "—")
                            KV("رقم الهاتف", phone)
                            KV("الصندوق", funds.title)
                            KV("رقم المرجع", savedId)
                            KV("التاريخ", personalDate(saved?.timestamp ?: Clock.System.now().toEpochMilliseconds()))
                            KV("ملاحظات", note.ifBlank { "—" })
                            Text(sent.ifBlank { "الإشعار التلقائي: جارٍ الإرسال…" }, fontSize = 12.5.sp, color = OyoCss.success)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                VSecondary("الرئيسية", Modifier.weight(1f)) { onBack() }
                                VBtn("سند جديد", Modifier.weight(1f)) {
                                    step = 1; phone = ""; partyId = null; amountText = ""; note = ""; savedId = ""; sent = ""; attachRef = null
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (showCurrency) {
            Box(Modifier.fillMaxSize().background(OyoCss.foreground.copy(alpha = 0.45f)).clickable { showCurrency = false })
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(OyoCss.card).clickable(enabled = false) {}.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("العملة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                listOf("ريال يمني", "ريال سعودي", "دولار أمريكي").forEachIndexed { i, name ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { currency = i; showCurrency = false }.padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, fontSize = 15.sp, color = OyoCss.foreground)
                        Text(if (currency == i) "◉" else "○", fontSize = 16.sp, color = if (currency == i) OyoCss.primary else OyoCss.border)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** Money in words for the hint under the amount field (up to millions, no diacritics). */
internal fun arabicAmount(units: Long): String {
    if (units <= 0L) return ""
    if (units >= 1_000_000_000L) return units.toString()
    val ones = listOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة")
    val teens = listOf("عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر")
    val tens = listOf("", "", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
    val hundreds = listOf("", "مئة", "مئتان", "ثلاثمئة", "أربعمئة", "خمسمئة", "ستمئة", "سبعمئة", "ثمانمئة", "تسعمئة")
    fun underThousand(v: Int): String {
        val parts = mutableListOf<String>()
        val h = v / 100; val r = v % 100
        if (h > 0) parts.add(hundreds[h])
        if (r in 10..19) parts.add(teens[r - 10])
        else {
            val t = r / 10; val o = r % 10
            if (o > 0) parts.add(ones[o])
            if (t > 0) parts.add(tens[t])
        }
        return parts.joinToString(" و")
    }
    val out = mutableListOf<String>()
    val millions = (units / 1_000_000L).toInt()
    val thousands = ((units / 1000L) % 1000L).toInt()
    val rest = (units % 1000L).toInt()
    if (millions > 0) out.add(when (millions) {
        1 -> "مليون"; 2 -> "مليونان"
        in 3..10 -> underThousand(millions) + " ملايين"
        else -> underThousand(millions) + " مليون"
    })
    if (thousands > 0) out.add(when (thousands) {
        1 -> "ألف"; 2 -> "ألفان"
        in 3..10 -> underThousand(thousands) + " آلاف"
        else -> underThousand(thousands) + " ألف"
    })
    if (rest > 0) out.add(underThousand(rest))
    return out.joinToString(" و")
}

/** Short field: small label over a 15sp value in one card, like a wallet app. */
@Composable private fun VField(label: String, value: String, onChange: ((String) -> Unit)? = null, hint: String = "", onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.card)
        .let { if (onClick != null) it.clickable { onClick() } else it }.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(label, fontSize = 10.5.sp, color = OyoCss.mutedForeground)
        if (onChange == null) Text(value, fontSize = 15.sp, color = OyoCss.foreground,
            modifier = Modifier.align(Alignment.Start).padding(top = 1.dp))
        else androidx.compose.foundation.text.BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = OyoCss.foreground),
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, fontSize = 15.sp, color = OyoCss.mutedForeground); inner() } })
    }
}

@Composable private fun VSquare(onClick: () -> Unit, active: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
        .background(if (active) OyoCss.primarySoft else OyoCss.card)
        .border(1.dp, if (active) OyoCss.primary else OyoCss.border, RoundedCornerShape(14.dp))
        .clickable { onClick() }, contentAlignment = Alignment.Center) { content() }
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
