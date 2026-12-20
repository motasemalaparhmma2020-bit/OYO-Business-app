package com.oyo.business.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// 🔔 نموذج الإخطار
data class AppNotification(
    val notificationId: String,
    val type: String, // "payment", "subscription", "order", "inventory"
    val title: String,
    val message: String,
    val timestamp: String,
    val isRead: Boolean = false,
    val priority: String = "normal", // "low", "normal", "high", "urgent"
    val actionUrl: String? = null
)

// ⚙️ إعدادات الإخطار
data class NotificationSetting(
    val type: String,
    val pushEnabled: Boolean = true,
    val emailEnabled: Boolean = false,
    val smsEnabled: Boolean = false,
    val frequency: String = "immediate" // "immediate", "daily", "weekly"
)

// 📊 إحصائيات الإخطارات
data class NotificationStatistics(
    val totalNotifications: Int = 0,
    val unreadCount: Int = 0,
    val highPriorityCount: Int = 0,
    val paymentCount: Int = 0,
    val subscriptionCount: Int = 0,
    val orderCount: Int = 0,
    val inventoryCount: Int = 0
)

// 📱 حالة الإخطارات
data class NotificationState(
    val notifications: List<AppNotification> = emptyList(),
    val settings: List<NotificationSetting> = emptyList(),
    val statistics: NotificationStatistics = NotificationStatistics(),
    val selectedFilter: String = "all" // "all", "unread", "high"
)

// 🔔 مدير الإخطارات
class NotificationManager {
    private val _notificationState = MutableStateFlow(NotificationState())
    val notificationState: StateFlow<NotificationState> = _notificationState.asStateFlow()

    // تدفق منفصل للإحصائيات
    private val _statistics = MutableStateFlow(NotificationStatistics())
    val statistics: StateFlow<NotificationStatistics> = _statistics.asStateFlow()

    private val mockNotifications = listOf(
        AppNotification(
            "NOTIF_001",
            "payment",
            "دفعة تمت بنجاح",
            "تم استقبال دفعة بمبلغ 1000 ريال من أحمد علي",
            "منذ 5 دقائق",
            false,
            "high"
        ),
        AppNotification(
            "NOTIF_002",
            "subscription",
            "تنبيه التجديد",
            "اشتراكك سينتهي بعد 7 أيام - تجدد الآن للحفاظ على الخدمة",
            "منذ 1 ساعة",
            false,
            "high"
        ),
        AppNotification(
            "NOTIF_003",
            "order",
            "طلب جديد",
            "تم استقبال طلب داخلي من فرع صنعاء - 2500 ريال",
            "منذ 2 ساعة",
            true,
            "normal"
        ),
        AppNotification(
            "NOTIF_004",
            "inventory",
            "تحذير من المخزون",
            "السكر قارب على النفاد - متبقي 15 وحدة فقط",
            "منذ 3 ساعات",
            true,
            "urgent"
        ),
    )

    private val mockSettings = listOf(
        NotificationSetting("payment", true, true, true, "immediate"),
        NotificationSetting("subscription", true, true, false, "immediate"),
        NotificationSetting("order", true, false, false, "immediate"),
        NotificationSetting("inventory", true, false, true, "daily"),
    )

    init {
        val stats = calculateStatistics()
        _notificationState.value = _notificationState.value.copy(
            notifications = mockNotifications,
            settings = mockSettings,
            statistics = stats
        )
        _statistics.value = stats
    }

    private fun calculateStatistics(): NotificationStatistics {
        return NotificationStatistics(
            totalNotifications = mockNotifications.size,
            unreadCount = mockNotifications.count { !it.isRead },
            highPriorityCount = mockNotifications.count { it.priority in listOf("high", "urgent") },
            paymentCount = mockNotifications.count { it.type == "payment" },
            subscriptionCount = mockNotifications.count { it.type == "subscription" },
            orderCount = mockNotifications.count { it.type == "order" },
            inventoryCount = mockNotifications.count { it.type == "inventory" }
        )
    }

    fun markAsRead(notificationId: String) {
        val updated = _notificationState.value.notifications.map {
            if (it.notificationId == notificationId) it.copy(isRead = true)
            else it
        }
        _notificationState.value = _notificationState.value.copy(
            notifications = updated,
            statistics = calculateStatistics()
        )
        _statistics.value = calculateStatistics()
    }

    fun markAllAsRead() {
        val updated = _notificationState.value.notifications.map { it.copy(isRead = true) }
        _notificationState.value = _notificationState.value.copy(
            notifications = updated,
            statistics = calculateStatistics()
        )
        _statistics.value = calculateStatistics()
    }

    fun updateSetting(type: String, setting: NotificationSetting) {
        val updated = _notificationState.value.settings.map {
            if (it.type == type) setting else it
        }
        _notificationState.value = _notificationState.value.copy(settings = updated)
    }

