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
import com.oyoplast.myoyobusinessapp.ui.screens.*
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoTheme

enum class AppMode { NONE, BUSINESS, PERSONAL }

@Composable
fun MainAppScreen(storage: BusinessStore? = null) {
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
    var selectedTab by remember { mutableStateOf(0) }
    var showCash by remember { mutableStateOf(false) }
    val businessTabs = listOf("الرئيسية", "نقاط البيع", "المخزون", "المشتريات", "العملاء والموردين", "التقارير")

    OyoTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                when (appMode) {
                    AppMode.NONE -> {
                        ModeSelectionScreen(
                            onSelectBusiness = { appMode = AppMode.BUSINESS; selectedTab = 0; showCash = false },
                            onSelectPersonal = { appMode = AppMode.PERSONAL }
                        )
                    }
                    AppMode.PERSONAL -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Surface(color = Color.White, shadowElevation = 1.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("أويو للأفراد والعائلات", fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                    TextButton(onClick = { appMode = AppMode.NONE }) { Text("تغيير الحساب") }
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                PersonalFinanceScreen()
                            }
                        }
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
                                        TextButton(onClick = { appMode = AppMode.NONE }) { Text("تغيير الحساب") }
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
                                            onClick = { selectedTab = index; showCash = false },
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
                                when (selectedTab) {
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
                    }
                }
            }
        }
    }
}
