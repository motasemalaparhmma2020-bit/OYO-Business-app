package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import kotlinx.serialization.json.Json
import kotlin.math.roundToLong
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.oyoPhone
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoDangerSoft
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

/** OYO-STAFF-03: cashier sales arrive as JSON lines; older ones are plain text notes. */
private fun staffSaleItems(raw: String): String {
    val array = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonArray ?: return raw
    return array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val name = obj.str("name").ifBlank { obj.str("id") }
        name + " ×" + obj.str("qty")
    }.joinToString(" · ")
}

private val staffRoles = listOf(
    "cashier" to "كاشير — بيع وتحصيل",
    "purchaser" to "مسؤول مشتريات",
    "observer" to "مراجع — قراءة فقط",
)

/** Owner side of the OYO team: delegate a registered phone as staff, review, or remove. */
@Composable
internal fun StaffScreen(repository: BusinessRepository, onClose: () -> Unit) {
    val call = postingReader()
    val scope = rememberCoroutineScope()
    var uid by remember { mutableStateOf("") }
    var members by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var owners by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var log by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var sales by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("cashier") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var credMember by remember { mutableStateOf<JsonObject?>(null) }
    var credUser by remember { mutableStateOf("") }
    var credPass by remember { mutableStateOf("") }

    suspend fun refresh() {
        if (uid.isBlank()) {
            val me = api(call, req("me")) as JsonObject
            uid = me.str("id")
        }
        val team = api(call, req("team", uid)) as JsonObject
        members = (team["members"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        owners = (team["owners"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        log = runCatching { api(call, req("teamLog", uid)) as? JsonArray }.getOrNull()?.mapNotNull { it as? JsonObject }.orEmpty()
        sales = runCatching {
            (api(call, req("staffSales", uid)) as JsonObject)["sales"] as? JsonArray
        }.getOrNull()?.mapNotNull { it as? JsonObject }.orEmpty()
    }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""; message = ""
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: ExchangeException) { error = e.message.orEmpty().ifBlank { "تعذر إكمال العملية." } }
            catch (_: Exception) { error = "تعذر الاتصال. تحقق من الإنترنت." }
            finally { busy = false }
        }
    }

    fun approveSale(row: JsonObject) = run {
        val saleId = row.str("id")
        val amount = row.str("amount").toLongOrNull() ?: 0L
        val items = (runCatching { Json.parseToJsonElement(row.str("items")) }.getOrNull() as? JsonArray)
            ?.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val productId = obj.str("id")
                val qty = obj.str("qty").toDoubleOrNull() ?: return@mapNotNull null
                val price = obj.str("price").toLongOrNull() ?: return@mapNotNull null
                if (productId.isBlank() || qty <= 0.0 || price <= 0L) return@mapNotNull null
                InvoiceItem(productId, obj.str("name"), qty, price, (qty * price).roundToLong())
            }.orEmpty()
        val total = items.sumOf { it.total }
        if (items.isEmpty()) error = "هذا البيع بلا أصناف مرتبطة بالمخزون؛ ارفضه وأعد البيع من الكاشير."
        else if (total != amount) error = "المبلغ المرسل (" + amount.rials() + ") لا يطابق مجموع الأصناف (" + total.rials() + ")."
        else if (!repository.postStaffSale(saleId, null, null, items, amount, 0L))
            error = "تعذر ترحيل البيع: راجع المخزون والأصناف في الدفتر."
        else {
            api(call, req("staffDecide", uid) {
                put("id", saleId); put("approve", true); put("invoice", "INV-STAFF-" + saleId)
            })
            message = "تم اعتماد البيع وترحيله كفاتورة INV-STAFF-$saleId."
            refresh()
        }
    }

    fun rejectSale(row: JsonObject) = run {
        val saleId = row.str("id")
        api(call, req("staffDecide", uid) { put("id", saleId); put("approve", false) })
        message = "تم رفض البيع $saleId."
        refresh()
    }

    LaunchedEffect(Unit) { run { refresh() } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onClose), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("الموظفون والصلاحيات", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("فوّض موظفًا مسجلًا في أويو برقم هاتفه وحدد دوره.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("تفويض موظف", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            OutlinedTextField(phone, { phone = it.filter { ch -> ch.isDigit() }.take(9); error = "" }, Modifier.fillMaxWidth(),
                label = { Text("رقم هاتف الموظف") }, prefix = { Text("+967 ") }, singleLine = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                staffRoles.forEach { (id, label) ->
                    val on = role == id
                    Box(Modifier.weight(1f).clip(OyoRadius.pillShape).background(if (on) OyoCss.primarySoft else OyoCss.card)
                        .clickable(role = Role.Button) { role = id }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (on) OyoCss.primaryDeep else OyoCss.mutedForeground)
                    }
                }
            }
            BigButton(onClick = {
                run {
                    val normalized = oyoPhone(phone)
                    if (normalized.isEmpty()) { error = "أدخل رقم هاتف صحيحًا (9 أرقام تبدأ بـ 7)."; return@run }
                    api(call, req("assign", uid) { put("phone", normalized); put("role", role) })
                    phone = ""
                    message = "تم تفويض الموظف. عند فتحه التطبيق برقمه سيدخل بالصلاحية المحددة."
                    refresh()
                }
            }, enabled = !busy) { Text("تفويض الموظف", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Text("يجب أن يكون للموظف حساب أويو مسجل بنفس الرقم.", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("الموظفون المفوّضون (${members.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            if (members.isEmpty()) Text("لا يوجد موظفون مفوّضون بعد.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            members.forEach { member ->
                val memberPhone = member.str("phone")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(member.str("name"), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        Text(staffRoles.firstOrNull { it.first == member.str("role") }?.second ?: member.str("role"),
                            fontSize = 12.sp, color = OyoCss.mutedForeground)
                        Text(memberPhone, fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("بيانات الدخول", Modifier.clip(OyoRadius.pillShape).background(OyoCss.primarySoft)
                            .clickable(enabled = !busy, role = Role.Button) {
                                credMember = member; credUser = ""; credPass = ""; error = ""; message = ""
                            }.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                        Text("إلغاء", Modifier.clip(OyoRadius.pillShape).background(OyoDangerSoft)
                            .clickable(enabled = !busy, role = Role.Button) {
                                run {
                                    api(call, req("assign", uid) { put("phone", memberPhone); put("role", "remove") })
                                    message = "تم إلغاء تفويض الموظف."
                                    refresh()
                                }
                            }.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.destructive)
                    }
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("مبيعات الموظفين (${sales.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            if (sales.isEmpty()) Text("لا توجد مبيعات مرسلة من الموظفين بعد.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            sales.take(12).forEach { row ->
                val at = row["at"]?.toString()?.trim('"')?.toLongOrNull()
                val amount = row.str("amount").toLongOrNull()
                val status = row.str("status").ifBlank { "pending" }
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text((row.str("name").ifBlank { "موظف" }) + " · " + (amount?.rials() ?: row.str("amount")),
                        fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    Text((at?.let { personalDate(it) } ?: "") +
                        (if (row.str("items").isNotBlank()) " · " + staffSaleItems(row.str("items")) else ""),
                        fontSize = 11.5.sp, color = OyoCss.mutedForeground, maxLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            when (status) { "approved" -> "معتمد"; "rejected" -> "مرفوض"; else -> "بانتظار الاعتماد" },
                            fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                            color = when (status) { "approved" -> OyoCss.success; "rejected" -> OyoCss.destructive; else -> OyoCss.warning },
                        )
                        if (status == "pending") {
                            Text("اعتماد وترحيل", Modifier.clip(OyoRadius.pillShape).background(OyoCss.primarySoft)
                                .clickable(enabled = !busy, role = Role.Button) { approveSale(row) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                            Text("رفض", Modifier.clip(OyoRadius.pillShape).background(OyoDangerSoft)
                                .clickable(enabled = !busy, role = Role.Button) { rejectSale(row) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.destructive)
                        }
                    }
                }
            }
        }

        if (owners.isNotEmpty()) {
            Panel(Modifier.fillMaxWidth()) {
                Text("أنت موظف لدى", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                owners.forEach { owner ->
                    Text(owner.str("name") + " · " + (staffRoles.firstOrNull { it.first == owner.str("role") }?.second ?: owner.str("role")),
                        fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                }
            }
        }

        if (log.isNotEmpty()) {
            Panel(Modifier.fillMaxWidth()) {
                Text("سجل النشاط", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                log.take(12).forEach { row ->
                    val at = row["at"]?.toString()?.trim('"')?.toLongOrNull()
                    Text("${row.str("name")} · ${row.str("operation")}" + (at?.let { " · " + personalDate(it) } ?: ""),
                        fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
            }
        }

        if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (message.isNotBlank()) Text(message, color = OyoCss.success, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }

    credMember?.let { member ->
        AlertDialog(
            onDismissRequest = { if (!busy) credMember = null },
            title = { Text("بيانات دخول الموظف") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أنشئ اسم مستخدم وكلمة مرور للموظف ${member.str("name")}. تصله دعوة في التطبيق لبدء العمل في نقطة البيع.",
                        fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    OutlinedTextField(credUser, { credUser = it.filter { ch -> ch.isLetterOrDigit() || ch == '.' || ch == '_' }.take(32) },
                        Modifier.fillMaxWidth(), label = { Text("اسم المستخدم") }, singleLine = true)
                    OutlinedTextField(credPass, { credPass = it.take(64) }, Modifier.fillMaxWidth(),
                        label = { Text("كلمة المرور") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Text("الرقم المرتبط: ${member.str("phone")} · كلمة المرور 6 أحرف على الأقل.", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                    if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && credUser.length >= 3 && credPass.length >= 6, onClick = {
                    run {
                        val target = member
                        api(call, req("staffCredential", uid) {
                            put("phone", target.str("phone")); put("role", target.str("role"))
                            put("username", credUser.trim()); put("password", credPass)
                        })
                        message = "تم إنشاء اسم المستخدم ${credUser.trim()} وإرسال إشعار للموظف."
                        credMember = null
                        refresh()
                    }
                }) { Text("حفظ وإرسال الدعوة") }
            },
            dismissButton = { TextButton(onClick = { credMember = null }, enabled = !busy) { Text("إلغاء") } },
        )
    }
}