    fun deleteNotification(notificationId: String) {
        val updated = _notificationState.value.notifications.filter { it.notificationId != notificationId }
        _notificationState.value = _notificationState.value.copy(
            notifications = updated,
            statistics = calculateStatistics()
        )
        _statistics.value = calculateStatistics()
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun NotificationsScreen(manager: NotificationManager = remember { NotificationManager() }) {
    val state by manager.notificationState.collectAsState()
    val stats by manager.statistics.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // ✅ الرأس مع الإحصائيات
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        "🔔 الإخطارات",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${stats.unreadCount} إخطار جديد",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (stats.unreadCount > 0) {
                Badge {
                    Text(stats.unreadCount.toString())
                }
            }
        }

        // ✅ الإحصائيات السريعة
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NotificationStatBadge("💰", stats.paymentCount.toString(), Modifier.weight(1f))
            NotificationStatBadge("📋", stats.subscriptionCount.toString(), Modifier.weight(1f))
            NotificationStatBadge("🛒", stats.orderCount.toString(), Modifier.weight(1f))
            NotificationStatBadge("📦", stats.inventoryCount.toString(), Modifier.weight(1f))
        }

        // ✅ تبويبات
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("الكل") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { 
                    Row {
                        Text("الجديد")
                        if (stats.unreadCount > 0) {
                            Badge(modifier = Modifier.padding(start = 4.dp)) {
                                Text(stats.unreadCount.toString(), fontSize = 10.sp)
                            }
                        }
                    }
                }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { 
                    Row {
                        Text("مهم")
                        if (stats.highPriorityCount > 0) {
                            Badge(modifier = Modifier.padding(start = 4.dp)) {
                                Text(stats.highPriorityCount.toString(), fontSize = 10.sp)
                            }
                        }
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ محتوى التبويبات
        when (selectedTab) {
            0 -> NotificationsTab(manager, state.notifications)
            1 -> NotificationsTab(manager, state.notifications.filter { !it.isRead })
            2 -> NotificationsTab(manager, state.notifications.filter { it.priority in listOf("high", "urgent") })
        }
    }
}

@Composable
fun NotificationStatBadge(emoji: String, count: String, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .padding(8.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(emoji, fontSize = 16.sp)
            Text(count, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
fun NotificationsTab(manager: NotificationManager, notifications: List<AppNotification>) {
    if (notifications.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Notifications, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Text("لا توجد إخطارات", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("قريباً ستظهر الإخطارات الجديدة هنا", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(notifications) { notification ->
                NotificationCard(notification) {
                    manager.markAsRead(notification.notificationId)
                }
            }
        }
    }
}

@Composable
fun NotificationCard(notification: AppNotification, onRead: () -> Unit) {
    val backgroundColor = when {
        !notification.isRead -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    val borderColor = when (notification.priority) {
        "urgent" -> MaterialTheme.colorScheme.error
        "high" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRead() },
        colors = CardDefaults.cardColors(containerColor = backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // 🎨 الأيقونة
            Surface(
                color = when (notification.type) {
                    "payment" -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
                    "subscription" -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f)
                    "order" -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f)
                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                },
                shape = androidx.compose.foundation.shape.CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        when (notification.type) {
                            "payment" -> "💰"
                            "subscription" -> "📋"
                            "order" -> "🛒"
                            else -> "📦"
                        },
                        fontSize = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // 📝 المحتوى
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        notification.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        notification.timestamp,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    notification.message,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                // 🔴 مؤشر الأولوية
                if (notification.priority in listOf("high", "urgent")) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = when (notification.priority) {
                                "urgent" -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.secondary
                            },
                            shape = androidx.compose.foundation.shape.CircleShape,
                            modifier = Modifier.size(6.dp)
                        ) {}
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (notification.priority == "urgent") "عاجل" else "مهم",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (notification.priority) {
                                "urgent" -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.secondary
                            }
                        )
                    }
                }
            }

            // 🔵 نقطة عدم القراءة
            if (!notification.isRead) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.size(8.dp)
                ) {}
            }
        }
    }
}

// ⚙️ شاشة الإعدادات
@Composable
fun NotificationSettingsScreen(manager: NotificationManager = remember { NotificationManager() }) {
    val state by manager.notificationState.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "⚙️ إعدادات الإخطارات",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        items(state.settings) { setting ->
            SettingCard(setting) { updated ->
                manager.updateSetting(setting.type, updated)
            }
        }
    }
}

@Composable
fun SettingCard(setting: NotificationSetting, onUpdate: (NotificationSetting) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                when (setting.type) {
                    "payment" -> "💰 الدفعات"
                    "subscription" -> "📋 الاشتراكات"
                    "order" -> "🛒 الطلبات"
                    else -> "📦 المخزون"
                },
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Notifications, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إشعارات", fontSize = 12.sp)
                }
                Checkbox(
                    checked = setting.pushEnabled,
                    onCheckedChange = { onUpdate(setting.copy(pushEnabled = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Email, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("بريد", fontSize = 12.sp)
                }
                Checkbox(
                    checked = setting.emailEnabled,
                    onCheckedChange = { onUpdate(setting.copy(emailEnabled = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sms, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("رسائل", fontSize = 12.sp)
                }
                Checkbox(
                    checked = setting.smsEnabled,
                    onCheckedChange = { onUpdate(setting.copy(smsEnabled = it)) }
                )
            }
        }
    }
}
