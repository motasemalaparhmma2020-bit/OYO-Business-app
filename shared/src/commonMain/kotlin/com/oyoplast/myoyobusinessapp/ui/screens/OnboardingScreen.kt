package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.ShopProfile
import com.oyoplast.myoyobusinessapp.data.YemenRegions
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.LocalGoogleDriveBackup
import com.oyoplast.myoyobusinessapp.ui.LocalOyoGoogleIdentity
import com.oyoplast.myoyobusinessapp.ui.LocalOyoSiteOrigin
import com.oyoplast.myoyobusinessapp.ui.googleOriginHint
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.oyoPhone
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * First-run onboarding wizard: welcome, identity (phone = subscriber id), shop data,
 * Yemen location, Google/Drive link and the summary screen. Designs follow the
 * approved mockups (mockups/out) and OYO's own tokens.
 */
@Composable
internal fun OnboardingScreen(
    initialName: String = "",
    initialPhone: String = "",
    onPersonal: (String, String) -> Unit,
    onBusiness: (ShopProfile, String, String) -> Unit,
    onExisting: () -> Unit,
) {
    val call = postingReader()
    val googleIdentity = LocalOyoGoogleIdentity.current
    val originHint = googleOriginHint(LocalOyoSiteOrigin.current?.invoke().orEmpty())
    val googleDrive = LocalGoogleDriveBackup.current
    val scope = rememberCoroutineScope()
    val hasGoogle = googleIdentity != null
    val totalSteps = 4

    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf(initialName.take(70)) }
    var phone by remember { mutableStateOf(oyoPhone(initialPhone).removePrefix("+967")) }
    var kind by remember { mutableStateOf("shop") }
    var activity by remember { mutableStateOf("") }
    var activityType by remember { mutableStateOf(ShopProfile.TYPE_BOTH) }
    var shopName by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf("") }
    var shopPhone by remember { mutableStateOf("") }
    var governorate by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var azla by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var market by remember { mutableStateOf("") }
    var uid by remember { mutableStateOf("") }
    var googleLinked by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf("") }

    fun profile(): ShopProfile = ShopProfile(
        activity = activity.trim(), activityType = activityType, shopName = shopName.trim(),
        ownerName = ownerName.trim(), shopPhone = oyoPhone(shopPhone), governorate = governorate,
        district = district, azla = azla, area = area.trim(), market = market.trim(),
    )

    fun profileJson(profile: ShopProfile): JsonObject = buildJsonObject {
        put("activity", profile.activity); put("activityType", profile.activityType)
        put("shopName", profile.shopName); put("ownerName", profile.ownerName)
        put("shopPhone", profile.shopPhone); put("governorate", profile.governorate)
        put("district", profile.district); put("azla", profile.azla)
        put("area", profile.area); put("market", profile.market)
    }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""; notice = ""
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: ExchangeException) { error = e.message.orEmpty().ifBlank { "تعذر إكمال العملية." } }
            catch (_: Exception) { error = "تعذر إكمال العملية. تحقق من الاتصال." }
            finally { busy = false }
        }
    }

    // Registers the OYO identity (phone + name + kind). Returns true when the wizard
    // may continue: success, or offline where the local account keeps working.
    suspend fun register(): Boolean {
        if (uid.isNotBlank()) return true
        return try {
            val res = api(call, req("login") {
                put("phone", oyoPhone(phone)); put("name", name.trim()); put("kind", kind)
            }) as JsonObject
            uid = res.str("id")
            true
        } catch (e: CancellationException) { throw e }
        catch (e: ExchangeException) {
            if (e.status in 400..499) { error = e.message.orEmpty().ifBlank { "تعذر إنشاء الحساب." }; false }
            else { notice = "لا يوجد اتصال الآن؛ أكمل محليًا وسيُربط الحساب عند توفر الإنترنت."; true }
        } catch (_: Exception) {
            notice = "لا يوجد اتصال الآن؛ أكمل محليًا وسيُربط الحساب عند توفر الإنترنت."; true
        }
    }

    suspend fun linkGoogle(): Boolean {
        val provider = googleIdentity ?: return false
        if (uid.isBlank()) return false
        val challenge = api(call, req("googleChallenge")) as JsonObject
        val idToken = try { provider(challenge.str("clientId"), challenge.str("nonce")) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            error = "تعذر فتح تسجيل Google. تحقق من خدمات Google وإعداد OAuth لهذا التطبيق." + originHint; return false
        }
        if (idToken.isBlank()) { error = "لم يكتمل اختيار حساب Google." + originHint; return false }
        api(call, req("googleAuthenticate") { put("nonce", challenge.str("nonce")); put("idToken", idToken) })
        googleLinked = true
        return true
    }

    suspend fun complete() {
        val profile = profile()
        if (uid.isNotBlank()) runCatching { api(call, req("saveProfile") { put("profile", profileJson(profile)) }) }
        step = 5
    }

    fun finishBusiness() { onBusiness(profile(), name.trim(), oyoPhone(phone)) }

    Box(Modifier.fillMaxSize().background(OyoCss.background), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (step in 1..4) StepHeader(step = step, total = totalSteps)

            if (busy) Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(OyoCss.primarySoft)) {
                Box(Modifier.fillMaxWidth(0.6f).height(3.dp).background(OyoCss.primary))
            }

            when (step) {
                0 -> WelcomeStep(onNew = { step = 1 }, onExisting = onExisting)

                1 -> {
                    StepTitle("هويتك في أويو", "اسمك ورقم هاتفك فقط. رقم الهاتف هو معرّفك لدى العملاء والتجار في كل المنصة.")
                    OnboardingField("الاسم الكامل أو التجاري", name, { name = it.take(70) }, enabled = !busy)
                    OnboardingField(
                        "رقم الهاتف", phone, { phone = it.filter { ch -> ch.isDigit() }.take(9) },
                        prefix = "+967", placeholder = "7XXXXXXXX", enabled = !busy, phone = true,
                    )
                    Text("نوع الحساب", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    KindSelector(kind, enabled = !busy) { kind = it }
                    BigButton({
                        run {
                            if (name.isBlank()) { error = "أدخل الاسم الكامل أو التجاري."; return@run }
                            if (oyoPhone(phone).isEmpty()) { error = "أدخل رقم هاتف يمني صحيحًا (9 أرقام تبدأ بـ 7)."; return@run }
                            if (!register()) return@run
                            if (kind == "personal") onPersonal(name.trim(), oyoPhone(phone)) else step = 2
                        }
                    }, enabled = !busy) { Text("متابعة", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

                    if (hasGoogle) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(1.dp).background(OyoCss.border))
                            Text("أو", Modifier.padding(horizontal = 10.dp), fontSize = 12.sp, color = OyoCss.mutedForeground)
                            Box(Modifier.weight(1f).height(1.dp).background(OyoCss.border))
                        }
                        GoogleButton(enabled = !busy) {
                            run {
                                if (name.isBlank()) { error = "أدخل الاسم الكامل أو التجاري."; return@run }
                                if (oyoPhone(phone).isEmpty()) { error = "أدخل رقم هاتف يمني صحيحًا (9 أرقام تبدأ بـ 7)."; return@run }
                                if (!register()) return@run
                                if (!linkGoogle()) return@run
                                if (kind == "personal") onPersonal(name.trim(), oyoPhone(phone)) else step = 2
                            }
                        }
                    }
                    HintCard("lock", "تأكد من صحة رقمك: هو معرّفك لدى العملاء والتجار في أويو، ولا يوجد رمز تحقق عبر الرسائل.")
                    Text(
                        "بالمتابعة أنت توافق على شروط الاستخدام وسياسة الخصوصية.",
                        Modifier.fillMaxWidth(), fontSize = 11.5.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center,
                    )
                }

                2 -> {
                    StepTitle("بيانات المحل", "تظهر للعملاء عند البحث برقمك، وتُستخدم في السندات والفواتير.")
                    OnboardingField("اسم النشاط التجاري", activity, { activity = it.take(80) }, enabled = !busy)
                    OnboardingField("اسم المحل", shopName, { shopName = it.take(80) }, enabled = !busy)
                    OnboardingField("اسم المالك", ownerName, { ownerName = it.take(70) }, enabled = !busy)
                    OnboardingField(
                        "رقم المحل", shopPhone, { shopPhone = it.filter { ch -> ch.isDigit() }.take(9) },
                        prefix = "+967", placeholder = "7XXXXXXXX", enabled = !busy, phone = true,
                    )
                    Text("نوع النشاط", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShopProfile.activityTypes.forEach { (id, label) ->
                            val on = activityType == id
                            Box(
                                Modifier.weight(1f).height(46.dp).clip(OyoRadius.pillShape)
                                    .background(if (on) OyoCss.primarySoft else OyoCss.card)
                                    .border(if (on) 1.4.dp else 1.2.dp, if (on) OyoCss.primary else OyoCss.border, OyoRadius.pillShape)
                                    .clickable(enabled = !busy, role = Role.Button) { activityType = id },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(label, fontSize = 13.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (on) OyoCss.primaryDeep else OyoCss.mutedForeground)
                            }
                        }
                    }
                    BigButton({
                        run {
                            if (activity.isBlank()) { error = "أدخل اسم النشاط التجاري."; return@run }
                            if (shopName.isBlank()) { error = "أدخل اسم المحل."; return@run }
                            if (ownerName.isBlank()) { error = "أدخل اسم المالك."; return@run }
                            if (oyoPhone(shopPhone).isEmpty()) { error = "أدخل رقم المحل بصيغة 9 أرقام تبدأ بـ 7."; return@run }
                            step = 3
                        }
                    }, enabled = !busy) { Text("متابعة", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    CenterTextButton("رجوع", enabled = !busy) { step = 1 }
                    HintCard("shield", "رقم المحل هو نفسه رقم واتساب الأعمال؛ تصلك الطلبات والسندات فورًا.")
                }

                3 -> {
                    StepTitle("موقع المحل", "يساعد العملاء على إيجادك في السوق الصحيح داخل محافظتك.")
                    CountryField()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PickerField("المحافظة", governorate, "اختر المحافظة", Modifier.weight(1f), enabled = !busy) { picker = "gov" }
                        PickerField("المديرية", district, "اختر المديرية", Modifier.weight(1f), enabled = !busy && governorate.isNotBlank()) { picker = "district" }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PickerField("العزلة", azla, "اختر العزلة", Modifier.weight(1f), enabled = !busy && district.isNotBlank()) { picker = "azla" }
                        OnboardingField("المنطقة", area, { area = it.take(80) }, modifier = Modifier.weight(1f), enabled = !busy)
                    }
                    OnboardingField("السوق", market, { market = it.take(80) }, enabled = !busy)
                    if (governorate.isNotBlank() && district.isNotBlank()) {
                        HintCard("target", "سيظهر موقعك للعملاء: " + listOf(governorate, district, azla, area, market).filter { it.isNotBlank() }.joinToString(" · "))
                    }
                    BigButton({
                        run {
                            if (governorate.isBlank()) { error = "اختر المحافظة."; return@run }
                            if (district.isBlank()) { error = "اختر المديرية."; return@run }
                            if (azla.isBlank()) { error = "اختر العزلة."; return@run }
                            if (area.isBlank()) { error = "أدخل المنطقة."; return@run }
                            if (market.isBlank()) { error = "أدخل السوق."; return@run }
                            step = 4
                        }
                    }, enabled = !busy) { Text("متابعة", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    CenterTextButton("رجوع", enabled = !busy) { step = 2 }
                }

                4 -> {
                    StepTitle("اربط Google للنسخ الاحتياطي", "نسخة يومية إلى Google Drive الخاص بإيميلك، وتبقى بياناتك محفوظة على هاتفك أيضًا.")
                    LinkCard(
                        badge = "G", tone = if (googleLinked) "ok" else "idle",
                        label = "حساب Google", title = if (googleLinked) name.trim().ifBlank { "حسابك" } else "غير مرتبط",
                        subtitle = if (googleLinked) "هوية Google مرتبطة بحساب أويو" else "مطلوب لإكمال إنشاء الحساب",
                        pill = if (googleLinked) "مرتبط" else "غير مرتبط",
                    )
                    LinkCard(
                        badge = "▲", tone = if (googleLinked && googleDrive != null) "ok" else "idle",
                        label = "Google Drive",
                        title = if (googleDrive != null) "نسخة يومية" else "غير متوفر على هذا الجهاز",
                        subtitle = if (googleDrive != null) "نسخة يومية تلقائية في حسابك ولا تُرسل لأي طرف آخر" else "غير متاح على هذه المنصة",
                        pill = if (googleLinked && googleDrive != null) "جاهز" else "بانتظار الربط",
                    )
                    Text("ماذا يُحفظ في النسخة؟", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    Panel(Modifier.fillMaxWidth()) {
                        listOf(
                            "الفواتير والسندات والحركات المالية",
                            "المخزون والمنتجات",
                            "العملاء والموردون والديون",
                            "إعدادات المحل والموقع",
                        ).forEach { line ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Glyph("check", OyoCss.success, Modifier.size(16.dp))
                                Text(line, fontSize = 13.sp, color = OyoCss.foreground)
                            }
                        }
                    }
                    Text(
                        "لا نطّلع على أي ملف آخر في Google Drive، ويمكنك فصل الحساب في أي وقت.",
                        fontSize = 11.5.sp, color = OyoCss.mutedForeground,
                    )
                    BigButton({
                        run {
                            if (googleDrive == null) { error = "Google Drive غير متاح على هذه المنصة؛ أكمل الربط من تطبيق أندرويد أو متصفح يدعم Google."; return@run }
                            if (!googleLinked) { if (!linkGoogle()) return@run }
                            complete()
                        }
                    }, enabled = !busy) {
                        Text(if (googleLinked) "متابعة" else "ربط Google والمتابعة", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("الربط إلزامي: النسخة الاحتياطية اليومية لا تعمل بدونه.", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                }

                else -> {
                    val shop = profile()
                    Box(
                        Modifier.fillMaxWidth().padding(top = 26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(88.dp).clip(CircleShape).background(OyoCss.successSoft), contentAlignment = Alignment.Center) {
                            Glyph("check", OyoCss.success, Modifier.size(46.dp))
                        }
                    }
                    Text("تم إنشاء حسابك", Modifier.fillMaxWidth(), fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        color = OyoCss.foreground, textAlign = TextAlign.Center)
                    Text(
                        "رقمك ${oyoPhone(phone).removePrefix("+967")} صار معرّفك في منصة أويو.",
                        Modifier.fillMaxWidth(), fontSize = 13.5.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center,
                    )
                    Panel(Modifier.fillMaxWidth()) {
                        SummaryRow("الحساب", name.trim() + " — نشاط تجاري")
                        SummaryRow("النشاط", shop.activity)
                        SummaryRow("المحل", shop.shopName)
                        SummaryRow("الموقع", shop.addressLine)
                        SummaryRow("Google", if (googleLinked) "مرتبط" else "غير مرتبط")
                        SummaryRow("النسخ الاحتياطي", if (googleLinked && googleDrive != null) "Google Drive — يومي" else "غير مفعّل", last = true)
                    }
                    BigButton({ finishBusiness() }, enabled = !busy) { Text("ابدأ العمل الآن", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    Text(
                        "أي مشترك مثبت التطبيق يستطيع البحث برقمك وإرسال سند أو فاتورة، وتصلك في جرس الإشعارات.",
                        Modifier.fillMaxWidth(), fontSize = 12.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center,
                    )
                }
            }

            if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (notice.isNotBlank()) Text(notice, color = OyoCss.primary, fontSize = 12.5.sp)
        }
    }

    if (picker.isNotBlank()) {
        val options: List<String> = when (picker) {
            "gov" -> YemenRegions.governorateNames()
            "district" -> YemenRegions.districtNames(governorate)
            else -> YemenRegions.azlas(governorate, district)
        }
        val current = when (picker) { "gov" -> governorate; "district" -> district; else -> azla }
        val title = when (picker) { "gov" -> "المحافظة"; "district" -> "المديرية"; else -> "العزلة" }
        OyoSheet(onDismiss = { picker = "" }, title = title) {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                SheetOptions(options.map { it to it }, current) { picked ->
                    when (picker) {
                        "gov" -> if (picked != governorate) { governorate = picked; district = ""; azla = "" }
                        "district" -> if (picked != district) { district = picked; azla = "" }
                        else -> azla = picked
                    }
                    picker = ""
                }
            }
        }
    }
}

@Composable
private fun StepHeader(step: Int, total: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الخطوة $step من $total", Modifier.fillMaxWidth(), fontSize = 12.5.sp, color = OyoCss.mutedForeground,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Right)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { index ->
                Box(
                    Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (index < step) OyoCss.primary else Color(0xFFDDE4EE)),
                )
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        Text(subtitle, fontSize = 13.5.sp, color = OyoCss.mutedForeground)
    }
}

@Composable
private fun WelcomeStep(onNew: () -> Unit, onExisting: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("OYO", fontSize = 62.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
        Text("Business OS", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
        Spacer(Modifier.height(22.dp))
        Text("منظومة أويو للأعمال", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        Text(
            "سوق واحد يجمع العميل والتاجر والمحل، بهوية واحدة: رقم هاتفك.",
            fontSize = 14.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WelcomeFeature("سندات وفواتير", "receipt", Modifier.weight(1f))
            WelcomeFeature("إشعارات فورية", "bell", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WelcomeFeature("نسخ احتياطي آمن", "backup", Modifier.weight(1f))
            WelcomeFeature("مزامنة تلقائية", "cloud", Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        BigButton(onNew) { Text("إنشاء حساب جديد", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        BigButton(onExisting, variant = OyoButtonVariant.Outline) {
            Text("لدي حساب — تسجيل الدخول", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("رقم هاتفك هو معرّفك الوحيد في منصة أويو", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
    }
}

@Composable
private fun WelcomeFeature(label: String, icon: String, modifier: Modifier = Modifier) {
    Panel(modifier) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
            Glyph(icon, OyoCss.primary, Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}

@Composable
private fun OnboardingField(
    label: String, value: String, onChange: (String) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, prefix: String? = null,
    placeholder: String = "", phone: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card)
                .border(1.2.dp, OyoCss.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (prefix != null) Text(prefix, fontSize = 15.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, fontSize = 15.sp, color = OyoCss.mutedForeground)
                }
                BasicTextField(
                    value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = OyoCss.foreground, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(OyoCss.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = if (phone) KeyboardType.Phone else KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PickerField(label: String, value: String, placeholder: String, modifier: Modifier = Modifier,
                        enabled: Boolean = true, onClick: () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card)
                .border(1.2.dp, OyoCss.border, RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value.ifBlank { placeholder }, modifier = Modifier.weight(1f),
                fontSize = 15.sp, fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                color = if (value.isBlank()) OyoCss.mutedForeground else OyoCss.foreground, maxLines = 1,
            )
            Glyph("chevronDown", if (enabled) OyoCss.mutedForeground else OyoCss.border, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CountryField() {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OyoCss.card)
            .border(1.2.dp, OyoCss.border, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(34.dp).height(24.dp).clip(RoundedCornerShape(4.dp)),
        ) {
            Box(Modifier.fillMaxWidth().height(8.dp).background(Color(0xFFCE1126)))
            Box(Modifier.fillMaxWidth().height(8.dp).padding(top = 8.dp).background(Color.White))
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.fillMaxWidth().height(8.dp).background(Color.Black))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("الدولة", fontSize = 12.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
            Text("اليمن", fontSize = 15.sp, color = OyoCss.foreground, fontWeight = FontWeight.SemiBold)
        }
        Row(
            Modifier.clip(OyoRadius.pillShape).background(OyoCss.secondary).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Glyph("lock", OyoCss.mutedForeground, Modifier.size(12.dp))
            Text("مثبت", fontSize = 11.sp, color = OyoCss.mutedForeground, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun KindSelector(kind: String, enabled: Boolean, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OyoCss.secondary).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf("shop" to "نشاط تجاري", "personal" to "فرد").forEach { (id, label) ->
            val on = kind == id
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(15.dp))
                    .background(if (on) OyoCss.card else Color.Transparent)
                    .then(if (on) Modifier.border(1.5.dp, OyoCss.primary, RoundedCornerShape(15.dp)) else Modifier)
                    .clickable(enabled = enabled, role = Role.Button) { onSelect(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (on) OyoCss.primaryDeep else OyoCss.mutedForeground)
            }
        }
    }
}

@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(20.dp)).background(OyoCss.card)
            .border(1.2.dp, OyoCss.border, RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text("G", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4285F4))
        Spacer(Modifier.width(10.dp))
        Text("المتابعة باستخدام Google", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}

@Composable
private fun HintCard(icon: String, text: String) {
    Panel(Modifier.fillMaxWidth(), color = OyoCss.primarySoft) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glyph(icon, OyoCss.primaryStrong, Modifier.size(18.dp))
            Text(text, fontSize = 12.5.sp, color = OyoCss.primaryDeep)
        }
    }
}

@Composable
private fun LinkCard(badge: String, tone: String, label: String, title: String, subtitle: String, pill: String) {
    val ok = tone == "ok"
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (ok) OyoCss.successSoft else OyoCss.secondary),
                contentAlignment = Alignment.Center,
            ) {
                Text(badge, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = if (ok) OyoCss.success else OyoCss.mutedForeground)
            }
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 11.sp, color = OyoCss.mutedForeground)
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1)
                Text(subtitle, fontSize = 11.5.sp, color = OyoCss.mutedForeground, maxLines = 2)
            }
            Box(
                Modifier.clip(OyoRadius.pillShape).background(if (ok) OyoCss.successSoft else OyoCss.secondary)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(pill, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (ok) OyoCss.success else OyoCss.mutedForeground)
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, last: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, fontSize = 11.5.sp, color = OyoCss.mutedForeground)
        Text(value, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
    if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(OyoCss.muted))
}

@Composable
private fun CenterTextButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primary)
    }
}
