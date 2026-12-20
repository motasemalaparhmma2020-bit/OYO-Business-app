package com.oyo.business.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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

// 📱 بيانات العميل الكاملة
data class CustomerProfile(
    val customerId: String,
    val name: String,
    val phone: String,
    val email: String,
    val address: String,
    val joinDate: String,
    val totalSpent: Double,
    val totalInvoices: Int,
    val lastPurchaseDate: String,
    val creditLimit: Double,
    val currentCredit: Double,
    val loyaltyPoints: Int
)

data class OrderHistory(
    val orderId: String,
    val date: String,
    val amount: Double,
    val items: Int,
    val status: String, // "مكتملة", "معلقة", "ملغاة"
    val paymentMethod: String
)

data class CustomerSearchState(
    val phoneNumber: String = "",
    val isSearching: Boolean = false,
    val customerFound: CustomerProfile? = null,
    val orderHistory: List<OrderHistory> = emptyList(),
    val error: String? = null,
    val totalOrders: Int = 0,
    val averageOrderValue: Double = 0.0
)

// 🔍 مدير البحث عن العملاء
class CustomerSearchManager {
    private val _searchState = MutableStateFlow(CustomerSearchState())
    val searchState: StateFlow<CustomerSearchState> = _searchState.asStateFlow()

    // قاعدة بيانات وهمية
    private val mockCustomers = mapOf(
        "774997589" to CustomerProfile(
            customerId = "CUST_001",
            name = "أحمد علي الأهدل",
            phone = "+967774997589",
            email = "ahmed@business.com",
            address = "صنعاء - الشيخ عثمان",
            joinDate = "2023-01-15",
            totalSpent = 150000.0,
            totalInvoices = 85,
            lastPurchaseDate = "2024-12-19",
            creditLimit = 50000.0,
            currentCredit = 25000.0,
            loyaltyPoints = 1500
        ),
        "774112233" to CustomerProfile(
            customerId = "CUST_002",
            name = "فاطمة محمد العمري",
            phone = "+967774112233",
            email = "fatima@retail.com",
            address = "صنعاء - جيهان",
            joinDate = "2023-03-20",
            totalSpent = 95000.0,
            totalInvoices = 52,
            lastPurchaseDate = "2024-12-18",
            creditLimit = 30000.0,
            currentCredit = 10000.0,
            loyaltyPoints = 950
        ),
        "774334455" to CustomerProfile(
            customerId = "CUST_003",
            name = "محمود يوسف الحاج",
            phone = "+967774334455",
            email = "mahmoud@store.com",
            address = "صنعاء - الوحدة",
            joinDate = "2023-06-10",
            totalSpent = 200000.0,
            totalInvoices = 120,
            lastPurchaseDate = "2024-12-20",
            creditLimit = 60000.0,
            currentCredit = 35000.0,
            loyaltyPoints = 2000
        )
    )

    // عينات من الطلبات
    private fun getMockOrderHistory(customerId: String): List<OrderHistory> {
        return listOf(
            OrderHistory("INV_001", "2024-12-20", 2500.0, 15, "مكتملة", "نقداً"),
            OrderHistory("INV_002", "2024-12-18", 3200.0, 20, "مكتملة", "حواله"),
            OrderHistory("INV_003", "2024-12-15", 1800.0, 10, "مكتملة", "بطاقة"),
            OrderHistory("INV_004", "2024-12-10", 4100.0, 25, "مكتملة", "نقداً"),
            OrderHistory("INV_005", "2024-12-08", 2900.0, 18, "مكتملة", "حواله"),
            OrderHistory("INV_006", "2024-12-05", 3500.0, 22, "مكتملة", "نقداً"),
            OrderHistory("INV_007", "2024-12-01", 2200.0, 14, "مكتملة", "بطاقة"),
            OrderHistory("INV_008", "2024-11-28", 3800.0, 24, "مكتملة", "نقداً"),
            OrderHistory("INV_009", "2024-11-25", 2600.0, 16, "مكتملة", "حواله"),
            OrderHistory("INV_010", "2024-11-20", 4300.0, 27, "مكتملة", "نقداً")
        )
    }

