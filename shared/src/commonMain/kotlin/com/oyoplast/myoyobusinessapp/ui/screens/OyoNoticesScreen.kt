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
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock

/** OYO-NOTICE-03: the bell — notices that arrived from another device by phone, with accept/reject. */
@Composable
internal fun OyoNoticesScreen(repository: BusinessRepository, call: (suspend (String) -> String)?, onBack: () -> Unit) {
    var items by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var open by remember { mutableStateOf<JsonObject?>(null) }
    var message by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload() {
        val c = call ?: return
        scope.launch {
            busy = true
            runCatching { api(c, req("noticeInbox")) }
                .onSuccess { body -> items = (body as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty() }
                .onFailure { message = it.message ?: "تعذر جلب الإشعارات" }
            busy = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    fun text(o: JsonObject, key: String): String = (o[key] as? JsonPrimitive)?.content.orEmpty()
    fun number(o: JsonObject, key: String): Long = (o[key] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
    fun accepted(id: String) {
        val c = call ?: return
        scope.launch {
            busy = true
            runCatching { api(c, req("noticeDecide") { put("id", id); put("accept", true) }) }
                .onSuccess { message = "تمت الموافقة، وأُغلق الإشعار." }
                .onFailure { message = it.message ?: "تعذر إرسال الموافقة" }
            open = null
            busy = false
            reload()
        }
    }
    fun rejected(id: String) {
        val c = call ?: return
        scope.launch {
            busy = true
            runCatching { api(c, req("noticeDecide") { put("id", id); put("accept", false); put("reason", reason) }) }
                .onSuccess { message = "تم رفض الإشعار وأُبلغ المرسل بالسبب." }
                .onFailure { message = it.message ?: "تعذر إرسال الرفض" }
            open = null
            reason = ""
            busy = false
            reload()
        }
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { if (open != null) open = null else onBack() }.padding(6.dp)) {
                Glyph("back", OyoCss.foreground, Modifier.height(22.dp))
            }
            Text(if (open == null) "الإشعارات" else "بيانات الإيصال", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = OyoCss.foreground, modifier = Modifier.padding(start = 6.dp))
            Spacer(Modifier.weight(1f))
            if (open == null) Text("تحديث", fontSize = 13.sp, color = OyoCss.primary,
                modifier = Modifier.clickable { reload() }.padding(8.dp))
        }
        Column(Modifier.padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (message.isNotBlank()) Text(message, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            val detail = open
            if (detail == null) {
                if (busy) Text("جارٍ التحميل…", fontSize = 13.sp, color = OyoCss.mutedForeground)
                if (!busy && items.isEmpty()) Text("لا توجد إشعارات بعد. عند إرسال سند إلى رقمك سيظهر هنا فورًا.",
                    fontSize = 13.sp, color = OyoCss.mutedForeground)
                items.forEach { n ->
                    val id = text(n, "id"); val status = text(n, "status"); val incoming = text(n, "incoming") == "true"
                    val payload = (n["payload"] as? JsonObject)
                    val amount = payload?.let { number(it, "amount") } ?: 0L
                    val label = payload?.let { text(it, "label") }.orEmpty().ifEmpty { "سند" }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card)
                        .border(1.dp, if (status == "pending" && incoming) OyoCss.primary else OyoCss.border, RoundedCornerShape(16.dp))
                        .clickable { if (incoming) { open = n; message = "" } }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$label $amount ر.ي", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                            Text(when (status) { "accepted" -> "مقبول"; "rejected" -> "مرفوض"; else -> if (incoming) "بانتظار قرارك" else "بانتظار الرد" },
                                fontSize = 12.sp, color = OyoCss.mutedForeground)
                        }
                        Text((if (incoming) "من " else "إلى ") + (if (incoming) text(n, "fromName") else text(n, "toPhone")) +
                            " · " + personalDate(number(n, "changed")), fontSize = 12.sp, color = OyoCss.mutedForeground)
                    }
                }
            } else {
                val payload = detail["payload"] as? JsonObject
                val amount = payload?.let { number(it, "amount") } ?: 0L
                val status = text(detail, "status"); val id = text(detail, "id")
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.secondary).padding(14.dp), contentAlignment = Alignment.Center) {
                    Text("$amount  ريال يمني", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                }
                KVRow("من", text(detail, "fromName"))
                KVRow("التاريخ", personalDate(number(detail, "created")))
                KVRow("العملية", payload?.let { text(it, "label") }.orEmpty())
                KVRow("ملاحظات", payload?.let { text(it, "note") }.orEmpty().ifBlank { "—" })
                if (status == "pending") {
                    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ملاحظة (إن كان المبلغ أو الإيصال غير صحيح)", fontSize = 12.sp, color = OyoCss.mutedForeground)
                        androidx.compose.foundation.text.BasicTextField(reason, { reason = it.take(200) }, Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp)).background(OyoCss.card).border(1.dp, OyoCss.border, RoundedCornerShape(12.dp)).padding(12.dp),
                            singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = OyoCss.foreground))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(OyoCss.card)
                            .border(1.dp, OyoCss.border, RoundedCornerShape(14.dp))
                            .clickable(enabled = !busy) { rejected(id) }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                            Text("رفض", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                        }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(OyoCss.primary)
                            .clickable(enabled = !busy) {
                                // OYO-NOTICE-04: accepting posts the voucher into this book automatically.
                                val now = Clock.System.now().toEpochMilliseconds()
                                val name = payload?.let { text(it, "party") }.orEmpty()
                                val fromName = text(detail, "fromName")
                                val partyName = name.ifBlank { fromName }.ifBlank { "طرف تحويل" }
                                val receipt = (payload?.get("receipt") as? JsonPrimitive)?.content != "false"
                                val contact = repository.contacts.firstOrNull { it.name == partyName }
                                    ?: repository.contacts.firstOrNull { it.phone.isNotBlank() && text(detail, "toPhone").endsWith(it.phone.takeLast(9)) }
                                if (contact == null) {
                                    val added = repository.addContact(Contact("NC-" + id, partyName, text(detail, "toPhone"), Contact.ContactType.CUSTOMER, 0))
                                    if (!added) message = "أُضيف الطرف؟ راجع العملاء."
                                }
                                val c = repository.contacts.firstOrNull { it.name == partyName || it.id == "NC-" + id }
                                val voucherId = "NV-" + id
                                val ok = repository.vouchers.none { it.id == voucherId } && repository.addVoucher(
                                    Voucher(voucherId, if (receipt) Voucher.VoucherType.RECEIPT else Voucher.VoucherType.PAYMENT,
                                        c?.id, partyName, amount * 100L, now, payload?.let { text(it, "note") }.orEmpty().ifBlank { "قبول إشعار" }),
                                    BusinessRepository.FundsAccount.CASH)
                                if (ok) message = "سُجّل السند في دفترك بمبلغ $amount ر.ي."
                                accepted(id)
                            }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                            Text("موافق", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                        }
                    }
                    Text("عند الموافقة يُسجَّل السند تلقائيًا في دفاتر الطرفين", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                } else {
                    KVRow("الحالة", if (status == "accepted") "مقبول" else "مرفوض")
                    if (text(detail, "reason").isNotBlank()) KVRow("سبب الرفض", text(detail, "reason"))
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable private fun KVRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}
