package com.oyoplast.myoyobusinessapp.ui

import kotlinx.serialization.json.JsonObject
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
import com.oyoplast.myoyobusinessapp.data.BusinessNotice
import com.oyoplast.myoyobusinessapp.data.BusinessNotices
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.DemoRole
import com.oyoplast.myoyobusinessapp.data.NoticeKind
import com.oyoplast.myoyobusinessapp.data.NoticeStore
import com.oyoplast.myoyobusinessapp.data.BusinessAction
import com.oyoplast.myoyobusinessapp.data.PersonalRepository
import com.oyoplast.myoyobusinessapp.data.PersonalStoreSession
import com.oyoplast.myoyobusinessapp.data.ShopProfileStore
import com.oyoplast.myoyobusinessapp.ui.screens.*
import com.oyoplast.myoyobusinessapp.ui.theme.*
import kotlin.time.Clock
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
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
    // First-run wizard: only on a device that has no books, no selection and never finished onboarding.
    val freshInstall = remember(books) { books != null && runCatching {
        books.names().isEmpty() && books.last() == null && books.setting("onboarded.v1") == null
    }.getOrDefault(false) }
    var onboarding by remember { mutableStateOf(freshInstall) }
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
    var showResetData by remember { mutableStateOf(false) }
    var resetNote by remember { mutableStateOf("") }
    var showJournal by remember { mutableStateOf(false) }
    var showStaff by remember { mutableStateOf(false) }
    var showShops by remember { mutableStateOf(false) }
    var staffDesk by remember { mutableStateOf<JsonObject?>(null) }
    var showStaffLogin by remember { mutableStateOf(false) }
    val additional = active?.takeIf { it.startsWith("shop_") && binding=="none" }
    // A single repository instance per branch, shared by navigation and sync.
    var branchRevision by remember { mutableStateOf(0) }
    val branchCache=remember(books){mutableMapOf<String,BusinessRepository>()}
    val branchLinks=remember(books){mutableMapOf<String,BookLink>()}
    val branchRows=remember(books,active,branchRevision,retryExtra){
        runCatching { books?.names().orEmpty() }.getOrDefault(emptyList())
            .filter { Regex("shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}").matches(it.substringBefore(':')) }
    }
    if(books!=null)branchRows.forEach { row ->
        val id=row.substringBefore(':')
        if(id !in branchCache)runCatching { BusinessRepository(books.shop(id)) }.getOrNull()?.let { branchCache[id]=it }
        if(id !in branchLinks)branchLinks[id]=readBranchLink(books,id)
    }
    val extraRepo=additional?.let{branchCache[it]}
    val activeBusinessLink=if(additional==null)businessLink else branchLinks[additional] ?: businessLink
    fun refreshBranch(id:String){
        if(books!=null){
            val fresh=readBranchLink(books,id)
            branchLinks[id]?.let { it.bound.value=fresh.bound.value;it.syncEnabled.value=fresh.syncEnabled.value }
            branchRevision++
        }
    }
    val person = personalResult.getOrNull()
    val repository = if (demoShowcase) (demoRepository ?: primary) else if(additional==null) primary else extraRepo
    // One-time design-parity seed for the business book; removed by code when the user asks to reset.
    LaunchedEffect(repository, active, demoShowcase) {
        if (!demoShowcase && additional == null && active == "business" && repository != null &&
            repository.products.isEmpty() && books?.setting("design.seed.v1") == null &&
            ShopProfileStore.load(books, "business").isBlank()) {
            if (com.oyoplast.myoyobusinessapp.data.DesignSeed.seed(repository, kotlin.time.Clock.System.now().toEpochMilliseconds())) books?.saveSetting("design.seed.v1", "1")
        }
    }
    val shopName = if(additional==null) ShopProfileStore.load(books,"business").shopName.ifBlank { "بقالة الهدى التجارية" } else remember(additional,books) {
        runCatching { books?.names()?.firstOrNull { it.startsWith("$additional:") }?.substringAfter(':') }
            .getOrNull() ?: "المحل"
    }
    // Keep all durable linked ledgers running, even while another tab/book is shown.
    // Staff/locked and demonstration sessions never run owner synchronization.
    if (!demoShowcase && binding=="none") {
        if(person!=null && !person.needsSetup) ConnectBookRunner(null,person,books,personalLink,"personal")
        if(primary!=null) ConnectBookRunner(primary,null,books,businessLink,"business")
        branchRows.forEach { row ->
            val id=row.substringBefore(':')
            val repo=branchCache[id]
            val link=branchLinks[id]
            if(repo!=null&&link!=null)key(id){ConnectSnapshotRunner(repo,null,link,id)}
        }
    }
    // Cloud backups are independent of Connect and run only on durable real books.
    val googleDrive = LocalGoogleDriveBackup.current
    if (googleDrive != null && !demoShowcase && binding=="none" && person != null && person.durable && !person.needsSetup &&
        (personalStorage != null || personalSession != null)) {
        val driveBook = remember(person) { personalDriveBook(person) }
        googleDrive.Auto(driveBook)
    }
    if (googleDrive != null && !demoShowcase && binding=="none" && primary != null && primary.demoRole==DemoRole.OWNER && storage != null) {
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
        if (inboxRequest > 0 && binding == "none" && !cartOpen) {
            if(appMode==AppMode.BUSINESS){exchangePage=null;showBackup=false;selectedTab=10}
            else exchangePage="notifications"
        }
    }
    val openExchange: (String) -> Unit = { page ->
        val notificationRoute=page=="account" || page=="notifications" || page.substringAfter(':').startsWith("record/")
        if (!demoShowcase && binding == "none" && !cartOpen && (additional == null || notificationRoute)) {
            val book=page.substringBefore(':')
            if(page.contains(':') && book in listOf("personal","business")){
                val targetMode=if(book=="personal")AppMode.PERSONAL else AppMode.BUSINESS
                if(appMode!=targetMode){
                    active=book;appMode=targetMode;selectedTab=0;showBackup=false
                }
                exchangePage=page.substringAfter(':')
            }else exchangePage=page
        }
    }
    var quickAdd by remember { mutableStateOf(false) }
    var serviceSaveFailed by remember { mutableStateOf(false) }
    var homeServiceIds by remember { mutableStateOf(DefaultHomeServiceIds) }
    LaunchedEffect(active, books) {
        homeServiceIds = parseHomeServiceIds(runCatching { books?.setting("home.services.$active") }.getOrNull())
    }
    // A book may sync only when it belongs to this device's owner; no manual switch exists.
    fun bookEligible(scope:String, phone:String):Boolean = if(scope=="personal")
        person?.let{it.durable&&!it.needsSetup&&it.currency==com.oyoplast.myoyobusinessapp.data.PersonalCurrency.YER&&
            com.oyoplast.myoyobusinessapp.data.ConnectBookPage.matchesPhone(it.profile.phone,phone)}==true
    else scope=="business" && additional==null && primary?.let{it.hasDurableStore&&it.demoRole==DemoRole.OWNER}==true
    OyoTheme {
        val inbox=rememberOyoInbox(!demoShowcase && binding=="none" && appMode!=AppMode.NONE,books)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalOyoInbox provides inbox,
            LocalExchangeNavigation provides openExchange.takeIf { !demoShowcase && binding == "none" }) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = OyoBackdrop
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if(preferenceFailed) AlertDialog(onDismissRequest={preferenceFailed=false},
                    text={Text("تعذّر تذكّر الحساب على الجهاز. يمكنك متابعة العمل.")},
                    confirmButton={TextButton({preferenceFailed=false}) {Text("حسنًا")}})
                if(exchangePage != null && binding=="none" && !demoShowcase) {
                    key(appMode,exchangePage){OyoExchangeScreen(exchangePage.orEmpty(), person?.profile?.name.orEmpty(), person?.profile?.phone.orEmpty(),
                        if(appMode==AppMode.BUSINESS)"shop" else "personal", close={exchangePage=null},
                        enableLocalSync={ uid,phone ->
                            val personalMode=appMode==AppMode.PERSONAL
                            val scope=if(personalMode)"personal" else "business"
                            val link=if(personalMode)personalLink else businessLink
                            val saved=bookEligible(scope,phone)&&books!=null&&runCatching{books.activateSync(scope,uid)}.getOrDefault(false)
                            if(saved){link.bound.value=uid;link.syncEnabled.value=true;link.syncMessage.value="بانتظار مطابقة النسخة"}
                            saved
                        },canEnableBook={ scope,phone -> bookEligible(scope,phone) },
                        syncEnabled=if(appMode==AppMode.PERSONAL)personalLink.syncEnabled.value else businessLink.syncEnabled.value)}
                } else when (appMode) {
                    AppMode.NONE -> if (showStaffLogin) StaffLoginScreen(onExit = { showStaffLogin = false }, onEntered = { showStaffLogin = false; staffDesk = it }) else if (staffDesk != null) StaffPosScreen(staffDesk!!, onExit = { staffDesk = null }) else if (onboarding && books != null && binding == "none" && !demoShowcase) {
                        OnboardingScreen(
                            initialName = person?.profile?.name.orEmpty(),
                            initialPhone = person?.profile?.phone.orEmpty(),
                            onPersonal = { _, _ ->
                                books.saveSetting("onboarded.v1", "1")
                                onboarding = false
                                previousBook = active?.takeUnless { it == "personal" }
                                active = "personal"; selectedTab = 0; showBackup = false
                                appMode = AppMode.PERSONAL
                            },
                            onBusiness = { profile, _, _ ->
                                ShopProfileStore.save(books, "business", profile)
                                books.saveSetting("onboarded.v1", "1")
                                books.saveSetting("design.seed.v1", "1")
                                onboarding = false
                                previousBook = active?.takeUnless { it == "business" }
                                active = "business"; selectedTab = 0; showBackup = false
                                appMode = AppMode.BUSINESS
                            },
                            onExisting = { onboarding = false },
                        )
                    } else ModeSelectionScreen(active,person?.profile?.name.orEmpty(),
                        books.takeIf { binding=="none" }, onOnboarding = { onboarding = true }, onOpenDesk = { staffDesk = it }, onStaffLogin = { showStaffLogin = true }, onDemo = { demoShowcase = true; previousBook = active; active = "demo"; selectedTab = 0; showBackup = false; appMode = AppMode.BUSINESS }) { id ->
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
                                    if(binding=="none" && !demoShowcase) exchangePage="account"
                                }
                            }
                        }
                        else CompositionLocalProvider(LocalPersonalSyncStatus provides (if(personalLink.syncEnabled.value) personalLink.syncMessage.value.ifBlank { "تهيئة المزامنة" } else "المزامنة تبدأ تلقائياً بعد ربط الهوية")) {
                            PersonalFinanceScreen(person,services=if(primary==null) null else {
                                { OyoTools(primary,person,personalLink,true,books) }
                            }) { appMode=AppMode.NONE }
                        }
                    }
                    AppMode.BUSINESS -> if(repository==null) {
                        AccountFailure(shopName,{ if(additional==null) retryShop++ else {branchCache.remove(additional);retryExtra++} },{ appMode=AppMode.NONE })
                    } else key(active) {
                        val staff=binding!="none" && repository.demoRole!=DemoRole.OWNER
                        val allowed=when(repository.demoRole){
                            DemoRole.CASHIER -> listOf(1)
                            DemoRole.PURCHASER -> listOf(3)
                            DemoRole.OBSERVER -> listOf(5)
                            else -> (0..44).toList()
                        }
                        val tab=selectedTab.takeIf { it in allowed } ?: allowed.first()
                        val titles=listOf("ملخص النشاط","نقطة البيع","المخزون","فاتورة شراء","العملاء والموردون","التقارير","حسابي","الصناديق والمحافظ","الفواتير والمرتجعات","سجل الحركات","الإشعارات","فواتير المبيعات","فواتير المشتريات","سند قبض","سند صرف","خدمات أويو","العملات","تخصيص الخدمات","مساعد أويو","فاتورة بيع","فاتورة شراء","البحث عن الأصناف","العمليات السريعة","الأقسام","الإعدادات","الفروع","الأصناف","الجرد","الباركود","الموردون","الديون","البنوك والمحافظ","المصروفات","العملاء","النسخ الاحتياطي","أداء المتجر الأسبوعي","دليل الحسابات","الضريبة","أعمار الديون","التدفقات النقدية","التقارير التحليلية","الرواتب","الأصول الثابتة","التسوية البنكية","عروض الأسعار وأوامر الشراء")
                        var directoryOrigin by remember { mutableStateOf(6) }
                        // Compose mirrors Row order in RTL, so keep the reference's semantic order here.
                        val nav=listOf(OyoTab(0,"الرئيسية","home"),OyoTab(1,"المبيعات","cart"),
                            OyoTab(2,"المخزون","boxes"),OyoTab(5,"التقارير","chart"),OyoTab(15,"المزيد","more"))
                        val stockAlerts=repository.products.filter { it.stockQuantity<=it.minimumStock }
                        // Notification bell: entries are derived from the live book and persisted
                        // device events; read state is stored per book scope on this device.
                        val noticeScope=active.orEmpty()
                        val noticeEvents=remember(books,noticeScope){ mutableStateOf(NoticeStore.events(books,noticeScope)) }
                        val noticeRead=remember(books,noticeScope){ mutableStateOf(NoticeStore.readIds(books,noticeScope)) }
                        val noticeJournal=repository.accountingEngine.getJournalEntries()
                        val noticeNow=Clock.System.now().toEpochMilliseconds()
                        val inboxDocumentIds=inbox.documentIds
                        val notices=remember(repository.invoices,repository.vouchers,repository.products,
                            repository.storeOrders,repository.stockTransfers,noticeJournal,noticeEvents.value,inboxDocumentIds){
                            BusinessNotices.derive(repository.invoices,repository.vouchers,repository.products,
                                repository.stockTransfers,repository.storeOrders,noticeJournal,noticeEvents.value,noticeNow,
                                exclude = inboxDocumentIds)
                        }
                        val unreadNotices=notices.count { it.id !in noticeRead.value }
                        // Second press on the bell returns to the tab the user came from.
                        var noticeReturnTab by remember { mutableStateOf(0) }
                        LaunchedEffect(tab){ if(tab!=10) noticeReturnTab=tab }
                        fun markNoticeRead(id:String){
                            if(id in noticeRead.value)return
                            val next=noticeRead.value+id
                            NoticeStore.saveReadIds(books,noticeScope,next)
                            noticeRead.value=next
                        }
                        fun markAllNoticesRead(){
                            val next=noticeRead.value+notices.map { it.id }
                            NoticeStore.saveReadIds(books,noticeScope,next)
                            noticeRead.value=next
                            if(inbox.unreadCount>0)inbox.markAllRead()
                        }
                        // Sync results reported by the running sync session become bell events.
                        val syncStatusText=activeBusinessLink.syncMessage.value
                        LaunchedEffect(books,noticeScope,syncStatusText){
                            if(books==null||syncStatusText.isBlank()||syncStatusText=="المزامنة غير مفعّلة لهذا الدفتر")return@LaunchedEffect
                            val failed=listOf("تعذر","فشل","لا يطابق","سجّل الدخول","بانتظار","لم تُنقل","غير مفعّلة").any { syncStatusText.contains(it) }
                            val event=BusinessNotice(
                                id="sync:$noticeScope:${syncStatusText.hashCode()}",
                                kind=NoticeKind.SYNC,
                                title=if(failed)"فشل في المزامنة" else "المزامنة محدّثة",
                                body=syncStatusText,
                                timestamp=Clock.System.now().toEpochMilliseconds(),
                                target=25,
                            )
                            if(NoticeStore.record(books,noticeScope,event))noticeEvents.value=NoticeStore.events(books,noticeScope)
                        }
                        // Backup and restore results are written to the device store while the
                        // backup screen is open; re-read them whenever the bell is shown again.
                        LaunchedEffect(tab,showBackup){
                            val stored=NoticeStore.events(books,noticeScope)
                            if(stored!=noticeEvents.value)noticeEvents.value=stored
                        }
                        // A fully reset (empty) book starts again with a silent bell.
                        LaunchedEffect(repository.products.size,repository.invoices.size,repository.vouchers.size,repository.emptyForSync){
                            if(repository.emptyForSync && (noticeEvents.value.isNotEmpty() || noticeRead.value.isNotEmpty())){
                                NoticeStore.reset(books,noticeScope)
                                noticeEvents.value=emptyList();noticeRead.value=emptySet()
                            }
                        }
                        var assistantOpen by remember { mutableStateOf(false) }
                        fun open(next:Int){
                            val destination=when(next){19->1;20->3;else->next}
                            if(destination !in allowed)return
                            if(destination==6 || destination==15) directoryOrigin=destination
                            if(destination==18&&!staff){assistantOpen=true;return}
                            if(destination!=1 && cartOpen) { pendingTab=destination; return }
                            if(destination==34){ if(repository.canPerform(BusinessAction.BACKUP)) showBackup=true; return }
                            showBackup=false;selectedTab=destination
                        }
                        val greeting = remember { oyoGreeting() }
                        Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.TopCenter) {
                            Column(Modifier.widthIn(max=480.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                                if (showShops && books != null && !staff) {
                                    val shops = runCatching { books.names() }.getOrDefault(emptyList())
                                    OyoSheet(onDismiss = { showShops = false }, title = "الحساب والمحلات") {
                                        Column(Modifier.height(420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            SwitchRow("الحساب الشخصي", "person", active == "personal") {
                                                showShops=false; previousBook=active?.takeUnless{it=="personal"}
                                                active="personal"; selectedTab=0; showBackup=false; appMode=AppMode.PERSONAL
                                            }
                                            SwitchRow(ShopProfileStore.load(books,"business").shopName.ifBlank{"المحل الرئيسي"}, "store", active == "business") {
                                                showShops=false; previousBook=active?.takeUnless{it=="business"}
                                                active="business"; selectedTab=0; showBackup=false; appMode=AppMode.BUSINESS
                                            }
                                            shops.forEach { row ->
                                                val id=row.substringBefore(':'); val label=row.substringAfter(':')
                                                SwitchRow(label, "store", active == id) {
                                                    showShops=false; previousBook=active?.takeUnless{it==id}
                                                    active=id; selectedTab=0; showBackup=false; appMode=AppMode.BUSINESS
                                                }
                                            }
                                        }
                                    }
                                }
                                // The selling flow owns its blue header, exactly like the reference.
                                if (tab != 1 && tab != 35) OyoHeader(
                                    title = when { showBackup -> "النسخ الاحتياطي"; tab == 0 -> greeting; tab == 6 -> "حسابي"; tab == 15 -> "كافة الخدمات"; else -> titles[tab] },
                                    subtitle = shopName,
                                    subtitleChevron = !showBackup && !staff,
                                    onSubtitleClick = if (!showBackup && !staff) ({ showShops = true }) else null,
                                    alerts = !staff && (unreadNotices + inbox.unreadCount > 0),
                                    tag = "business-header-action",
                                    actionIcon = if (staff) "gear" else "bell",
                                    actionName = if (staff) "صلاحيات الجهاز" else "التنبيهات",
                                    onAction = { if (staff) showRole = true else open(if (tab == 10) noticeReturnTab else 10) },
                                    onSupport = if (staff) null else ({ open(18) }),
                                    extra = if ((tab == 6 || tab == 15) && !showBackup) ({
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                            Row(Modifier.clip(OyoRadius.pillShape)
                                                .background(OyoSuccessSoft)
                                                .clickable(role = Role.Button) { open(25) }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Glyph("store", OyoCss.success, Modifier.size(20.dp))
                                                Text(shopName, fontSize = 14.sp, color = OyoCss.foreground,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.widthIn(max = 230.dp))
                                                Glyph("chevronDown", OyoCss.foreground, Modifier.size(16.dp))
                                            }
                                        }
                                    }) else if (tab == 0 && !showBackup) ({
                                        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OyoPill("حفظ محلي", OyoTone.Neutral, "cloud", Modifier.weight(1f, fill = false))
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                if (activeBusinessLink.syncEnabled.value) "المزامنة التلقائية تعمل" else "المزامنة تبدأ تلقائيًا بعد ربط الهوية",
                                                fontSize = 12.sp, color = OyoCss.mutedForeground,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 240.dp))
                                        }
                                    }) else null
                                )
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    if(showResetData){
                                        AlertDialog(onDismissRequest={showResetData=false}, title={Text("تصفير بيانات الدفتر؟")},
                                            text={Text("سيتم حذف كل الأصناف والعملاء والموردين والفواتير والسندات والقيود والطلبات. لا يمكن التراجع.")},
                                            confirmButton={ TextButton(onClick={
                                                showResetData=false
                                                val ok=repository.resetAllData()
                                                if(ok){ books?.saveSetting("design.seed.v1","1"); resetNote="تم تصفير البيانات بالكامل؛ الدفتر جاهز كدفتر جديد." }
                                                else resetNote="تعذر تصفير البيانات. تحقق من الصلاحية والحفظ."
                                            }){ Text("تصفير نهائي", color=OyoCss.destructive) } },
                                            dismissButton={ TextButton(onClick={showResetData=false}){ Text("إلغاء") } })
                                    }
                                    if(showBackup && repository.canPerform(BusinessAction.BACKUP)){
                                        EncryptedBusinessBackup(repository, cloudAvailable = !demoShowcase && additional == null && storage != null,
                                            books = books, noticeScope = noticeScope){showBackup=false}
                                    }else when(tab){
                                        0 -> Column(Modifier.fillMaxSize()) {
                                            Box(Modifier.weight(1f)){DashboardScreen(repository,::open,homeServiceIds,
                                                if (books == null) null else ({ open(17) }),
                                                onWeeklyPerformance = { open(35) },
                                                demoMode = books?.setting("design.seed.v1") == "1")}
                                        }
                                        1 -> PosScreen(repository, onBack = { open(0) }) { cartOpen=it }
                                        2 -> InventoryScreen(repository)
                                        3 -> PurchasesScreen(repository,if(staff)null else ({open(4)}),if(staff)null else ({open(2)}))
                                        4 -> CustomersSuppliersScreen(repository)
                                        13,14 -> Column(Modifier.fillMaxSize()){
                                            if(!staff && !demoShowcase && additional==null && binding=="none"){
                                                OutlinedButton(onClick={openExchange(if(tab==13)"send/receive" else "send/pay")},modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp)){Text(if(tab==13)"إرسال سند قبض إلى مشترك" else "إرسال سند صرف إلى مشترك")}
                                            }
                                            Box(Modifier.weight(1f)){CustomersSuppliersScreen(repository,if(tab==13)1 else 2)}
                                        }
                                        6 -> AccountTabScreen(
                                            shopName = shopName,
                                            profile = ShopProfileStore.load(books, "business"),
                                            open = ::open,
                                            onStaff = { selectedTab = 24; showStaff = true },
                                            onJournal = { selectedTab = 24; showJournal = true },
                                            onBackup = { showBackup = true },
                                            onReset = { showResetData = true },
                                        )
                                        15 -> Column(
                                            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                                .padding(horizontal=16.dp, vertical=8.dp)) {
                                            OyoServicesDirectory(::open)
                                            Spacer(Modifier.height(24.dp))
                                        }
                                        5 -> Box(Modifier.fillMaxSize()){ReportsScreen(repository)}
                                        24 -> if (showStaff) StaffScreen(repository) { showStaff = false } else if (showJournal && additional == null) ManualJournalScreen(repository) { showJournal = false } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                                            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                            TextButton({open(directoryOrigin)}) { Text("رجوع إلى كافة الخدمات") }
                                            Panel(Modifier.fillMaxWidth()) {
                                                MenuRow(shopName,"store",{appMode=AppMode.NONE},"تبديل الحساب")
                                                HorizontalDivider(color=OyoCss.border)
                                                MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showBackup=true})
                                                if(additional==null) MenuRow("الأمان وصلاحيات الجهاز","gear",{showRole=true})
                                                if(binding!="none") MenuRow("قفل الجهاز","gear",{lock()})
                                                MenuRow("الفروع والمزامنة","building",{open(25)})
                                                MenuRow("العملات","coins",{open(16)})
                                                MenuRow("مساعد أويو","support",{open(18)})
                                                MenuRow("العمليات السريعة","grid",{open(22)})
                                                MenuRow("البحث عن الأصناف","search",{open(21)})
                                                if(additional==null) MenuRow("قيد يومي (محاسبي)","clipboard",{showJournal=true})
                                                if(additional==null) MenuRow("الموظفون والصلاحيات","people",{showStaff=true})
                                            }
                                                if(additional==null && !demoShowcase && repository.canPerform(BusinessAction.BACKUP)) {
                                                    Panel(Modifier.fillMaxWidth()) {
                                                        Text("منطقة الخطر", fontSize=13.sp, fontWeight=FontWeight.Bold, color=OyoCss.destructive)
                                                        Text("تصفير الدفتر يحذف كل الأصناف والعملاء والفواتير والسندات والقيود المحاسبية ولا يمكن التراجع.", fontSize=12.sp, color=OyoCss.mutedForeground)
                                                        BigButton({showResetData=true}, variant=OyoButtonVariant.Outline) { Text("تصفير بيانات الدفتر", color=OyoCss.destructive, fontWeight=FontWeight.Bold) }
                                                    }
                                                }
                                                if(resetNote.isNotBlank()) Text(resetNote, fontSize=12.5.sp, color=OyoCss.success)
                                            if(additional==null && !demoShowcase) OyoTools(repository,null,businessLink,false,books)
                                        }
                                        25 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                                            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                            TextButton({open(directoryOrigin)}) { Text("رجوع إلى كافة الخدمات") }
                                            Panel(Modifier.fillMaxWidth()) {
                                                MenuRow(shopName,"store",{appMode=AppMode.NONE},"اختيار النشاط أو الفرع")
                                            }
                                            if(books!=null && binding=="none" && !demoShowcase && repository.demoRole==DemoRole.OWNER)
                                                BranchSyncPanel(books,additional,shopName,activeBusinessLink,::refreshBranch)
                                            else Text("مزامنة الفروع تعمل تلقائيًا لمالك الدفتر المحفوظ.")
                                            BranchPanel(repository)
                                        }
                                        26,27,28 -> key(tab) {
                                            MobileInventoryScreen(repository, when(tab){26 -> "items";27 -> "count";else -> "barcode"})
                                        }
                                        29 -> CustomersSuppliersScreen(repository,2,collectionMode=false)
                                        30 -> CustomersSuppliersScreen(repository)
                                        31 -> CashStatementScreen(repository,initialAccount=BusinessRepository.FundsAccount.BANK){open(directoryOrigin)}
                                        32 -> CashStatementScreen(repository,startExpense=true){open(directoryOrigin)}
                                        33 -> CustomersSuppliersScreen(repository,1,collectionMode=false)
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
                                        18 -> LaunchedEffect(Unit){selectedTab=directoryOrigin;assistantOpen=true}
                                        19 -> LaunchedEffect(Unit) { open(1) }
                                        20 -> LaunchedEffect(Unit) { open(3) }
                                        21 -> ProductSearchScreen(repository, { open(directoryOrigin) }) { open(1) }
                                        22 -> QuickOperationsScreen(repository, ::open)
                                        23 -> SectionsScreen(::open)
                                        35 -> ControlDashboardScreen(repository, ::open, onBack = { open(0) }, demoMode = demoShowcase)
                                        36 -> ChartOfAccountsScreen(repository) { open(directoryOrigin) }
                                        37 -> TaxScreen(repository) { open(directoryOrigin) }
                                        38 -> AgingScreen(repository) { open(directoryOrigin) }
                                        39 -> CashFlowScreen(repository) { open(directoryOrigin) }
                                        40 -> AnalyticalReportsScreen(repository) { open(directoryOrigin) }
                                        41 -> PayrollScreen(repository) { open(directoryOrigin) }
                                        42 -> AssetsScreen(repository) { open(directoryOrigin) }
                                        43 -> BankScreen(repository) { open(directoryOrigin) }
                                        44 -> QuotesScreen(repository) { open(directoryOrigin) }
                                        7 -> CashStatementScreen(repository){open(0)}
                                        8,11,12 -> Column(Modifier.fillMaxSize()){
                                            if(!staff && !demoShowcase && additional==null && binding=="none"){
                                                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                                    if(tab!=12)OutlinedButton(onClick={openExchange("send/sale")},modifier=Modifier.weight(1f)){Text("إرسال فاتورة بيع")}
                                                    if(tab!=11)OutlinedButton(onClick={openExchange("send/buy")},modifier=Modifier.weight(1f)){Text("إرسال فاتورة شراء")}
                                                }
                                            }
                                            Box(Modifier.weight(1f)){InvoiceControlsScreen(repository,when(tab){
                                                11 -> InvoiceGroup.SALES
                                                12 -> InvoiceGroup.PURCHASES
                                                else -> InvoiceGroup.ALL
                                            }){open(0)}}
                                        }
                                        9 -> JournalList(repository)
                                        10 -> BusinessNoticesScreen(
                                            notices = notices,
                                            readIds = noticeRead.value,
                                            inboxUnread = inbox.unreadCount,
                                            inboxTotal = inbox.rows.size + if (inbox.jaibPreview.isBlank()) 0 else 1,
                                            now = noticeNow,
                                            onRead = ::markNoticeRead,
                                            onReadAll = ::markAllNoticesRead,
                                            onOpen = ::open,
                                            extra = if (!staff && !demoShowcase && binding == "none" &&
                                                (inbox.accountId.isNotBlank() || inbox.rows.isNotEmpty() || inbox.jaibPreview.isNotBlank())) ({
                                                OyoFinancialAlerts()
                                            }) else null,
                                        )
                                    }
                                }
                                if(staff){
                                    TextButton({lock()},Modifier.fillMaxWidth()){Text("قفل الجهاز • "+repository.demoRole.title)}
                                }else OyoNavigation(nav,when{
                                    showBackup -> directoryOrigin
                                    tab==16 || tab in 24..34 -> directoryOrigin
                                    tab==17 -> 0
                                    tab in listOf(3,4,13,14,19,20,21,22,23) -> 15
                                    tab in listOf(7,8,11,12) -> 15
                                    tab==9 -> 5
                                    tab==10 || tab==35 -> 0
                                    else -> tab
                                },"business",{ open(it) }, onQuickAdd = if (staff) null else ({ quickAdd = true }))
                            }
                        }
                        if(assistantOpen&&!staff) OyoAssistantChat(repository,null,false){assistantOpen=false}
                        pendingTab?.let { next ->
                            AlertDialog(onDismissRequest={pendingTab=null},title={Text("لديك سلة مفتوحة")},
                                text={Text("أكمل البيع أو ألغِ السلة قبل المغادرة.")},
                                confirmButton={TextButton({pendingTab=null}){Text("متابعة البيع")}},
                                dismissButton={TextButton({pendingTab=null;cartOpen=false;open(next)}){Text("إلغاء السلة والمغادرة")}})
                        }
                        if (quickAdd) Dialog(onDismissRequest = { quickAdd = false }) {
                            Column(
                                Modifier.fillMaxWidth().fillMaxHeight(0.94f)
                                    .clip(OyoRadius.heroShape).background(OyoCss.background)
                                    .verticalScroll(rememberScrollState()).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("العمليات السريعة", fontSize = OyoType.screenTitle, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                        Text("ابدأ عملية جديدة خلال ثوانٍ", fontSize = 13.sp, color = OyoCss.mutedForeground)
                                    }
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card)
                                        .clickable(role = Role.Button) { quickAdd = false }, contentAlignment = Alignment.Center) {
                                        Glyph("close", OyoCss.foreground, Modifier.size(20.dp))
                                    }
                                }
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
                                        Text((if (books?.setting("design.seed.v1") == "1") 36 else repository.invoices.size).toString(), fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                                    }
                                    Box(Modifier.width(1.dp).height(42.dp).background(OyoCss.primaryForeground.copy(alpha = 0.3f)))
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Glyph("clock", OyoCss.primaryForeground, Modifier.size(20.dp))
                                        Text("عمليات معلقة", fontSize = 12.sp, color = OyoCss.primaryForeground.copy(alpha = 0.9f))
                                        Text((if (books?.setting("design.seed.v1") == "1") 4 else stockAlerts.size).toString(), fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                                    }
                                    Box(Modifier.width(1.dp).height(42.dp).background(OyoCss.primaryForeground.copy(alpha = 0.3f)))
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Glyph("cloud", OyoCss.primaryForeground, Modifier.size(20.dp))
                                        Text("المزامنة", fontSize = 12.sp, color = OyoCss.primaryForeground.copy(alpha = 0.9f))
                                        Text(if (activeBusinessLink.syncEnabled.value) "تلقائية" else "بانتظار الربط", fontSize = 12.sp,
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
                                            Text("دفتر محلي. يمكنك إرسال السندات والفواتير من الخدمات عبر رقم الهاتف.")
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

@Composable
private fun SwitchRow(label: String, icon: String, current: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(OyoRadius.cardShape).background(if (current) OyoCss.primarySoft else OyoCss.card)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.card), contentAlignment = Alignment.Center) {
            Glyph(icon, OyoCss.primary, Modifier.size(20.dp))
        }
        Text(label, fontSize = 14.5.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
            color = if (current) OyoCss.primaryDeep else OyoCss.foreground, modifier = Modifier.weight(1f), maxLines = 1)
        if (current) Glyph("check", OyoCss.primary, Modifier.size(18.dp))
    }
}
