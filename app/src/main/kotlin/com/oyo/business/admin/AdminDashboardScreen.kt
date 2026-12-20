package com.oyo.business.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// 📋 باقة الاشتراك
data class SubscriptionAdmin(
    val subscriptionId: String,
    val customerId: String,
    val customerName: String,
    val planName: String,
    val monthlyPrice: Double,
    val startDate: String,
    val renewalDate: String,
    val status: String, // "نشطة", "معلقة", "ملغاة"
    val autoRenew: Boolean
)

// 💳 تحقق الدفع
data class PaymentVerification(
    val paymentId: String,
    val amount: Double,
    val method: String,
    val status: String, // "معلقة", "موثقة", "مرفوضة"
    val proofUrl: String,
    val notes: String,
    val submittedAt: String
)

// 📦 باقة الاشتراك (للإدارة)
data class SubscriptionPackageAdmin(
    val packageId: String,
    val name: String,
    val monthlyPrice: Double,
    val features: List<String>,
    val isActive: Boolean
)

// 📊 إحصائيات الإدارة
data class AdminStatistics(
    val totalCustomers: Int = 0,
    val activeSubscriptions: Int = 0,
    val totalRevenue: Double = 0.0,
    val pendingPayments: Int = 0,
    val monthlyRevenue: Double = 0.0,
    val newCustomersThisMonth: Int = 0
)

// 📱 حالة لوحة التحكم
data class AdminDashboardState(
    val subscriptions: List<SubscriptionAdmin> = emptyList(),
    val payments: List<PaymentVerification> = emptyList(),
    val packages: List<SubscriptionPackageAdmin> = emptyList(),
    val statistics: AdminStatistics = AdminStatistics(),
    val selectedSubscription: SubscriptionAdmin? = null,
    val selectedPayment: PaymentVerification? = null
)

// 🎛️ مدير لوحة التحكم
class AdminDashboardManager {
    private val _dashboardState = MutableStateFlow(AdminDashboardState())
    val dashboardState: StateFlow<AdminDashboardState> = _dashboardState.asStateFlow()

    // تدفق منفصل للإحصائيات
    private val _statistics = MutableStateFlow(AdminStatistics(
        totalCustomers = 450,
        activeSubscriptions = 380,
        totalRevenue = 1250000.0,
        pendingPayments = 25,
        monthlyRevenue = 95000.0,
        newCustomersThisMonth = 45
    ))
    val statistics: StateFlow<AdminStatistics> = _statistics.asStateFlow()

    private val mockSubscriptions = listOf(
        SubscriptionAdmin("SUB_001", "CUST_001", "أحمد علي", "الاشتراك الذهبي", 1000.0, 
            "2024-01-01", "2025-01-01", "نشطة", true),
        SubscriptionAdmin("SUB_002", "CUST_002", "فاطمة محمد", "الاشتراك الفضي", 500.0, 
            "2024-02-15", "2025-02-15", "نشطة", true),
        SubscriptionAdmin("SUB_003", "CUST_003", "محمود يوسف", "مع وكيل AI", 1000.0, 
            "2024-03-01", "2025-03-01", "معلقة", false),
    )

    private val mockPayments = listOf(
        PaymentVerification("PAY_001", 1000.0, "حواله", "معلقة", "URL_1", "صورة الحواله", "2024-12-19"),
        PaymentVerification("PAY_002", 500.0, "بطاقة", "موثقة", "URL_2", "دفع بطاقة", "2024-12-18"),
        PaymentVerification("PAY_003", 1000.0, "حواله", "مرفوضة", "URL_3", "رقم حواله خاطئ", "2024-12-17"),
    )

    private val mockPackages = listOf(
        SubscriptionPackageAdmin("PKG_001", "الاشتراك العادي", 500.0, 
            listOf("فواتير", "مخزون", "تقارير"), true),
        SubscriptionPackageAdmin("PKG_002", "مع وكيل AI", 1000.0, 
            listOf("فواتير", "مخزون", "تقارير", "وكيل AI ذكي"), true),
        SubscriptionPackageAdmin("PKG_003", "الخطة الفضية", 750.0, 
            listOf("فواتير", "مخزون", "تقارير", "فروع متعددة"), true),
    )

    init {
        _dashboardState.value = _dashboardState.value.copy(
            subscriptions = mockSubscriptions,
            payments = mockPayments,
            packages = mockPackages,
            statistics = _statistics.value
        )
    }

    suspend fun suspendSubscription(subscriptionId: String) {
        delay(500)
        val updated = _dashboardState.value.subscriptions.map { 
            if (it.subscriptionId == subscriptionId) it.copy(status = "ملغاة")
            else it
        }
        _dashboardState.value = _dashboardState.value.copy(subscriptions = updated)
    }

