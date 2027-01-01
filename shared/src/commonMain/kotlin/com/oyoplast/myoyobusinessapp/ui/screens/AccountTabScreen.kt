package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.ShopProfile
import com.oyoplast.myoyobusinessapp.data.ShopProfileStore
import com.oyoplast.myoyobusinessapp.model.Branch
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

/**
 * «حسابي» الموحّدة: صفحة واحدة بأقسام قابلة للطي (Accordion) بلا صفحات متداخلة.
 * الأقسام: البيانات الشخصية، توثيق الرقم، الفروع، الإعدادات، الاشتراك، الدعم.
 */
@Composable
internal fun AccountTabScreen(
    shopName: String,
    profile: ShopProfile,
    call: (suspend (String) -> String)? = null,
    books: DeviceBooks? = null,
    repository: BusinessRepository? = null,
    open: (Int) -> Unit,
    onStaff: () -> Unit,
    onJournal: () -> Unit,
    onBackup: () -> Unit,
) {
    var expanded by remember { mutableStateOf("profile") }

    // البيانات الشخصية (قابلة للتعديل).
    var ownerName by remember { mutableStateOf(profile.ownerName.ifBlank { profile.shopName.ifBlank { shopName } }) }
    var shop by remember { mutableStateOf(profile.shopName.ifBlank { shopName }) }
    var phone by remember { mutableStateOf(profile.shopPhone) }
    var activity by remember { mutableStateOf(profile.activity) }
    var address by remember { mutableStateOf(profile.area.ifBlank { profile.district }) }
    var saveMsg by remember { mutableStateOf("") }
    var saveBusy by remember { mutableStateOf(false) }

    // توثيق الرقم.
    var verified by remember { mutableStateOf(false) }
    var otpCode by remember { mutableStateOf("") }
    var devCode by remember { mutableStateOf("") }
    var otpMsg by remember { mutableStateOf("") }
    var otpBusy by remember { mutableStateOf(false) }

    // الفروع.
    var addingBranch by remember { mutableStateOf(false) }
    var branchName by remember { mutableStateOf("") }
    var branchType by remember { mutableStateOf("business") }
    var branchMsg by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()

    // سحب ملف الحساب من الخادم (إن وُجدت جلسة دخول).
    LaunchedEffect(call) {
        if (call == null) return@LaunchedEffect
        try {
            val p = api(call, req("profileGet")) as? JsonObject ?: return@LaunchedEffect
            ownerName = p.str("ownerName").ifBlank { p.str("name").ifBlank { ownerName } }
            shop = p.str("shopName").ifBlank { p.str("name").ifBlank { shop } }
            phone = p.str("shopPhone").ifBlank { phone }
            activity = p.str("activity").ifBlank { activity }
            address = p.str("address").ifBlank { address }
            verified = p.str("phoneVerified") == "true"
        } catch (_: Exception) {}
    }

    fun saveProfile() {
        if (call != null) scope.launch {
            saveBusy = true; saveMsg = ""
            try {
                api(call, req("profileUpdate") {
                    put("name", ownerName); put("ownerName", ownerName); put("shopName", shop)
                    put("shopPhone", phone); put("activity", activity); put("address", address)
                })
                saveMsg = "تم الحفظ"
            } catch (e: ExchangeException) {
                saveMsg = e.message ?: "تعذر الحفظ"
            } catch (_: Exception) { saveMsg = "لا يوجد اتصال الآن" }
            finally { saveBusy = false }
        }
        // يُحفظ محليًا دائمًا حتى دون جلسة خادم.
        ShopProfileStore.save(books, "business", profile.copy(
            ownerName = ownerName, shopName = shop, shopPhone = phone, activity = activity, area = address))
        if (call == null) saveMsg = "حُفظ محليًا (سجّل الدخول للمزامنة)"
    }
    fun requestOtp() {
        if (call == null) { otpMsg = "يتطلب تسجيل الدخول"; return }
        scope.launch {
            otpBusy = true; otpMsg = ""
            try {
                val r = api(call, req("otpRequest")) as? JsonObject
                devCode = r?.str("devCode") ?: ""
                otpMsg = if (devCode.isNotBlank()) "أُرسل رمز التحقق (تجريبي): $devCode" else "أُرسل الرمز إلى رقمك"
            } catch (e: ExchangeException) { otpMsg = e.message ?: "تعذر الإرسال" }
            catch (_: Exception) { otpMsg = "لا يوجد اتصال الآن" }
            finally { otpBusy = false }
        }
    }
    fun verifyOtp() {
        if (call == null) { otpMsg = "يتطلب تسجيل الدخول"; return }
        scope.launch {
            otpBusy = true; otpMsg = ""
            try {
                val r = api(call, req("otpVerify") { put("code", otpCode) }) as? JsonObject
                if (r?.str("verified") == "true") { verified = true; otpCode = ""; devCode = ""; otpMsg = "تم توثيق الرقم" }
                else otpMsg = "تعذر التوثيق"
            } catch (e: ExchangeException) { otpMsg = e.message ?: "رمز غير صحيح" }
            catch (_: Exception) { otpMsg = "لا يوجد اتصال الآن" }
            finally { otpBusy = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {

        // الترويسة.
        Panel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph("store", OyoCss.primary, Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(shop.ifBlank { shopName }, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1)
                    Text("المالك: ${ownerName.ifBlank { "—" }} · $phone", fontSize = 12.sp, color = OyoCss.mutedForeground, maxLines = 1)
                    Text(if (verified) "✓ الرقم موثّق" else "الرقم غير موثّق", fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = if (verified) OyoCss.success else OyoCss.destructive)
                }
            }
        }

        // 1) البيانات الشخصية.
        SectionCard("البيانات الشخصية والنشاط", "person", expanded == "profile", { expanded = if (expanded == "profile") "" else "profile" }) {
            AccField("اسم المالك", ownerName) { ownerName = it }
            AccField("اسم المحل", shop) { shop = it }
            AccField("رقم الهاتف", phone) { phone = it }
            AccField("العنوان", address) { address = it }
            AccField("النشاط التجاري", activity) { activity = it }
            if (saveMsg.isNotBlank()) Text(saveMsg, fontSize = 12.sp, color = if (saveMsg.startsWith("تم")) OyoCss.success else OyoCss.destructive)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (saveBusy) OyoCss.mutedForeground else OyoCss.primary)
                .oyoTap(onClick = { if (!saveBusy) saveProfile() }).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text(if (saveBusy) "جارٍ الحفظ..." else "حفظ البيانات", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
            }
        }

        // 2) توثيق رقم الهاتف.
        SectionCard("توثيق رقم الهاتف", "safe", expanded == "otp", { expanded = if (expanded == "otp") "" else "otp" }) {
            if (verified) {
                Text("رقم هاتفك موثّق على هذا الحساب.", fontSize = 13.sp, color = OyoCss.success)
            } else {
                Text("يُرسل رمز تحقق من ٦ أرقام إلى رقمك. أدخل الرمز لتوثيقه.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft)
                        .oyoTap(onClick = { if (!otpBusy) requestOtp() }).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text(if (otpBusy) "جارٍ الإرسال..." else "إرسال رمز التحقق", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                    }
                }
                AccField("رمز التحقق", otpCode) { otpCode = it.filter { c -> c.isDigit() }.take(6) }
                if (otpMsg.isNotBlank()) Text(otpMsg, fontSize = 12.sp, color = OyoCss.mutedForeground)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (otpBusy) OyoCss.mutedForeground else OyoCss.primary)
                    .oyoTap(onClick = { if (!otpBusy) verifyOtp() }).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text(if (otpBusy) "جارٍ التحقق..." else "تأكيد الرمز", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                }
            }
        }

        // 3) الفروع.
        SectionCard("الفروع", "building", expanded == "branches", { expanded = if (expanded == "branches") "" else "branches" }) {
            repository?.branches?.forEach { b ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(b.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                        Text(
                            (if (b.accountType == "individual") "حساب فردي" else "حساب أعمال") + if (b.verified) " · موثّق" else " · غير موثّق",
                            fontSize = 11.5.sp, color = if (b.verified) OyoCss.success else OyoCss.mutedForeground
                        )
                    }
                    if (b.id != "MAIN") {
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(OyoCss.destructive.copy(alpha = 0.12f))
                            .oyoTap(onClick = {
                                branchMsg = if (repository.deleteBranch(b.id)) "تم حذف الفرع" else "لا يمكن حذف فرع عليه مستندات"
                            }).padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("حذف", fontSize = 12.sp, color = OyoCss.destructive, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (branchMsg.isNotBlank()) Text(branchMsg, fontSize = 12.sp, color = if (branchMsg.startsWith("تم")) OyoCss.success else OyoCss.destructive)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft)
                    .oyoTap(onClick = { addingBranch = true; branchName = ""; branchType = "business"; branchMsg = "" })
                    .padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("إضافة فرع", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                }
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft)
                    .oyoTap(onClick = { open(25) }).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("القوائم الموحّدة", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                }
            }
        }

        // 4) الإعدادات.
        SectionCard("الإعدادات", "gear", expanded == "settings", { expanded = if (expanded == "settings") "" else "settings" }) {
            AccRow("النسخ الاحتياطي والاستعادة", "cloud", onBackup)
            AccRow("العملات", "coins") { open(16) }
            AccRow("الأقسام والتصنيفات", "boxes") { open(23) }
            AccRow("الإشعارات", "bell") { open(10) }
            AccRow("الأمان وصلاحيات الجهاز", "safe") { open(24) }
            AccRow("الموظفون والصلاحيات", "people", onStaff)
            AccRow("قيد يومي (محاسبي)", "clipboard", onJournal)
        }

        // 5) الاشتراك.
        SectionCard("الاشتراك", "spark", expanded == "subscription", { expanded = if (expanded == "subscription") "" else "subscription" }) {
            Text("اختيار الباقة والمدة، رفع إثبات الدفع، ومتابعة حالة الطلب.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            AccRow("إدارة الاشتراك", "spark") { open(47) }
        }

        // 6) الدعم.
        SectionCard("الدعم", "support", expanded == "support", { expanded = if (expanded == "support") "" else "support" }) {
            Text("محادثات موثقة داخل التطبيق مع فريق الدعم.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            AccRow("فتح محادثة دعم", "support") { open(48) }
        }

        // كل الخدمات داخل نفس الصفحة (مطوية) — كانت سابقًا في دليل منفصل.
        Spacer(Modifier.height(2.dp))
        Text("الخدمات", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.mutedForeground, modifier = Modifier.padding(top = 4.dp))
        serviceGroups.forEach { group ->
            val services = group.serviceIds.mapNotNull { id -> OyoDirectoryServices.firstOrNull { it.id == id } }
            if (services.isEmpty()) return@forEach
            SectionCard(group.label, group.icon, expanded == "svc_${group.id}",
                { expanded = if (expanded == "svc_${group.id}") "" else "svc_${group.id}" }) {
                services.forEach { service ->
                    AccRow(service.label, service.icon) { open(service.tab) }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    if (addingBranch) {
        AlertDialog(onDismissRequest = { addingBranch = false }, title = { Text("إضافة فرع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(branchName, { branchName = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("اسم الفرع") })
                    Text("نوع الحساب", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OyoChip("أعمال", branchType == "business") { branchType = "business" }
                        OyoChip("فردي", branchType == "individual") { branchType = "individual" }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = branchName.isNotBlank(), onClick = {
                    branchMsg = if (repository?.addBranch(branchName, branchType) == true) "تمت إضافة الفرع وتوثيقه" else "تعذرت الإضافة (اسم فارغ أو مكرر)"
                    addingBranch = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { addingBranch = false }) { Text("إلغاء") } })
    }
}

@Composable
private fun SectionCard(title: String, icon: String, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onToggle).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph(icon, OyoCss.primary, Modifier.size(18.dp))
                }
                Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Glyph(if (expanded) "arrowUp" else "chevronDown", OyoCss.mutedForeground, Modifier.size(16.dp))
            }
            if (expanded) {
                HorizontalDivider(color = OyoCss.border)
                content()
            }
        }
    }
}

@Composable
private fun AccRow(label: String, icon: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
            Glyph(icon, OyoCss.primary, Modifier.size(16.dp))
        }
        Text(label, Modifier.weight(1f), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
        Glyph("back", OyoCss.mutedForeground, Modifier.size(15.dp))
    }
}

@Composable
private fun AccField(label: String, value: String, onValue: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
        BasicTextField(value, onValue, singleLine = true,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(OyoCss.background)
                .border(1.5.dp, OyoCss.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
            textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground))
    }
}
