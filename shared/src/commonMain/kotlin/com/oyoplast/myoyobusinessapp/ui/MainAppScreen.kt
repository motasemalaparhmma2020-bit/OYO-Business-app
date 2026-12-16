package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.background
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
    val personalLink = remember { BookLink() }
    val businessLink = remember { BookLink() }
    SyncRunner(repository, personalResult.getOrNull(), personalLink.session, personalLink.message)
    SyncRunner(repository, personalResult.getOrNull(), businessLink.session, businessLink.message)
    var selectedTab by remember { mutableStateOf(0) }
    var showCash by remember { mutableStateOf(false) }
    var showRole by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    val businessTabs = listOf("الرئيسية", "نقاط البيع", "المخزون", "المشتريات", "العملاء والموردين", "التقارير")

    OyoTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                when (appMode) {
                    AppMode.NONE -> {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                ModeSelectionScreen(
                                    onSelectBusiness = { appMode = AppMode.BUSINESS; selectedTab = 0; showCash = false },
                                    onSelectPersonal = { appMode = AppMode.PERSONAL }
                                )
                            }
                            OyoTools(repository, personalResult.getOrNull(), personalLink, businessLink)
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
                        } else PersonalFinanceScreen(personal) { appMode = AppMode.NONE }
                    }
                    AppMode.BUSINESS -> {
                        Scaffold(
                            topBar = {
                                Surface(color = Color.White, shadowElevation = 1.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("OYO Business OS", fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = OyoPrimary)
                                            Text("نظام المحاسبة وإدارة المحلات والأنشطة", fontSize = 12.sp, color = Color(0xFF6B7280))
                                        }
                                        Column {
                                            TextButton(onClick = { showRole = true }) { Text(repository.demoRole.title, fontSize = 11.sp) }
                                            TextButton(onClick = { appMode = AppMode.NONE }) { Text("تغيير الحساب") }
                                        }
                                    }
                                }
                            },
                            bottomBar = {
                                NavigationBar(
                                    containerColor = Color.White,
                                    tonalElevation = 8.dp
                                ) {
                                    businessTabs.forEachIndexed { index, title ->
                                        NavigationBarItem(
                                            selected = selectedTab == index,
                                            onClick = { selectedTab = index; showCash = false; showBackup = false },
                                            icon = {},
                                            label = { Text(title, fontSize = 10.sp) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = OyoPrimary,
                                                selectedTextColor = OyoPrimary,
                                                indicatorColor = Color(0xFFE6F4FF)
                                            )
                                        )
                                    }
                                }
                            }
                        ) { paddingValues ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(paddingValues)
                                    .background(Color(0xFFF5F7FA))
                            ) {
                                if (showBackup && repository.canPerform(BusinessAction.BACKUP)) {
                                    EncryptedBusinessBackup(repository) { showBackup = false }
                                } else when (selectedTab) {
                                    0 -> if (showCash) CashStatementScreen(repository) { showCash = false }
                                        else DashboardScreen(repository) { showCash = true }
                                    1 -> PosScreen(repository)
                                    2 -> InventoryScreen(repository)
                                    3 -> PurchasesScreen(repository)
                                    4 -> CustomersSuppliersScreen(repository)
                                    5 -> ReportsScreen(repository)
                                }
                            }
                        }
                        if (showRole) {
                            AlertDialog(onDismissRequest = { showRole = false },
                                title = { Text("وضع الصلاحيات التجريبي") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("اختيار الدور مفتوح دون تسجيل دخول. هذه قيود للعمليات التجريبية وليست حماية من مستخدم الجهاز.")
                                        DemoRole.entries.forEach { role ->
                                            FilterChip(selected = repository.demoRole == role,
                                                onClick = { repository.selectDemoRole(role); showRole = false; showCash = false; showBackup = false; selectedTab = 0 },
                                                label = { Text(role.title) })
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
