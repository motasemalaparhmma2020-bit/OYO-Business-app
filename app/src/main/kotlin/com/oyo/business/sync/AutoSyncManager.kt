package com.oyo.business.sync

import androidx.compose.foundation.background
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// 📊 نموذج الفاتورة
data class Invoice(
    val invoiceId: String,
    val customerId: String,
    val amount: Double,
    val items: List<String>,
    val createdAt: String,
    val status: String, // "جديدة", "معالجة", "مكتملة"
    val paymentMethod: String,
    val syncStatus: String // "معلق", "نجح", "فشل"
)

// 📦 نموذج المخزون
data class InventoryItem(
    val itemId: String,
    val name: String,
    val quantity: Int,
    val reorderLevel: Int,
    val lastUpdated: String
)

// 📝 سجل المخزون
data class InventoryLog(
    val logId: String,
    val itemId: String,
    val action: String, // "تقليل", "إضافة", "تعديل"
    val quantity: Int,
    val reason: String, // "بيع", "شراء", "تصحيح"
    val timestamp: String
)

// 🔔 إخطار المزامنة
data class SyncNotification(
    val notificationId: String,
    val type: String, // "دفع", "مخزون", "فاتورة"
    val message: String,
    val timestamp: String,
    val isRead: Boolean = false
)

// 🔄 حالة المزامنة
data class SyncState(
    val isAutoSyncing: Boolean = false,
    val lastSyncTime: String = "أبداً",
    val syncedInvoices: Int = 0,
    val failedInvoices: Int = 0,
    val pendingInvoices: Int = 0,
    val inventory: List<InventoryItem> = emptyList(),
    val syncLogs: List<InventoryLog> = emptyList(),
    val notifications: List<SyncNotification> = emptyList(),
    val successCount: Int = 0,
    val errorMessage: String? = null
)

// 🔄 مدير المزامنة التلقائية
class AutoSyncManager {
    private val _syncState = MutableStateFlow(SyncState())
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val mockInvoices = listOf(
        Invoice("INV_001", "CUST_001", 2500.0, listOf("سكر", "زيت", "ملح"), 
            "2024-12-20 14:30", "جديدة", "نقداً", "معلق"),
        Invoice("INV_002", "CUST_002", 3200.0, listOf("قهوة", "شاي", "نسكافيه"), 
            "2024-12-20 15:45", "جديدة", "حواله", "معلق"),
        Invoice("INV_003", "CUST_003", 1800.0, listOf("أرز", "عدس"), 
            "2024-12-20 16:20", "جديدة", "بطاقة", "معلق")
    )

    private val mockInventory = listOf(
        InventoryItem("ITEM_001", "السكر (كيس 1 كج)", 45, 20, "2024-12-20 10:00"),
        InventoryItem("ITEM_002", "الزيت (لتر)", 30, 15, "2024-12-20 10:00"),
        InventoryItem("ITEM_003", "الملح (كيس 500g)", 60, 25, "2024-12-20 10:00"),
        InventoryItem("ITEM_004", "القهوة (عبوة 200g)", 25, 10, "2024-12-20 10:00"),
    )

    // 🔄 مزامنة تلقائية كاملة
    suspend fun autoUpdateInvoice() {
        _syncState.value = _syncState.value.copy(isAutoSyncing = true)
        delay(1000)

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val currentTime = LocalDateTime.now().format(formatter)
        
        val processedInvoices = mutableListOf<InventoryLog>()
        val notifications = mutableListOf<SyncNotification>()
        var successCount = 0

        // معالجة كل فاتورة
        for (invoice in mockInvoices) {
            delay(300)
            
            // 1. تحديث حالة الفاتورة
            // في التطبيق الفعلي: تحديث Firebase
            
            // 2. تقليل المخزون تلقائياً
            if (invoice.status == "جديدة") {
                val log = InventoryLog(
                    logId = "LOG_${System.currentTimeMillis()}",
                    itemId = "ITEM_001",
                    action = "تقليل",
                    quantity = invoice.items.size,
                    reason = "بيع - فاتورة ${invoice.invoiceId}",
                    timestamp = currentTime
                )
                processedInvoices.add(log)
                
                // 3. إنشاء إخطار
                notifications.add(SyncNotification(
                    notificationId = "NOTIF_${System.currentTimeMillis()}",
                    type = "فاتورة",
                    message = "تم معالجة الفاتورة ${invoice.invoiceId} - ${invoice.amount.toInt()} ريال",
                    timestamp = currentTime
                ))
                
                successCount++
            }
        }

        // تحديث الحالة
        _syncState.value = _syncState.value.copy(
            isAutoSyncing = false,
            lastSyncTime = currentTime,
            syncedInvoices = successCount,
            syncLogs = processedInvoices,
            notifications = notifications,
            successCount = successCount,
            pendingInvoices = mockInvoices.size - successCount
        )
    }