    suspend fun verifyPayment(paymentId: String, isApproved: Boolean) {
        delay(400)
        val updated = _dashboardState.value.payments.map {
            if (it.paymentId == paymentId) 
                it.copy(status = if (isApproved) "موثقة" else "مرفوضة")
            else it
        }
        _dashboardState.value = _dashboardState.value.copy(payments = updated)
    }

    suspend fun updatePackage(packageId: String, newPrice: Double) {
        delay(300)
        val updated = _dashboardState.value.packages.map {
            if (it.packageId == packageId) it.copy(monthlyPrice = newPrice)
            else it
        }
        _dashboardState.value = _dashboardState.value.copy(packages = updated)
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun AdminDashboardScreen(manager: AdminDashboardManager = remember { AdminDashboardManager() }) {
    val state by manager.dashboardState.collectAsState()
    val stats by manager.statistics.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // ✅ الرأس
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.AdminPanelSettings,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🎛️ لوحة الإدارة",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ✅ تبويبات
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("نظرة عامة") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الاشتراكات") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("الدفعات") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("الباقات") })
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ محتوى التبويبات
        when (selectedTab) {
            0 -> OverviewTab(stats)
            1 -> SubscriptionsTab(manager, state)
            2 -> PaymentsTab(manager, state)
            3 -> PackagesTab(manager, state)
        }
    }
}

@Composable
fun OverviewTab(stats: AdminStatistics) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("📊 الإحصائيات الرئيسية", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatOverviewCard("👥 العملاء", stats.totalCustomers.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                StatOverviewCard("✅ نشطة", stats.activeSubscriptions.toString(), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatOverviewCard("💰 الإيرادات", "${(stats.totalRevenue / 1000).toInt()}K ريال", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                StatOverviewCard("⏳ معلقة", stats.pendingPayments.toString(), MaterialTheme.colorScheme.error, Modifier.weight(1f))
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("🗓️ هذا الشهر", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("الإيرادات الشهرية", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${stats.monthlyRevenue.toInt()} ريال", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("عملاء جدد", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stats.newCustomersThisMonth.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatOverviewCard(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
fun SubscriptionsTab(manager: AdminDashboardManager, state: AdminDashboardState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.subscriptions) { subscription ->
            SubscriptionCard(subscription) { 
                // في تطبيق حقيقي: LaunchedEffect
            }
        }
    }
}

@Composable
fun SubscriptionCard(subscription: SubscriptionAdmin, onSuspend: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(subscription.customerName, fontWeight = FontWeight.Bold)
                    Text(subscription.planName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(subscription.status)
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("السعر الشهري", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${subscription.monthlyPrice.toInt()} ريال", fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("تجديد في", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(subscription.renewalDate, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                Button(onClick = onSuspend, modifier = Modifier.weight(1f)) {
                    Text("إيقاف", fontSize = 12.sp)
                }
                Button(
                    onClick = { },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Text("تعديل", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun StatusBadge(status: String) {
    Surface(
        color = when (status) {
            "نشطة" -> MaterialTheme.colorScheme.tertiary
            "معلقة" -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.error
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            status,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onTertiary
        )
    }
}

@Composable
fun PaymentsTab(manager: AdminDashboardManager, state: AdminDashboardState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.payments) { payment ->
            PaymentCard(payment) { isApproved ->
                // في تطبيق حقيقي: LaunchedEffect
            }
        }
    }
}

@Composable
fun PaymentCard(payment: PaymentVerification, onVerify: (Boolean) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("${payment.amount.toInt()} ريال", fontWeight = FontWeight.Bold)
                    Text("عبر: ${payment.method}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(payment.status)
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            Text("ملاحظات: ${payment.notes}", fontSize = 10.sp, modifier = Modifier.padding(bottom = 12.dp))

            if (payment.status == "معلقة") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onVerify(true) }, modifier = Modifier.weight(1f)) {
                        Text("موافقة", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onVerify(false) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("رفض", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PackagesTab(manager: AdminDashboardManager, state: AdminDashboardState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.packages) { package ->
            PackageCard(package) { newPrice ->
                // في تطبيق حقيقي: LaunchedEffect
            }
        }
    }
}

@Composable
fun PackageCard(pkg: SubscriptionPackageAdmin, onUpdatePrice: (Double) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(pkg.name, fontWeight = FontWeight.Bold)
                if (pkg.isActive) {
                    Surface(color = MaterialTheme.colorScheme.tertiary, shape = MaterialTheme.shapes.small) {
                        Text("مفعل", modifier = Modifier.padding(4.dp), fontSize = 10.sp)
                    }
                }
            }

            Text("${pkg.monthlyPrice.toInt()} ريال/شهر", fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp), fontSize = 14.sp)

            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                pkg.features.forEach { feature ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(feature, fontSize = 11.sp)
                    }
                }
            }

            Button(onClick = { }, modifier = Modifier.fillMaxWidth()) {
                Text("تعديل السعر", fontSize = 12.sp)
            }
        }
    }
}
