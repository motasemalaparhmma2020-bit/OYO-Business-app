package com.oyo.business.offline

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

// 📦 بيانات بدون إنترنت
data class OfflineData(
    val dataId: String,
    val type: String, // "invoice", "payment", "inventory"
    val content: String,
    val timestamp: String,
    val size: Long // بالبايتات
)

// 🔄 عنصر قائمة المزامنة
data class SyncQueue(
    val queueId: String,
    val dataId: String,
    val action: String, // "upload", "download", "delete"
    val status: String, // "pending", "syncing", "completed", "failed"
    val attempts: Int = 0,
    val maxAttempts: Int = 3,
    val lastAttempt: String? = null,
    val error: String? = null
)

// 📊 حالة بدون إنترنت
data class OfflineStatus(
    val isOnline: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val localDataSize: Long = 0,
    val totalDataCount: Int = 0,
    val syncedCount: Int = 0,
    val failedCount: Int = 0,
    val pendingCount: Int = 0,
    val lastSyncTime: String = "أبداً",
    val syncSuccessRate: Double = 0.0
)

// 📋 سجل المزامنة
data class SyncLog(
    val logId: String,
    val action: String,
    val timestamp: String,
    val status: String, // "success", "failed", "pending"
    val details: String,
    val dataSize: Long
)

// 📱 حالة المزامنة بدون إنترنت
data class OfflineSyncState(
    val status: OfflineStatus = OfflineStatus(),
    val offlineData: List<OfflineData> = emptyList(),
    val syncQueue: List<SyncQueue> = emptyList(),
    val syncLogs: List<SyncLog> = emptyList(),
    val isAutoSyncing: Boolean = false
)

// 🔄 مدير المزامنة بدون إنترنت
class OfflineSyncManager {
    private val _offlineSyncState = MutableStateFlow(OfflineSyncState())
    val offlineSyncState: StateFlow<OfflineSyncState> = _offlineSyncState.asStateFlow()

    private val mockOfflineData = listOf(
        OfflineData("DATA_001", "invoice", "فاتورة من أحمد علي - 2500 ريال", "2024-12-20 14:30", 1024),
        OfflineData("DATA_002", "payment", "دفعة نقداً - 1000 ريال", "2024-12-20 14:45", 512),
        OfflineData("DATA_003", "inventory", "تقليل السكر - 50 وحدة", "2024-12-20 15:00", 256),
    )

    private val mockSyncQueue = listOf(
        SyncQueue("QUEUE_001", "DATA_001", "upload", "syncing", 0, 3, "2024-12-20 15:30"),
        SyncQueue("QUEUE_002", "DATA_002", "upload", "pending", 0, 3),
        SyncQueue("QUEUE_003", "DATA_003", "upload", "pending", 0, 3),
    )

    private val mockSyncLogs = listOf(
        SyncLog("LOG_001", "فاتورة تم تحميلها", "2024-12-20 10:00", "success", "تم رفع الفاتورة بنجاح", 2048),
        SyncLog("LOG_002", "دفعة تم تحميلها", "2024-12-20 10:15", "success", "تم رفع الدفعة بنجاح", 1024),
        SyncLog("LOG_003", "فشل التحميل", "2024-12-20 10:30", "failed", "خطأ في الاتصال - إعادة المحاولة", 512),
    )

    init {
        val status = OfflineStatus(
            isOnline = false,
            autoSyncEnabled = true,
            localDataSize = mockOfflineData.sumOf { it.size },
            totalDataCount = mockOfflineData.size,
            syncedCount = 2,
            failedCount = 1,
            pendingCount = 0,
            syncSuccessRate = 90.0
        )

        _offlineSyncState.value = _offlineSyncState.value.copy(
            status = status,
            offlineData = mockOfflineData,
            syncQueue = mockSyncQueue,
            syncLogs = mockSyncLogs
        )
    }

    suspend fun startAutoSync() {
        _offlineSyncState.value = _offlineSyncState.value.copy(isAutoSyncing = true)
        delay(1500)

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val newStatus = _offlineSyncState.value.status.copy(
            lastSyncTime = LocalDateTime.now().format(formatter),
            isOnline = true
        )

        _offlineSyncState.value = _offlineSyncState.value.copy(
            status = newStatus,
            isAutoSyncing = false
        )
    }

    suspend fun manualSync() {
        _offlineSyncState.value = _offlineSyncState.value.copy(isAutoSyncing = true)
        delay(2000)

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        
        // محاكاة المزامنة
        val updatedQueue = _offlineSyncState.value.syncQueue.map {
            it.copy(status = "completed", attempts = it.attempts + 1)
        }

        val newStatus = _offlineSyncState.value.status.copy(
            lastSyncTime = LocalDateTime.now().format(formatter),
            syncedCount = _offlineSyncState.value.status.syncedCount + updatedQueue.size,
            pendingCount = 0
        )

        _offlineSyncState.value = _offlineSyncState.value.copy(
            syncQueue = updatedQueue,
            status = newStatus,
            isAutoSyncing = false
        )
    }

    suspend fun retrySync(queueId: String) {
        delay(800)

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        
        val updatedQueue = _offlineSyncState.value.syncQueue.map {
            if (it.queueId == queueId) {
                it.copy(
                    status = if (Math.random() > 0.2) "completed" else "failed",
                    attempts = it.attempts + 1,
                    lastAttempt = LocalDateTime.now().format(formatter)
                )
            } else it
        }

        _offlineSyncState.value = _offlineSyncState.value.copy(syncQueue = updatedQueue)
    }

