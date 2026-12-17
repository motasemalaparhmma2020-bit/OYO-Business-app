package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.DemoRole
import com.oyoplast.myoyobusinessapp.data.BusinessAction
import com.oyoplast.myoyobusinessapp.data.PersonalRepository
import com.oyoplast.myoyobusinessapp.data.PersonalStoreSession
import com.oyoplast.myoyobusinessapp.ui.screens.*
import com.oyoplast.myoyobusinessapp.ui.theme.*
import kotlin.time.Clock
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

enum class AppMode { NONE, BUSINESS, PERSONAL }

/** Time-based greeting; the device clock is offset to Yemen time (UTC+3) like the rest of the app. */
private fun oyoGreeting(): String {
    val hour = (((Clock.System.now().toEpochMilliseconds() / 3_600_000L) + 3L) % 24L).toInt()
    return when (hour) {
        in 5..11 -> "صباح الخير"
        in 12..16 -> "طاب نهارك"
        in 17..21 -> "مساء الخير"
        else -> "أهلًا بك"
    }
}

@Composable
fun MainAppScreen(storage: BusinessStore? = null, personalStorage: BusinessStore? = null,
    personalSession: PersonalStoreSession? = null, personalStorageFailed: Boolean = false,
    books: com.oyoplast.myoyobusinessapp.data.DeviceBooks? = null, retryWeb: (() -> Unit)? = null) {
    var active by remember { mutableStateOf(runCatching { books?.last() }.getOrNull()) }
    var appMode by remember { mutableStateOf(when(active) {
        null -> AppMode.NONE
        "personal" -> AppMode.PERSONAL
        else -> AppMode.BUSINESS
    }) }
    var retryExtra by remember { mutableStateOf(0) }
    var retryShop by remember { mutableStateOf(0) }
    var retryPerson by remember { mutableStateOf(0) }
    val primary = remember(storage, retryShop) { runCatching { BusinessRepository(storage) }.getOrNull() }
    val personalResult = remember(personalStorage, personalSession, personalStorageFailed, retryPerson) { runCatching {
        check(!personalStorageFailed) { "Personal storage unavailable" }
        if (personalSession != null) PersonalRepository.openAsync(personalSession) else PersonalRepository(personalStorage)
    } }
    val call=postingReader()
    val launch=connectLauncher()
    var binding by remember { mutableStateOf("") }
    var ticket by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var warning by remember { mutableStateOf("") }
    var enroll by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit) {
        binding=runCatching { call("device|read|owner") }.getOrDefault("error")
        if(binding!="none") primary?.applyVerifiedRole(DemoRole.OBSERVER)
    }
    fun lock() {
        ticket=""
        primary?.applyVerifiedRole(DemoRole.OBSERVER)
        appMode=AppMode.NONE
    }
    LaunchedEffect(ticket) {
        while(ticket.isNotEmpty()){
            kotlinx.coroutines.delay(15000)
            val active=ticket
            val reply=try { call(active.substringAfterLast('|')+"|access|status") }
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(_:Exception){null}
            if(ticket==active && reply!=active){lock();warning="انتهت الصلاحية أو تعذر التحقق منها";break}
        }
    }
    if(binding.isEmpty()){Text("فحص إعدادات الجهاز…");return}
    if(binding!="none" && primary==null) {
        OyoTheme { Button({retryShop++}) { Text("تعذّر فتح دفتر الجهاز المرتبط. إعادة المحاولة") } }
        return
    }
    if((binding!="none" && ticket.isEmpty()) || enroll){
        OyoTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                    Text(if(enroll)"ربط هذا الجهاز بالمالك" else "الدخول إلى جهاز النشاط")
                    Text(if(enroll)"احفظ نسخة احتياطية أولًا. سيرتبط الدفتر الحالي بهذا المالك. ستحتاج إلى اتصال ورمز من حسابه أو حساب موظف مفوض عند فتح الجهاز. لا تستخدم حسابًا مشتركًا."
                        else "استخرج رمزًا على هاتفك الخاص من فريق النشاط في Connect بعد تسجيل جديد. لا تترك حساب المالك مفتوحًا على جهاز الموظفين.")
                    if(launch!=null && enroll) TextButton(onClick=launch){ Text("OYO Connect") }
                    OutlinedTextField(input,{input=it.trim().take(64)},singleLine=true,
                        visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        label={Text("رمز دخول جهاز المحل")})
                    Text(if(binding=="error")"تعذر فتح إعدادات الجهاز" else warning)
                    Button(enabled=!busy && binding!="error" && Regex("[a-f0-9]{64}").matches(input),onClick={
                        busy=true
                        scope.launch {
                            try{
                                val response=call("$input|access|claim")
                                val fields=response.split('|')
                                require(fields.size==3 && Regex("[a-f0-9-]{36}").matches(fields[1]))
                                val role=when(fields[0]){
                                    "owner"-> DemoRole.OWNER
                                    "cashier"-> DemoRole.CASHIER
                                    "purchaser"-> DemoRole.PURCHASER
                                    "observer"-> DemoRole.OBSERVER
                                    else -> error("role")
                                }
                                if(enroll){
                                    require(role==DemoRole.OWNER)
                                    require(call("device|save|owner|"+fields[1])=="ok")
                                    binding=fields[1]
                                }
                                require(fields[1]==binding)
                                requireNotNull(primary).applyVerifiedRole(role)
                                active="business"
                                ticket=response
                                enroll=false
                                warning=""
                                appMode=AppMode.BUSINESS
                            }catch(e:kotlinx.coroutines.CancellationException){throw e}
                            catch(_:Exception){warning="تعذر التحقق. راجع المالك والرمز والاتصال."}
                            finally{input="";busy=false}
                        }
                    }) { Text(if(enroll)"تأكيد ربط الجهاز" else "دخول") }
                    if(enroll) TextButton(enabled=!busy,onClick={enroll=false;input=""}){Text("إلغاء")}
                }
            }
        }
        return
    }
    val personalLink = remember { BookLink() }
    val businessLink = remember { BookLink() }
    if (primary!=null && primary.demoRole==DemoRole.OWNER) {
        SyncRunner(primary, personalResult.getOrNull(), personalLink.session, personalLink.message, "personal")
        SyncRunner(primary, personalResult.getOrNull(), businessLink.session, businessLink.message, "business")
    }
    var selectedTab by remember { mutableStateOf(0) }
    var showRole by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    val additional = active?.takeIf { it.startsWith("shop_") && binding=="none" }
    val extraRepo = remember(additional, retryExtra, books) {
        additional?.let { id -> runCatching { BusinessRepository(requireNotNull(books).shop(id)) }.getOrNull() }
    }
    val person = personalResult.getOrNull()
    val repository = if(additional==null) primary else extraRepo
    val shopName = if(additional==null) "أويو للأعمال" else remember(additional,books) {
        runCatching { books?.names()?.firstOrNull { it.startsWith("$additional:") }?.substringAfter(':') }
            .getOrNull() ?: "المحل"
    }
    var previousBook by remember { mutableStateOf<String?>(null) }
    val ready = when(appMode) {
        AppMode.PERSONAL -> person!=null && !person.needsSetup
        AppMode.BUSINESS -> repository!=null
        else -> false
    }
    var preferenceFailed by remember { mutableStateOf(false) }
    LaunchedEffect(active,ready,binding) {
        if(ready && binding=="none") active?.let { id ->
            preferenceFailed=runCatching { books?.select(id) }.isFailure
        }
    }
    var cartOpen by remember { mutableStateOf(false) }
    var pendingTab by remember { mutableStateOf<Int?>(null) }
    var quickAdd by remember { mutableStateOf(false) }
    OyoTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = OyoBackdrop
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if(preferenceFailed) AlertDialog(onDismissRequest={preferenceFailed=false},
                    text={Text("تعذّر تذكّر الحساب على الجهاز. يمكنك متابعة العمل.")},
                    confirmButton={TextButton({preferenceFailed=false}) {Text("حسنًا")}})
                when (appMode) {
                    AppMode.NONE -> ModeSelectionScreen(active,person?.profile?.name.orEmpty(),
                        books.takeIf { binding=="none" }) { id ->
                        previousBook=active?.takeUnless { it=="personal" }
                        active=id
                        selectedTab=0
                        showBackup=false
                        appMode=if(id=="personal") AppMode.PERSONAL else AppMode.BUSINESS
                    }
                    AppMode.PERSONAL -> {
                        if(person==null) AccountFailure("أويو للأفراد",{
                            if(retryWeb!=null) retryWeb() else retryPerson++
                        },{appMode=AppMode.NONE})
                        else if (person.needsSetup) PersonalSetupScreen(person) {
                            active=previousBook
                            appMode=AppMode.NONE
                        }
                        else PersonalFinanceScreen(person,services=if(primary==null) null else {
                            { OyoTools(primary,person,personalLink,true) }
                        }) { appMode=AppMode.NONE }
                    }
                    AppMode.BUSINESS -> if(repository==null) {
                        AccountFailure(shopName,{ if(additional==null) retryShop++ else retryExtra++ },{ appMode=AppMode.NONE })
                    } else key(active) {
                        val staff=binding!="none" && repository.demoRole!=DemoRole.OWNER
                        val allowed=when(repository.demoRole){
                            DemoRole.CASHIER -> listOf(1)
                            DemoRole.PURCHASER -> listOf(3)
                            DemoRole.OBSERVER -> listOf(5)
                            else -> (0..16).toList()
                        }
                        val tab=selectedTab.takeIf { it in allowed } ?: allowed.first()
                        val titles=listOf("ملخص النشاط","نقطة البيع","المخزون","فاتورة شراء","العملاء والموردون","التقارير","حسابي","الصناديق والمحافظ","الفواتير والمرتجعات","سجل الحركات","التنبيهات","فواتير المبيعات","فواتير المشتريات","سند قبض","سند صرف","خدمات أويو","العملات")
                        val nav=listOf(OyoTab(0,"الرئيسية","home"),OyoTab(1,"البيع","cart"),OyoTab(2,"المخزون","box"),
                            OyoTab(5,"التقارير","chart"),OyoTab(6,"حسابي","person"))
                        val empty=repository.products.filter { it.stockQuantity==0.0 }
                        fun open(next:Int){
                            if(next !in allowed)return
                            if(next!=1 && cartOpen) { pendingTab=next; return }
                            showBackup=false;selectedTab=next
                        }
                        val greeting = remember { oyoGreeting() }
                        Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.TopCenter) {
                            Column(Modifier.widthIn(max=480.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                                // The selling flow owns its blue header, exactly like the reference.
                                if (tab != 1) OyoHeader(
                                    title = when { showBackup -> "النسخ الاحتياطي"; tab == 0 -> greeting; else -> titles[tab] },
                                    subtitle = shopName,
                                    alerts = !staff && empty.isNotEmpty(),
                                    tag = "business-header-action",
                                    actionIcon = if (staff) "gear" else "bell",
                                    actionName = if (staff) "صلاحيات الجهاز" else "التنبيهات",
                                    onAction = { if (staff) showRole = true else open(10) },
                                    onSupport = if (staff) null else ({ open(15) }),
                                    extra = if (tab == 0 && !showBackup) ({
                                        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OyoPill(
                                                if (businessLink.message.value.isBlank()) "حفظ محلي" else businessLink.message.value,
                                                if (businessLink.message.value.contains("تعذر") || businessLink.message.value.contains("متوقفة")) OyoTone.Warning else OyoTone.Info,
                                                "cloud", Modifier.weight(1f, fill = false))
                                            Spacer(Modifier.weight(1f))
                                            Row(Modifier.clip(OyoRadius.pillShape).background(Color.White)
                                                .clickable(role = Role.Button) { open(6) }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Glyph("store", OyoPrimaryDeep, Modifier.size(14.dp))
                                                Text(shopName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.widthIn(max = 130.dp))
                                                Glyph("chevronDown", Muted, Modifier.size(14.dp))
                                            }
                                        }
                                    }) else null
                                )
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    if(showBackup && repository.canPerform(BusinessAction.BACKUP)){
                                        EncryptedBusinessBackup(repository){showBackup=false}
                                    }else when(tab){
                                        0 -> DashboardScreen(repository,::open)
                                        1 -> PosScreen(repository) { cartOpen=it }
                                        2 -> InventoryScreen(repository)
                                        3 -> PurchasesScreen(repository,if(staff)null else ({open(4)}),if(staff)null else ({open(2)}))
                                        4 -> CustomersSuppliersScreen(repository)
                                        13,14 -> CustomersSuppliersScreen(repository,if(tab==13)1 else 2)
                                        15 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp)){
                                            if(additional==null) OyoTools(repository,null,businessLink,false) else Text("محل محلي مستقل • المزامنة للمحل الرئيسي فقط")
                                            Panel(Modifier.fillMaxWidth()){
                                                MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showBackup=true})
                                                HorizontalDivider()
                                                if(additional==null) MenuRow("صلاحيات الجهاز","gear",{showRole=true})
                                            }
                                            TextButton({open(0)}){ Text("العودة للرئيسية") }
                                        }
                                        5 -> ReportsScreen(repository)
                                        6 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp),
                                            verticalArrangement=Arrangement.spacedBy(10.dp)){
                                            Panel(Modifier.fillMaxWidth()){
                                                if(additional==null) MenuRow("صلاحيات الجهاز","gear",{showRole=true},if(binding=="none")"دفتر محلي • ربط جهاز المحل" else repository.demoRole.title)
                                                HorizontalDivider()
                                                MenuRow("تغيير الحساب","person",{appMode=AppMode.NONE})
                                                if(binding!="none") MenuRow("قفل الجهاز","gear",{lock()})
                                            }
                                            Panel(Modifier.fillMaxWidth()){
                                                MenuRow("المشتريات","cart",{open(3)})
                                                MenuRow("العملاء والموردون والسندات","hand",{open(4)})
                                                MenuRow("الفواتير والمرتجعات","receipt",{open(8)})
                                                MenuRow("الصناديق والمحافظ","wallet",{open(7)})
                                                MenuRow("العملات","coins",{open(16)})
                                                MenuRow("سجل الحركات","chart",{open(9)})
                                                MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showBackup=true})
                                            }
                                            if(additional==null) OyoTools(repository,null,businessLink,false) else Text("محل محلي مستقل • المزامنة للمحل الرئيسي فقط")
                                        }
                                        16 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp),
                                            verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                            TextButton({open(6)}) { Text("رجوع") }
                                            CurrencyManagement(repository.currencyCatalog,repository.currencyLinks(),
                                                repository.hasDurableStore && repository.demoRole==DemoRole.OWNER,
                                                { definition -> repository.addCurrency(definition) },
                                                { code,rate -> repository.updateCurrencyRate(code,rate) },
                                                repository.currencyCash,true,repository.hasDurableStore&&repository.canPerform(BusinessAction.FUNDS),
                                                { id,code,kind,amount,note -> repository.postCurrencyCash(id,code,kind,amount,note) },
                                                initialTab=2,onBase={open(7)})
                                        }
                                        7 -> CashStatementScreen(repository){open(0)}
                                        8,11,12 -> InvoiceControlsScreen(repository,when(tab){
                                            11 -> InvoiceGroup.SALES
                                            12 -> InvoiceGroup.PURCHASES
                                            else -> InvoiceGroup.ALL
                                        }){open(0)}
                                        9 -> JournalList(repository)
                                        10 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp)){
                                            Panel(Modifier.fillMaxWidth()){
                                                Heading("تنبيهات المخزون")
                                                if(empty.isEmpty())Text("لا توجد أصناف نافدة.",color=Muted)
                                                empty.forEach { p -> MenuRow(p.name,"box",{open(2)},"نفد المخزون") }
                                                if(launch!=null)MenuRow("إشعارات OYO Connect","bell",launch)
                                            }
                                        }
                                    }
                                }
                                if(staff){
                                    TextButton({lock()},Modifier.fillMaxWidth()){Text("قفل الجهاز • "+repository.demoRole.title)}
                                }else OyoNavigation(nav,when{
                                    showBackup -> 6
                                    tab==15 || tab==16 -> 6
                                    tab in listOf(3,4,13,14) -> 0
                                    tab in listOf(7,8,9,10,11,12) -> 0
                                    else -> tab
                                },"business",{ open(it) }, onQuickAdd = if (staff) null else ({ quickAdd = true }))
                            }
                        }
                        pendingTab?.let { next ->
                            AlertDialog(onDismissRequest={pendingTab=null},title={Text("لديك سلة مفتوحة")},
                                text={Text("أكمل البيع أو ألغِ السلة قبل المغادرة.")},
                                confirmButton={TextButton({pendingTab=null}){Text("متابعة البيع")}},
                                dismissButton={TextButton({pendingTab=null;cartOpen=false;open(next)}){Text("إلغاء السلة والمغادرة")}})
                        }
                        if (quickAdd) OyoSheet(onDismiss = { quickAdd = false }, title = "العمليات السريعة") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Triple("فاتورة بيع", "cart", 1),
                                    Triple("فاتورة شراء", "receipt", 3),
                                    Triple("سند قبض", "hand", 13),
                                    Triple("سند صرف", "transfer", 14),
                                    Triple("إضافة منتج", "box", 2),
                                    Triple("جرد المخزون", "list", 2),
                                    Triple("عميل أو مورد", "person", 4),
                                    Triple("الصناديق", "coins", 7),
                                    Triple("التقارير", "chart", 5)
                                ).chunked(3).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { (label, icon, target) ->
                                            ServiceTile(icon, label, { quickAdd = false; open(target) },
                                                compact = true, modifier = Modifier.weight(1f))
                                        }
                                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        if (showRole) {
                            AlertDialog(onDismissRequest = { showRole = false },
                                title = { Text("صلاحيات الجهاز") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if(binding=="none"){
                                            Text("دفتر محلي غير مقفل. اربطه قبل تسليم الجهاز لموظف.")
                                            TextButton(onClick={enroll=true;showRole=false}){ Text("ربط جهاز المحل بالمالك") }
                                        }else {
                                            Text(repository.demoRole.title)
                                            TextButton(onClick={showRole=false;lock()}) { Text("قفل الجهاز") }
                                        }
                                        if (repository.canPerform(BusinessAction.BACKUP)) {
                                            OutlinedButton(onClick = { showRole = false; showBackup = true }) { Text("النسخ الاحتياطي والاستعادة") }
                                        }
                                    }
                                },
                                confirmButton = { TextButton(onClick = { showRole = false }) { Text("إغلاق") } })
                        }
                    }
                }
                }
                }
            }
        }
    }
}
