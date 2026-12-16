package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoTheme

enum class AppMode { NONE, BUSINESS, PERSONAL }

@Composable
fun MainAppScreen(storage: BusinessStore? = null, personalStorage: BusinessStore? = null,
    personalSession: PersonalStoreSession? = null, personalStorageFailed: Boolean = false) {
    var appMode by remember { mutableStateOf(AppMode.NONE) }
    val result = remember(storage) { runCatching { BusinessRepository(storage) } }
    val repository = result.getOrNull()
    if (repository == null) {
        OyoTheme {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("تعذر فتح بيانات أويو المحلية. لم تُحذف البيانات. أعد تشغيل التطبيق أو راجع الدعم.")
            }
        }
        return
    }
    val personalResult = remember(personalStorage, personalSession, personalStorageFailed) { runCatching {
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
        if(binding!="none") repository.applyVerifiedRole(DemoRole.OBSERVER)
    }
    fun lock() {
        ticket=""
        repository.applyVerifiedRole(DemoRole.OBSERVER)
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
                                repository.applyVerifiedRole(role)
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
    if (repository.demoRole==DemoRole.OWNER) {
        SyncRunner(repository, personalResult.getOrNull(), personalLink.session, personalLink.message, "personal")
        SyncRunner(repository, personalResult.getOrNull(), businessLink.session, businessLink.message, "business")
    }
    var selectedTab by remember { mutableStateOf(0) }
    var showRole by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    val staff=binding!="none" && repository.demoRole!=DemoRole.OWNER
    val allowed=when(repository.demoRole){
        DemoRole.CASHIER -> listOf(1)
        DemoRole.PURCHASER -> listOf(3)
        DemoRole.OBSERVER -> listOf(5)
        else -> (0..15).toList()
    }
    val tab=selectedTab.takeIf { it in allowed } ?: allowed.first()
    OyoTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                when (appMode) {
                    AppMode.NONE -> {
                        Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.TopCenter){
                            Column(Modifier.widthIn(max=480.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                                .verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.Center){
                                ModeSelectionScreen(
                                    onSelectBusiness = { appMode=AppMode.BUSINESS;selectedTab=0;showBackup=false },
                                    onSelectPersonal = { appMode=AppMode.PERSONAL }
                                )
                            }
                        }
                    }
                    AppMode.PERSONAL -> {
                        val personal = personalResult.getOrNull()
                        if (personal == null) {
                            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                Column {
                                    Text("تعذر فتح البيانات الشخصية. لم تُحذف البيانات.")
                                    TextButton(onClick = { appMode = AppMode.NONE }) { Text("رجوع") }
                                }
                            }
                        } else PersonalFinanceScreen(personal,services={OyoTools(repository,personal,personalLink,true)}) { appMode = AppMode.NONE }
                    }
                    AppMode.BUSINESS -> {
                        val titles=listOf("ملخص النشاط","نقطة البيع","المخزون","فاتورة شراء","العملاء والموردون","التقارير","حسابي","الصناديق والمحافظ","الفواتير والمرتجعات","سجل الحركات","التنبيهات","فواتير المبيعات","فواتير المشتريات","سند قبض","سند صرف","خدمات أويو")
                        val nav=listOf(OyoTab(0,"الرئيسية","home"),OyoTab(1,"البيع","cart"),OyoTab(2,"المخزون","box"),
                            OyoTab(5,"التقارير","chart"),OyoTab(6,"حسابي","person"))
                        val empty=repository.products.filter { it.stockQuantity==0.0 }
                        fun open(next:Int){
                            if(next !in allowed)return
                            showBackup=false;selectedTab=next
                        }
                        Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.TopCenter) {
                            Column(Modifier.widthIn(max=540.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                                OyoHeader("أويو للأعمال",if(showBackup)"النسخ الاحتياطي" else titles[tab],!staff&&empty.isNotEmpty(),
                                    "business-header-action",if(staff)"gear" else "bell",if(staff)"صلاحيات الجهاز" else "التنبيهات"){
                                    if(staff)showRole=true else open(10)
                                }
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    if(showBackup && repository.canPerform(BusinessAction.BACKUP)){
                                        EncryptedBusinessBackup(repository){showBackup=false}
                                    }else when(tab){
                                        0 -> DashboardScreen(repository,::open)
                                        1 -> PosScreen(repository)
                                        2 -> InventoryScreen(repository)
                                        3 -> PurchasesScreen(repository,if(staff)null else ({open(4)}),if(staff)null else ({open(2)}))
                                        4 -> CustomersSuppliersScreen(repository)
                                        13,14 -> CustomersSuppliersScreen(repository,if(tab==13)1 else 2)
                                        15 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp)){
                                            OyoTools(repository,null,businessLink,false)
                                            Panel(Modifier.fillMaxWidth()){
                                                MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showBackup=true})
                                                HorizontalDivider()
                                                MenuRow("صلاحيات الجهاز","gear",{showRole=true})
                                            }
                                            TextButton({open(0)}){ Text("العودة للرئيسية") }
                                        }
                                        5 -> ReportsScreen(repository)
                                        6 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp),
                                            verticalArrangement=Arrangement.spacedBy(10.dp)){
                                            Panel(Modifier.fillMaxWidth()){
                                                MenuRow("صلاحيات الجهاز","gear",{showRole=true},if(binding=="none")"دفتر محلي • ربط جهاز المحل" else repository.demoRole.title)
                                                HorizontalDivider()
                                                MenuRow("تغيير الحساب","person",{appMode=AppMode.NONE})
                                                if(binding!="none") MenuRow("قفل الجهاز","gear",{lock()})
                                            }
                                            Panel(Modifier.fillMaxWidth()){
                                                MenuRow("المشتريات","cart",{open(3)})
                                                MenuRow("العملاء والموردون والسندات","hand",{open(4)})
                                                MenuRow("الفواتير والمرتجعات","receipt",{open(8)})
                                                MenuRow("الصناديق والمحافظ","wallet",{open(7)})
                                                MenuRow("سجل الحركات","chart",{open(9)})
                                                MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showBackup=true})
                                            }
                                            OyoTools(repository,null,businessLink,false)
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
                                    tab==15 -> 6
                                    tab in listOf(3,4,13,14) -> 0
                                    tab in listOf(7,8,9,10,11,12) -> 0
                                    else -> tab
                                },"business",::open)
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