    suspend fun clearOfflineData() {
        delay(500)
        _offlineSyncState.value = _offlineSyncState.value.copy(
            offlineData = emptyList(),
            status = _offlineSyncState.value.status.copy(localDataSize = 0, totalDataCount = 0)
        )
    }

    fun toggleAutoSync(enabled: Boolean) {
        val newStatus = _offlineSyncState.value.status.copy(autoSyncEnabled = enabled)
        _offlineSyncState.value = _offlineSyncState.value.copy(status = newStatus)
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun OfflineSyncScreen(manager: OfflineSyncManager = remember { OfflineSyncManager() }) {
    val state by manager.offlineSyncState.collectAsState()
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
                Icons.Default.CloudOff,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🔌 المزامنة بدون إنترنت",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ✅ حالة الاتصال
        ConnectionStatusCard(state.status)

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ تبويبات
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الحالة") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("قائمة الانتظار") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("السجلات") })
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ محتوى التبويبات
        when (selectedTab) {
            0 -> StatusTab(manager, state)
            1 -> QueueTab(manager, state)
            2 -> LogsTab(state)
        }
    }
}

@Composable
fun ConnectionStatusCard(status: OfflineStatus) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (status.isOnline) 
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
            else
                MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (status.isOnline) "🟢 متصل بالإنترنت" else "🔴 بدون إنترنت",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    "آخر مزامنة: ${status.lastSyncTime}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (status.isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                null,
                modifier = Modifier.size(32.dp),
                tint = if (status.isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun StatusTab(manager: OfflineSyncManager, state: OfflineSyncState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // إحصائيات
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusStatCard(
                    "✅ مزامن",
                    state.status.syncedCount.toString(),
                    MaterialTheme.colorScheme.tertiary,
                    Modifier.weight(1f)
                )
                StatusStatCard(
                    "⏳ معلق",
                    state.status.pendingCount.toString(),
                    MaterialTheme.colorScheme.secondary,
                    Modifier.weight(1f)
                )
                StatusStatCard(
                    "❌ فشل",
                    state.status.failedCount.toString(),
                    MaterialTheme.colorScheme.error,
                    Modifier.weight(1f)
                )
            }
        }

        // معلومات التخزين
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("💾 معلومات التخزين", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("إجمالي البيانات:", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${state.status.totalDataCount} عنصر", fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("حجم التخزين:", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${state.status.localDataSize / 1024} KB", fontWeight = FontWeight.Bold)
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (state.status.syncedCount.toFloat() / state.status.totalDataCount) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // أزرار التحكم
        item {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("🔄 مزامنة يدوية")
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { manager.toggleAutoSync(!state.status.autoSyncEnabled) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.status.autoSyncEnabled)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Text("🤖 تلقائي: ${if (state.status.autoSyncEnabled) "مفعل" else "معطل"}", fontSize = 11.sp)
                    }

                    Button(
                        onClick = { },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("🗑️ حذف", fontSize = 11.sp)
                    }
                }
            }
        }

        // معدل النجاح
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("📊 معدل النجاح", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${state.status.syncSuccessRate.toInt()}%", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("ممتاز", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }

                    LinearProgressIndicator(
                        progress = { state.status.syncSuccessRate.toFloat() / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun StatusStatCard(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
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
fun QueueTab(manager: OfflineSyncManager, state: OfflineSyncState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.syncQueue) { item ->
            QueueItemCard(item) { queueId ->
                // في تطبيق حقيقي: LaunchedEffect
            }
        }
    }
}

@Composable
fun QueueItemCard(item: SyncQueue, onRetry: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (item.status) {
                "completed" -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
                "syncing" -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f)
                "failed" -> MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${item.action.uppercase()} - ${item.dataId}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("محاولات: ${item.attempts}/${item.maxAttempts}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(item.status)
            }

            if (item.error != null) {
                Text("خطأ: ${item.error}", fontSize = 10.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }

            if (item.status == "failed") {
                Button(
                    onClick = { onRetry(item.queueId) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("إعادة محاولة", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun StatusBadge(status: String) {
    Surface(
        color = when (status) {
            "completed" -> MaterialTheme.colorScheme.tertiary
            "syncing" -> MaterialTheme.colorScheme.secondary
            "failed" -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            when (status) {
                "completed" -> "✅ مكتمل"
                "syncing" -> "🔄 جارٍ"
                "failed" -> "❌ فشل"
                else -> "⏳ معلق"
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            fontSize = 10.sp
        )
    }
}

@Composable
fun LogsTab(state: OfflineSyncState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(state.syncLogs) { log ->
            LogItemCard(log)
        }
    }
}

@Composable
fun LogItemCard(log: SyncLog) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (log.status) {
                "success" -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
                "failed" -> MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(log.action, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(log.details, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(log.timestamp, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    when (log.status) {
                        "success" -> "✅"
                        "failed" -> "❌"
                        else -> "⏳"
                    },
                    fontSize = 16.sp
                )
                Text("${log.dataSize / 1024} KB", fontSize = 9.sp)
            }
        }
    }
}