    suspend fun searchByPhoneNumber(phoneNumber: String) {
        _searchState.value = _searchState.value.copy(isSearching = true, error = null)
        delay(800) // محاكاة التأخير

        val lastDigits = phoneNumber.takeLast(9)
        val customer = mockCustomers.values.find { it.phone.endsWith(lastDigits) }

        if (customer != null) {
            val orders = getMockOrderHistory(customer.customerId)
            val avgValue = if (orders.isNotEmpty()) 
                orders.map { it.amount }.average() 
            else 0.0

            _searchState.value = _searchState.value.copy(
                phoneNumber = phoneNumber,
                isSearching = false,
                customerFound = customer,
                orderHistory = orders,
                totalOrders = orders.size,
                averageOrderValue = avgValue
            )
        } else {
            _searchState.value = _searchState.value.copy(
                phoneNumber = phoneNumber,
                isSearching = false,
                customerFound = null,
                error = "لم يتم العثور على عميل برقم جوال: $phoneNumber"
            )
        }
    }

    fun reset() {
        _searchState.value = CustomerSearchState()
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun CustomerSearchScreen(manager: CustomerSearchManager = remember { CustomerSearchManager() }) {
    val state by manager.searchState.collectAsState()
    var phoneInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ✅ رأس الشاشة
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🔍 بحث العملاء",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // ✅ حقل البحث
        OutlinedTextField(
            value = phoneInput,
            onValueChange = { phoneInput = it },
            label = { Text("رقم الجوال") },
            placeholder = { Text("774997589") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            leadingIcon = { Icon(Icons.Default.Phone, null) },
            singleLine = true,
            enabled = !state.isSearching
        )

        // ✅ زر البحث
        Button(
            onClick = {
                if (phoneInput.isNotEmpty()) {
                    // محاكاة التنفيذ المتزامن
                    // في التطبيق الفعلي: LaunchedEffect
                    phoneInput = phoneInput
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(bottom = 16.dp),
            enabled = phoneInput.isNotEmpty() && !state.isSearching
        ) {
            if (state.isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("البحث", fontSize = 16.sp)
            }
        }

        // ✅ عرض الأخطاء
        if (state.error != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(state.error!!, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        // ✅ عرض بيانات العميل
        if (state.customerFound != null) {
            val customer = state.customerFound!!
            
            // بطاقة البيانات الأساسية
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
                            Text(customer.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(customer.phone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.Person, null, Modifier.size(32.dp))
                    }

                    Divider(modifier = Modifier.padding(vertical = 12.dp))

                    // البيانات التفصيلية
                    CustomerDetailRow("📧 البريد:", customer.email)
                    CustomerDetailRow("📍 العنوان:", customer.address)
                    CustomerDetailRow("📅 تاريخ الانضمام:", customer.joinDate)
                    CustomerDetailRow("🛒 آخر شراء:", customer.lastPurchaseDate)
                }
            }

            // إحصائيات العميل
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatisticCard(
                    icon = "💰",
                    title = "إجمالي الإنفاق",
                    value = "${customer.totalSpent.toInt()} ريال",
                    modifier = Modifier.weight(1f)
                )
                StatisticCard(
                    icon = "🧾",
                    title = "عدد الفواتير",
                    value = customer.totalInvoices.toString(),
                    modifier = Modifier.weight(1f)
                )
                StatisticCard(
                    icon = "⭐",
                    title = "نقاط الولاء",
                    value = customer.loyaltyPoints.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            // حد الائتمان
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("💳 معلومات الائتمان", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("الحد المتاح:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${customer.creditLimit.toInt()} ريال", fontWeight = FontWeight.Bold)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("الائتمان المستخدم:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${customer.currentCredit.toInt()} ريال", fontWeight = FontWeight.Bold)
                        }
                    }

                    // شريط التقدم
                    val usagePercent = (customer.currentCredit / customer.creditLimit) * 100
                    LinearProgressIndicator(
                        progress = { usagePercent.toFloat() / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        color = when {
                            usagePercent > 80 -> MaterialTheme.colorScheme.error
                            usagePercent > 50 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }

            // 📋 سجل الطلبات
            Text(
                "📋 آخر ${state.totalOrders} طلب",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Text(
                "متوسط قيمة الطلب: ${state.averageOrderValue.toInt()} ريال",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.orderHistory) { order ->
                    OrderHistoryItem(order)
                }
            }
        }
    }
}

@Composable
fun CustomerDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StatisticCard(icon: String, title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(icon, fontSize = 24.sp)
            Text(title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun OrderHistoryItem(order: OrderHistory) {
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
                Text(order.orderId, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(order.date, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(horizontalAlignment = Alignment.End) {
                Text("${order.amount.toInt()} ريال", fontWeight = FontWeight.Bold)
                Text(
                    when (order.status) {
                        "مكتملة" -> "✅ مكتملة"
                        "معلقة" -> "⏳ معلقة"
                        else -> "❌ ملغاة"
                    },
                    fontSize = 10.sp
                )
            }
        }
    }
}