    // 📝 تسجيل الدفع
    suspend fun recordPayment(invoiceId: String, amount: Double, method: String) {
        delay(500)
        
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val currentTime = LocalDateTime.now().format(formatter)
        
        val notification = SyncNotification(
            notificationId = "NOTIF_${System.currentTimeMillis()}",
            type = "دفع",
            message = "تم استقبال دفعة بمبلغ ${amount.toInt()} ريال - الفاتورة: $invoiceId",
            timestamp = currentTime
        )
        
        val newNotifications = _syncState.value.notifications + notification
        _syncState.value = _syncState.value.copy(
            notifications = newNotifications,
            successCount = _syncState.value.successCount + 1
        )
    }

    // 📲 إخطار الطرف الآخر
    suspend fun notifyOtherParty(channel: String, message: String) {
        delay(300)
        println("📢 إرسال عبر $channel: $message")
        // في التطبيق الفعلي: تكامل WhatsApp API أو SMS Gateway
    }

    // 🔄 مزامنة يدوية كاملة
    suspend fun manualFullSync() {
        _syncState.value = _syncState.value.copy(isAutoSyncing = true)
        delay(1500)

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        _syncState.value = _syncState.value.copy(
            isAutoSyncing = false,
            lastSyncTime = LocalDateTime.now().format(formatter),
            inventory = mockInventory
        )
    }

    // ✅ إعادة تعيين
    fun reset() {
        _syncState.value = SyncState()
    }
}

// 🎨 واجهة عرض المزامنة التلقائية
@Composable
fun AutoSyncScreen(manager: AutoSyncManager = remember { AutoSyncManager() }) {
    val state by manager.syncState.collectAsState()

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
                Icons.Default.CloudSync,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🔄 المزامنة التلقائية",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ✅ حالة المزامنة
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("آخر مزامنة:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(state.lastSyncTime, fontWeight = FontWeight.Bold)
                    }
                    if (state.isAutoSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // ✅ إحصائيات
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SyncStatCard(
                "✅ نجح",
                state.syncedInvoices.toString(),
                MaterialTheme.colorScheme.tertiary,
                Modifier.weight(1f)
            )
            SyncStatCard(
                "⏳ معلق",
                state.pendingInvoices.toString(),
                MaterialTheme.colorScheme.secondary,
                Modifier.weight(1f)
            )
            SyncStatCard(
                "❌ فشل",
                state.failedInvoices.toString(),
                MaterialTheme.colorScheme.error,
                Modifier.weight(1f)
            )
        }

        // ✅ سجل الإخطارات
        Text(
            "🔔 الإخطارات (${state.notifications.size})",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.notifications.take(5)) { notification ->
                SyncNotificationItem(notification)
            }
        }
    }
}

@Composable
fun SyncStatCard(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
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
            Text(label, fontSize = 12.sp)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
fun SyncNotificationItem(notification: SyncNotification) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when (notification.type) {
                        "دفع" -> "💰 ${notification.message}"
                        "مخزون" -> "📦 ${notification.message}"
                        else -> "📄 ${notification.message}"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(notification.timestamp, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!notification.isRead) {
                Icon(Icons.Default.Fiber Dot, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
