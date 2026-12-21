package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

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
    // Showcase mode: seeded in-memory ledger used for design review and visual comparison.
    var demoShowcase by remember { mutableStateOf(false) }
    // Reference startup screen (splash.tsx): brand, modules, progress, then the normal flow.
    var splashDone by remember { mutableStateOf(false) }
    val demoRepository = remember { com.oyoplast.myoyobusinessapp.data.DemoShowcase.build() }
    val primary = remember(storage, retryShop) { runCatching { BusinessRepository(storage) }.getOrNull() }
    val personalResult = remember(personalStorage, personalSession, personalStorageFailed, retryPerson) { runCatching {
        check(!personalStorageFailed) { "Personal storage unavailable" }
        if (personalSession != null) PersonalRepository.openAsync(personalSession) else PersonalRepository(personalStorage)
    } }
    var exchangePage by remember { mutableStateOf<String?>(null) }
    val inboxRequest = LocalOyoInboxRequest.current
    var binding by remember { mutableStateOf("") }
    // OYO-SYNC-01: phone is a search identity, not proof of account ownership.
    // Saved device links are read for automatic sync only; there is no manual
    // activation code or password gate any more. Previously bound devices open
    // straight into their local book, and unbound devices use the normal chooser.
    val call=postingReader()
    LaunchedEffect(Unit) {
        binding=runCatching { call("device|read|owner") }.getOrDefault("none")
        // OYO-SYNC-01: a saved phone link never grants OWNER. Trial devices stay
        // read-only; ownership is not proven by a phone number or a saved link.
        if(binding!="none") primary?.applyVerifiedRole(DemoRole.OBSERVER)
    }
    fun lock() {
        binding="none"
        primary?.applyVerifiedRole(DemoRole.OBSERVER)
        appMode=AppMode.NONE
    }
    if(binding.isEmpty()){Text("فحص إعدادات الجهاز");return}
    if(binding!="none" && primary==null) {
        OyoTheme { Button({retryShop++}) { Text("تعذّر فتح دفتر الجهاز المرتبط. إعادة المحاولة") } }
        return
    }
    val personalLink = remember { BookLink() }
    val businessLink = remember { BookLink() }
    var selectedTab by remember { mutableStateOf(0) }
    var showRole by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    val additional = active?.takeIf { it.startsWith("shop_") && binding=="none" }
    val extraRepo = remember(additional, retryExtra, books) {
        additional?.let { id -> runCatching { BusinessRepository(requireNotNull(books).shop(id)) }.getOrNull() }
    }
    val person = personalResult.getOrNull()
    val repository = if (demoShowcase) (demoRepository ?: primary) else if(additional==null) primary else extraRepo
    val shopName = if(additional==null) "أويو للأعمال" else remember(additional,books) {
        runCatching { books?.names()?.firstOrNull { it.startsWith("$additional:") }?.substringAfter(':') }
            .getOrNull() ?: "المحل"
    }
    // Keep independent local books isolated; old code-based sessions are not started.
    if (!demoShowcase && appMode==AppMode.PERSONAL && person!=null) {
        ConnectBookRunner(null,person,books,personalLink,"personal")
    }
    if (!demoShowcase && appMode==AppMode.BUSINESS && additional==null && primary!=null) {
        ConnectBookRunner(primary,null,books,businessLink,"business")
    }
    // Cloud backups are independent of Connect and run only on durable real books.
    val googleDrive = LocalGoogleDriveBackup.current
    if (googleDrive != null && !demoShowcase && appMode == AppMode.PERSONAL && person != null &&
        (personalStorage != null || personalSession != null)) {
        val driveBook = remember(person) { personalDriveBook(person) }
        googleDrive.Auto(driveBook)
    }
    if (googleDrive != null && !demoShowcase && appMode == AppMode.BUSINESS && additional == null && primary != null && storage != null) {
        val driveBook = remember(primary) { businessDriveBook(primary) }
        googleDrive.Auto(driveBook)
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
    LaunchedEffect(inboxRequest, binding) {
        if (inboxRequest > 0 && binding == "none" && !cartOpen) exchangePage = "inbox"
    }
    val openExchange: (String) -> Unit = { page ->
        if (!demoShowcase && binding == "none" && !cartOpen && additional == null) exchangePage = page
    }
    var quickAdd by remember { mutableStateOf(false) }
    var serviceSaveFailed by remember { mutableStateOf(false) }
    var homeServiceIds by remember { mutableStateOf(DefaultHomeServiceIds) }
    LaunchedEffect(active, books) {
        homeServiceIds = parseHomeServiceIds(runCatching { books?.setting("home.services.$active") }.getOrNull())
    }
    OyoTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalExchangeNavigation provides openExchange) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = OyoBackdrop
            ) {
                if (!splashDone) OyoSplashScreen { splashDone = true } else
                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if(preferenceFailed) AlertDialog(onDismissRequest={preferenceFailed=false},
                    text={Text("تعذّر تذكّر الحساب على الجهاز. يمكنك متابعة العمل.")},
                    confirmButton={TextButton({preferenceFailed=false}) {Text("حسنًا")}})
                if(exchangePage != null && binding=="none" && !demoShowcase) {
                    OyoExchangeScreen(exchangePage.orEmpty(), person?.profile?.name.orEmpty(), person?.profile?.phone.orEmpty(),
                        if(appMode==AppMode.BUSINESS)"shop" else "personal", close={exchangePage=null})
                } else when (appMode) {
                    AppMode.NONE -> ModeSelectionScreen(active,person?.profile?.name.orEmpty(),
                        books.takeIf { binding=="none" }, onDemo = { demoShowcase = true; previousBook = active; active = "demo"; selectedTab = 0; showBackup = false; appMode = AppMode.BUSINESS }) { id ->
                        demoShowcase=false; previousBook=active?.takeUnless { it=="personal" }
                        active=id
                        selectedTab=0
                        showBackup=false
                        appMode=if(id=="personal") AppMode.PERSONAL else AppMode.BUSINESS
                    }
                    AppMode.PERSONAL -> {
                        if(person==null) AccountFailure("أويو للأفراد",{
                            if(retryWeb!=null) retryWeb() else retryPerson++
                        },{appMode=AppMode.NONE})
                        else if (person.needsSetup) {
                            var restoring by remember { mutableStateOf(false) }
                            if (restoring && googleDrive != null) {
                                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("استعادة حساب أويو", style = MaterialTheme.typography.titleLarge)
                                    val driveBook = remember(person) { personalDriveBook(person) }
                                    googleDrive.Controls(driveBook, restoreOnly = true)
                                    TextButton(onClick = { restoring = false }) { Text("رجوع") }
                                }
                            } else Column(Modifier.fillMaxSize()) {
                                if (googleDrive != null) TextButton(onClick = { restoring = true }) { Text("استعادة حساب من Google Drive") }
                                PersonalSetupScreen(person) {
                                    active="personal"
                                    appMode=AppMode.PERSONAL
                                    if(binding=="none" && !demoShowcase) exchangePage="all"
                                }
                            }
                        }
                        else PersonalFinanceScreen(person,services=if(primary==null) null else {
                            { OyoTools(primary,person,personalLink,true,books) }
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
                            else -> (0..21).toList()
                        }
                        val tab=selectedTab.takeIf { it in allowed } ?: allowed.first()
                        val titles=listOf("ملخص النشاط","نقطة البيع","المخزون","فاتورة شراء","العملاء والموردون","التقارير","حسابي","الصناديق والمحافظ","الفواتير والمرتجعات","سجل الحركات","التنبيهات","فواتير المبيعات","فواتير المشتريات","سند قبض","سند صرف","خدمات أويو","العملات","تخصيص الخدمات","مساعد أويو","فاتورة بيع","فاتورة شراء","البحث عن الأصناف")
                        val nav=listOf(OyoTab(0,"الرئيسية","home"),OyoTab(1,"المبيعات","cart"),OyoTab(2,"المخزون","boxes"),
                            OyoTab(5,"التقارير","chart"),OyoTab(6,"المزيد","more"))
                        val stockAlerts=repository.products.filter { it.stockQuantity<=it.minimumStock }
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
                                    alerts = !staff && stockAlerts.isNotEmpty(),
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
                                            // The status is supplied by BookLink above; do not hard-code sync state here.
                                            Row(Modifier.clip(OyoRadius.pillShape)
                                                .clickable(role = Role.Button) { open(6) }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(shopName,
                                                    fontSize = 12.sp, color = OyoCss.mutedForeground,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.widthIn(max = 210.dp))
                                                Glyph("chevronDown", OyoCss.mutedForeground, Modifier.size(12.dp))
                                            }
                                        }
                                    }) else null
                                )
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    if(showBackup && repository.canPerform(BusinessAction.BACKUP)){
                                        EncryptedBusinessBackup(repository, cloudAvailable = !demoShowcase && additional == null && storage != null){showBackup=false}
                                    }else when(tab){
                                        0 -> Column(Modifier.fillMaxSize()) {
                                            if (!staff && !demoShowcase && additional==null && binding=="none") {
                                                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                                    Button(onClick={openExchange("send")},modifier=Modifier.weight(1f)){Text("إرسال سند أو فاتورة")}
                                                    OutlinedButton(onClick={openExchange("inbox")},modifier=Modifier.weight(1f)){Text("الوارد")}
                                                }
                                            }
                                            Box(Modifier.weight(1f)){DashboardScreen(repository,::open,homeServiceIds,
                                                if (books == null) null else ({ open(17) }))}
                                        }
                                        1 -> PosScreen(repository) { cartOpen=it }
                                        2 -> InventoryScreen(repository)
                                        3 -> PurchasesScreen(repository,if(staff)null else ({open(4)}),if(staff)null else ({open(2)}))
                                        4 -> CustomersSuppliersScreen(repository)
                                        13,14 -> CustomersSuppliersScreen(repository,if(tab==13)1 else 2)
                                        15 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp)){
                                            OyoServicesDirectory(::open)
                                            if(additional==null) OyoTools(repository,null,businessLink,false,books) else Text("محل محلي مستقل • المزامنة للمحل الرئيسي فقط")
                                            Panel(Modifier.fillMaxWidth()){
                                                MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showBackup=true})
                                                HorizontalDivider()
                                                if(additional==null) MenuRow("صلاحيات الجهاز","gear",{showRole=true})
                                            }
                                            TextButton({open(0)}){ Text("العودة للرئيسية") }
                                        }
                                        5 -> ReportsScreen(repository)
                                        6 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp, vertical=6.dp),
                                            verticalArrangement=Arrangement.spacedBy(12.dp)){
                                            // Reference account/sections grid (sections.tsx:46-61): 2-col cards with
                                            // 44dp primary-soft rounded-xl icon + bold title + muted hint.
                                            Text("الوصول السريع إلى جميع أقسام النظام", fontSize = 14.sp, color = OyoCss.mutedForeground)
                                            val sectionCards = listOf(
                                                Triple("العمليات السريعة", "ابدأ عملية جديدة خلال ثوانٍ", "grid" to { open(22) }),
                                                Triple("نقطة البيع", "بيع سريع وإصدار الفواتير", "cart" to { open(1) }),
                                                Triple("المخزون", "الكميات والجرد", "boxes" to { open(2) }),
                                                Triple("المشتريات", "فواتير الشراء والموردون", "receipt" to { open(3) }),
                                                Triple("العملاء والموردون", "الحسابات والديون والسندات", "people" to { open(4) }),
                                                Triple("الصناديق والمحافظ", "الصندوق والبنك والتحويلات", "wallet" to { open(7) }),
                                                Triple("الفواتير والمرتجعات", "البحث وإدارة الفترات", "doc" to { open(8) }),
                                                Triple("سجل الحركات", "دفتر اليومية والقيود", "chart" to { open(9) }),
                                                Triple("العملات", "إدارة العملات وأسعار الصرف", "coins" to { open(16) }),
                                                Triple("التقارير", "قائمة الدخل والمركز المالي", "report" to { open(5) }),
                                                Triple("كافة الخدمات", "دليل الخدمات الكامل", "grid" to { open(15) }),
                                                Triple("فاتورة بيع", "تكوين ومعاينة فاتورة بيع", "receipt" to { open(19) }),
                                                Triple("فاتورة شراء", "تكوين ومعاينة فاتورة شراء", "box" to { open(20) }),
                                                Triple("البحث عن الأصناف", "بحث وترتيب الأصناف", "search" to { open(21) }),
                                                Triple("مساعد أويو", "محادثات OYO AI", "support" to { open(18) }),
                                                Triple("النسخ الاحتياطي", "نسخ واستعادة البيانات", "cloud" to { showBackup = true }),
                                                Triple("تغيير الحساب", "التبديل بين الأفراد والأعمال", "transfer" to { appMode = AppMode.NONE }),
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                sectionCards.chunked(2).forEach { row ->
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                        row.forEach { (title, hint, action) ->
                                                            Column(
                                                                Modifier.weight(1f)
                                                                    .oyoCard(OyoRadius.cardShape)
                                                                    .clickable(role = Role.Button, onClick = action.second)
                                                                    .padding(14.dp),
                                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                            ) {
                                                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                                                    .background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                                                                    Glyph(action.first, OyoCss.primary, Modifier.size(24.dp))
                                                                }
                                                                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                                                    color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                                Text(hint, fontSize = 12.sp, color = OyoCss.mutedForeground,
                                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            }
                                                        }
                                                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                                                    }
                                                }
                                            }
                                            Panel(Modifier.fillMaxWidth()){
                                                if(additional==null) MenuRow("صلاحيات الجهاز","gear",{showRole=true},if(binding=="none")"دفتر محلي • ربط جهاز المحل" else repository.demoRole.title)
                                                if(binding!="none") {
                                                    HorizontalDivider(color = OyoCss.border)
                                                    MenuRow("قفل الجهاز","gear",{lock()})
                                                }
                                            }
                                            if(additional==null) OyoTools(repository,null,businessLink,false,books) else Text("محل محلي مستقل • المزامنة للمحل الرئيسي فقط")
                                            Spacer(Modifier.height(8.dp))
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
                                        17 -> OyoHomeServicesCustomizer(
                                            selected = homeServiceIds,
                                            saveFailed = serviceSaveFailed,
                                            onSelectionChanged = {
                                                homeServiceIds = it
                                                serviceSaveFailed = false
                                            },
                                            onSave = {
                                                val saved = books?.let {
                                                    runCatching {
                                                        it.saveSetting("home.services.$active", homeServiceIds.joinToString(","))
                                                    }.isSuccess
                                                } ?: false
                                                serviceSaveFailed = !saved
                                                if (saved) open(0)
                                            },
                                            onReset = {
                                                homeServiceIds = DefaultHomeServiceIds
                                                serviceSaveFailed = false
                                            },
                                        )
                                        18 -> SupportScreen { open(6) }
                                        19 -> InvoiceDraftScreen(repository, sale = true) { open(6) }
                                        20 -> InvoiceDraftScreen(repository, sale = false) { open(6) }
                                        21 -> ProductSearchScreen(repository, { open(6) }) { open(1) }
                                        22 -> QuickOperationsScreen(repository, ::open)
                                        23 -> SectionsScreen(::open)
                                        7 -> CashStatementScreen(repository){open(0)}
                                        8,11,12 -> InvoiceControlsScreen(repository,when(tab){
                                            11 -> InvoiceGroup.SALES
                                            12 -> InvoiceGroup.PURCHASES
                                            else -> InvoiceGroup.ALL
                                        }){open(0)}
                                        9 -> JournalList(repository)
                                        10 -> {
                                            var noticeFilter by remember { mutableStateOf("all") }
                                            var noticeSheet by remember { mutableStateOf(false) }
                                            var readProductIds by remember { mutableStateOf(setOf<String>()) }
                                            val filterLabels = listOf("all" to "جميع الإشعارات", "unread" to "غير المقروءة", "out" to "نفد المخزون", "low" to "مخزون منخفض")
                                            val unreadCount = stockAlerts.count { it.id !in readProductIds }
                                            val shownAlerts = stockAlerts.filter { p ->
                                                when (noticeFilter) {
                                                    "unread" -> p.id !in readProductIds
                                                    "out" -> p.stockQuantity <= 0.0
                                                    "low" -> p.stockQuantity > 0.0
                                                    else -> true
                                                }
                                            }
                                            Column(
                                                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                // Reference toolbar (notifications.tsx:55-74): filter dropdown + mark-all-read button.
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(
                                                        Modifier.weight(1f).height(44.dp)
                                                            .clip(OyoRadius.cardShape)
                                                            .background(OyoCss.card)
                                                            .border(1.dp, OyoCss.border, OyoRadius.cardShape)
                                                            .clickable(role = Role.Button) { noticeSheet = true }
                                                            .padding(horizontal = 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Glyph("list", OyoCss.primary, Modifier.size(18.dp))
                                                        Text(
                                                            filterLabels.firstOrNull { it.first == noticeFilter }?.second ?: "جميع الإشعارات",
                                                            Modifier.weight(1f),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = OyoCss.foreground,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Glyph("chevronDown", OyoCss.mutedForeground, Modifier.size(16.dp))
                                                    }
                                                    Row(
                                                        Modifier.height(44.dp)
                                                            .clip(OyoRadius.cardShape)
                                                            .background(if (unreadCount > 0) OyoCss.primary else OyoCss.primary.copy(alpha = 0.5f))
                                                            .clickable(enabled = unreadCount > 0, role = Role.Button) {
                                                                readProductIds = stockAlerts.map { it.id }.toSet()
                                                            }
                                                            .padding(horizontal = 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Glyph("check", OyoCss.primaryForeground, Modifier.size(16.dp))
                                                        Text("تحديد الكل كمقروء", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                                            color = OyoCss.primaryForeground, maxLines = 1)
                                                    }
                                                }
                                                if (shownAlerts.isEmpty()) {
                                                    EmptyState("لا توجد تنبيهات مخزون في هذا التصنيف", "ستظهر الأصناف عند بلوغ حد التنبيه", "check")
                                                } else {
                                                    // Reference notice cards (notifications.tsx:78-112): colored start accent bar,
                                                    // 48dp tinted rounded-xl icon, pill badge, unread dot.
                                                    shownAlerts.forEach { product ->
                                                        val isOut = product.stockQuantity <= 0.0
                                                        val isRead = product.id in readProductIds
                                                        val accent = if (isOut) OyoCss.destructive else OyoCss.warning
                                                        val soft = if (isOut) OyoDangerSoft else OyoCss.warningSoft
                                                        val cardBg = if (isRead) OyoCss.card else soft.copy(alpha = 0.35f)
                                                        Row(
                                                            Modifier.fillMaxWidth()
                                                                .oyoCard(OyoRadius.cardShape, color = cardBg)
                                                                .clickable(role = Role.Button) {
                                                                    readProductIds = readProductIds + product.id
                                                                    open(2)
                                                                }
                                                                .height(IntrinsicSize.Min),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
                                                            Row(Modifier.weight(1f).padding(12.dp),
                                                                verticalAlignment = Alignment.Top,
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(soft),
                                                                    contentAlignment = Alignment.Center) {
                                                                    Glyph("box", accent, Modifier.size(24.dp))
                                                                }
                                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.SpaceBetween) {
                                                                        OyoPill(if (isOut) "نفد" else "مخزون", if (isOut) OyoTone.Danger else OyoTone.Warning)
                                                                        if (isRead) {
                                                                            Glyph("check", OyoCss.mutedForeground, Modifier.size(16.dp))
                                                                        } else {
                                                                            Box(Modifier.size(10.dp).clip(CircleShape).background(OyoCss.primary))
                                                                        }
                                                                    }
                                                                    Text(
                                                                        if (isOut) "نفد المخزون: ${product.name}" else "مخزون منخفض: ${product.name}",
                                                                        fontSize = 15.sp,
                                                                        fontWeight = if (isRead) FontWeight.SemiBold else FontWeight.Bold,
                                                                        color = OyoCss.foreground,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                    Text(
                                                                        "الكمية الحالية: ${product.stockQuantity} · الحد الأدنى: ${product.minimumStock}",
                                                                        fontSize = 13.sp,
                                                                        color = OyoCss.mutedForeground,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                // Reference summary footer panel (notifications.tsx:115-128).
                                                Panel(Modifier.fillMaxWidth()) {
                                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        OyoPill("غير مقروءة: $unreadCount", OyoTone.Info)
                                                        OyoPill("مقروءة: ${stockAlerts.size - unreadCount}", OyoTone.Neutral, "check")
                                                        Spacer(Modifier.weight(1f))
                                                        Text("الإجمالي: ${stockAlerts.size}", fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                                                    }
                                                }
                                                if (!staff && !demoShowcase && additional==null && binding=="none") {
                                                    OyoFinancialAlerts()
                                                }
                                            }
                                            if (noticeSheet) {
                                                OyoSheet(onDismiss = { noticeSheet = false }, title = "تصفية الإشعارات") {
                                                    SheetOptions(
                                                        options = filterLabels,
                                                        value = noticeFilter,
                                                        onSelect = {
                                                            noticeFilter = it
                                                            noticeSheet = false
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if(staff){
                                    TextButton({lock()},Modifier.fillMaxWidth()){Text("قفل الجهاز • "+repository.demoRole.title)}
                                }else OyoNavigation(nav,when{
                                    showBackup -> 6
                                    tab==15 || tab==16 -> 6
                                    tab==17 -> 0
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
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Reference quick stats banner (quick.tsx:54-70): gradient rounded-3xl 3-column summary.
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(OyoRadius.heroShape)
                                        .background(OyoGradientBrush)
                                        .padding(vertical = 14.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Glyph("store", OyoCss.primaryForeground, Modifier.size(20.dp))
                                        Text("فواتير اليوم", fontSize = 12.sp, color = OyoCss.primaryForeground.copy(alpha = 0.9f))
                                        Text(repository.invoices.size.toString(), fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                                    }
                                    Box(Modifier.width(1.dp).height(42.dp).background(OyoCss.primaryForeground.copy(alpha = 0.3f)))
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Glyph("clock", OyoCss.primaryForeground, Modifier.size(20.dp))
                                        Text("تنبيهات المخزون", fontSize = 12.sp, color = OyoCss.primaryForeground.copy(alpha = 0.9f))
                                        Text(stockAlerts.size.toString(), fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                                    }
                                    Box(Modifier.width(1.dp).height(42.dp).background(OyoCss.primaryForeground.copy(alpha = 0.3f)))
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Glyph("cloud", OyoCss.primaryForeground, Modifier.size(20.dp))
                                        Text("المزامنة", fontSize = 12.sp, color = OyoCss.primaryForeground.copy(alpha = 0.9f))
                                        Text(businessLink.message.value.ifBlank { "حفظ محلي" }, fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                                    }
                                }
                                // Reference 2-column ActionTile grid (quick.tsx:72-76).
                                listOf(
                                    Triple("بيع سريع", "calculator", 1),
                                    Triple("فاتورة بيع", "receipt", 1),
                                    Triple("فاتورة شراء", "box", 3),
                                    Triple("سند قبض", "hand", 13),
                                    Triple("سند صرف", "wallet", 14),
                                    Triple("إضافة منتج", "boxes", 2),
                                    Triple("عميل أو مورد", "people", 4),
                                    Triple("الصناديق", "coins", 7),
                                    Triple("التقارير", "chart", 5),
                                    Triple("كافة الخدمات", "grid", 15),
                                ).chunked(2).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        row.forEach { (label, icon, target) ->
                                            ActionTile(icon, label, { quickAdd = false; open(target) }, modifier = Modifier.weight(1f))
                                        }
                                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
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
                                            Text("دفتر محلي. استخدم قسم المعاملات المالية للتبادل عبر رقم الهاتف.")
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
