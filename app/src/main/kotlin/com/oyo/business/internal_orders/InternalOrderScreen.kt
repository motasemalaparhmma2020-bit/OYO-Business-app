package com.oyo.business.internal_orders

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// 📦 منتج المورد
data class SupplierProduct(
    val productId: String,
    val name: String,
    val supplierId: String,
    val unitPrice: Double,
    val quantity: Int,
    val description: String,
    val minOrder: Int
)

// 🛒 عنصر الطلب الداخلي
data class InternalOrderItem(
    val itemId: String,
    val productId: String,
    val name: String,
    val quantity: Int,
    val unitPrice: Double,
    val totalPrice: Double
)

// 📋 الطلب الداخلي
data class InternalOrder(
    val orderId: String,
    val supplierId: String,
    val supplierName: String,
    val items: List<InternalOrderItem>,
    val totalAmount: Double,
    val createdDate: String,
    val status: String, // "جديد", "مرسل", "وصل", "ملغى"
    val deliveryDate: String?,
    val notes: String = ""
)

// 💰 اقتباس السعر
data class SupplierQuote(
    val supplierId: String,
    val supplierName: String,
    val productId: String,
    val price: Double,
    val minOrder: Int,
    val deliveryDays: Int,
    val reliability: Double // 0-100
)

// 🔄 مقارنة الأسعار
data class PriceComparison(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val quotes: List<SupplierQuote>,
    val bestPrice: SupplierQuote?
)

// 📱 حالة الطلبات الداخلية
data class InternalOrderState(
    val allProducts: List<SupplierProduct> = emptyList(),
    val cart: List<InternalOrderItem> = emptyList(),
    val orders: List<InternalOrder> = emptyList(),
    val selectedSupplier: String? = null,
    val priceComparisons: List<PriceComparison> = emptyList(),
    val cartTotal: Double = 0.0,
    val isSearching: Boolean = false
)

// 🛍️ مدير الطلبات الداخلية
class InternalOrderManager {
    private val _orderState = MutableStateFlow(InternalOrderState())
    val orderState: StateFlow<InternalOrderState> = _orderState.asStateFlow()

    // قائمة الموردين
    private val suppliers = mapOf(
        "SUPPLIER_001" to "مؤسسة البركة",
        "SUPPLIER_002" to "شركة الصفوة",
        "SUPPLIER_003" to "مجموعة النجم",
        "SUPPLIER_004" to "الشركة الكبرى"
    )

    // المنتجات المتاحة
    private val mockProducts = listOf(
        SupplierProduct("PROD_001", "السكر (كيس 1 كج)", "SUPPLIER_001", 1200.0, 100, "سكر سعودي عالي الجودة", 10),
        SupplierProduct("PROD_002", "الزيت (لتر)", "SUPPLIER_002", 2500.0, 50, "زيت نخيل مكرر", 5),
        SupplierProduct("PROD_003", "الملح (كيس 500g)", "SUPPLIER_001", 450.0, 200, "ملح ناعم معالج", 20),
        SupplierProduct("PROD_004", "الأرز (كيس 5 كج)", "SUPPLIER_003", 5000.0, 30, "أرز حساوي فاخر", 5),
        SupplierProduct("PROD_005", "القهوة (عبوة 200g)", "SUPPLIER_002", 3500.0, 50, "قهوة عربية محمصة", 10),
    )

    init {
        _orderState.value = _orderState.value.copy(allProducts = mockProducts)
    }

    // 🔍 البحث عن المنتجات
    suspend fun searchProducts(query: String): List<SupplierProduct> {
        _orderState.value = _orderState.value.copy(isSearching = true)
        delay(600)

        val results = mockProducts.filter { 
            it.name.contains(query, ignoreCase = true) ||
            it.description.contains(query, ignoreCase = true)
        }

        _orderState.value = _orderState.value.copy(isSearching = false)
        return results
    }

    // 💰 مقارنة أسعار الموردين
    suspend fun compareSupplierPrices(productId: String, quantity: Int): PriceComparison {
        delay(1000)

        val product = mockProducts.find { it.productId == productId }
        if (product == null) {
            return PriceComparison(productId, "منتج غير معروف", quantity, emptyList(), null)
        }

        // محاكاة اقتباسات من موردين مختلفين
        val quotes = listOf(
            SupplierQuote("SUPPLIER_001", "مؤسسة البركة", productId, 1200.0, 10, 2, 95.0),
            SupplierQuote("SUPPLIER_002", "شركة الصفوة", productId, 1150.0, 15, 3, 88.0),
            SupplierQuote("SUPPLIER_003", "مجموعة النجم", productId, 1300.0, 5, 1, 90.0),
            SupplierQuote("SUPPLIER_004", "الشركة الكبرى", productId, 1180.0, 20, 2, 92.0)
        )

        val bestPrice = quotes.minByOrNull { it.price }

        return PriceComparison(
            productId = productId,
            productName = product.name,
            quantity = quantity,
            quotes = quotes.sortedBy { it.price },
            bestPrice = bestPrice
        )
    }

    // 🛒 إضافة للسلة
    fun addToCart(product: SupplierProduct, quantity: Int) {
        val item = InternalOrderItem(
            itemId = "ITEM_${System.currentTimeMillis()}",
            productId = product.productId,
            name = product.name,
            quantity = quantity,
            unitPrice = product.unitPrice,
            totalPrice = product.unitPrice * quantity
        )

        val newCart = _orderState.value.cart + item
        val newTotal = newCart.sumOf { it.totalPrice }

        _orderState.value = _orderState.value.copy(
            cart = newCart,
            cartTotal = newTotal
        )
    }

    // 🛒 إزالة من السلة
    fun removeFromCart(itemId: String) {
        val newCart = _orderState.value.cart.filter { it.itemId != itemId }
        val newTotal = newCart.sumOf { it.totalPrice }

        _orderState.value = _orderState.value.copy(
            cart = newCart,
            cartTotal = newTotal
        )
    }

    // 📝 إنشاء طلب
    suspend fun createInternalOrder(supplierId: String, notes: String = ""): InternalOrder? {
        if (_orderState.value.cart.isEmpty()) return null

        delay(800)

        val order = InternalOrder(
            orderId = "ORD_${System.currentTimeMillis()}",
            supplierId = supplierId,
            supplierName = suppliers[supplierId] ?: "مورد غير معروف",
            items = _orderState.value.cart,
            totalAmount = _orderState.value.cartTotal,
            createdDate = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
            status = "جديد",
            deliveryDate = null,
            notes = notes
        )

        val newOrders = _orderState.value.orders + order
        _orderState.value = _orderState.value.copy(
            orders = newOrders,
            cart = emptyList(),
            cartTotal = 0.0
        )

        return order
    }

    // 🧹 تنظيف السلة
    fun clearCart() {
        _orderState.value = _orderState.value.copy(
            cart = emptyList(),
            cartTotal = 0.0
        )
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun InternalOrderScreen(manager: InternalOrderManager = remember { InternalOrderManager() }) {
    val state by manager.orderState.collectAsState()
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
                Icons.Default.ShoppingCart,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🛒 الطلبات الداخلية",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ✅ تبويبات
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("بحث") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("مقارنة أسعار") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { 
                    Row {
                        Text("السلة")
                        if (state.cart.isNotEmpty()) {
                            Badge(modifier = Modifier.padding(start = 4.dp)) {
                                Text(state.cart.size.toString(), fontSize = 10.sp)
                            }
                        }
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ محتوى التبويبات
        when (selectedTab) {
            0 -> SearchProductsTab(manager, state)
            1 -> PriceComparisonTab(manager, state)
            2 -> CartTab(manager, state)
        }
    }
}

@Composable
fun SearchProductsTab(manager: InternalOrderManager, state: InternalOrderState) {
    var searchQuery by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("ابحث عن منتج") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            leadingIcon = { Icon(Icons.Default.Search, null) }
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.allProducts.filter { it.name.contains(searchQuery, ignoreCase = true) }) { product ->
                ProductCard(product) { quantity ->
                    manager.addToCart(product, quantity)
                }
            }
        }
    }
}

@Composable
fun ProductCard(product: SupplierProduct, onOrder: (Int) -> Unit) {
    var quantity by remember { mutableStateOf(product.minOrder) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(product.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(product.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("السعر: ${product.unitPrice.toInt()} ريال", fontWeight = FontWeight.Bold)
                    Text("الحد الأدنى: ${product.minOrder} وحدة", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { if (quantity > product.minOrder) quantity-- },
                        modifier = Modifier.size(32.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("-")
                    }
                    Text(quantity.toString(), fontWeight = FontWeight.Bold)
                    Button(
                        onClick = { quantity++ },
                        modifier = Modifier.size(32.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("+")
                    }
                }
            }

            Button(
                onClick = { onOrder(quantity) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                Text("إضافة للسلة")
            }
        }
    }
}

@Composable
fun PriceComparisonTab(manager: InternalOrderManager, state: InternalOrderState) {
    var selectedProductId by remember { mutableStateOf(state.allProducts.firstOrNull()?.productId ?: "") }
    var quantity by remember { mutableStateOf(1) }
    var comparison by remember { mutableStateOf<PriceComparison?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // ✅ اختيار المنتج والكمية
        OutlinedTextField(
            value = selectedProductId,
            onValueChange = { selectedProductId = it },
            label = { Text("اختر منتج") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )

        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = quantity.toString(),
                onValueChange = { quantity = it.toIntOrNull() ?: 1 },
                label = { Text("الكمية") },
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                isLoading = true
                // في تطبيق حقيقي: LaunchedEffect
            }) {
                Text("مقارنة")
            }
        }

        // ✅ نتائج المقارنة
        if (comparison != null) {
            Text(
                "🏆 أفضل سعر: ${comparison!!.bestPrice?.supplierName} - ${comparison!!.bestPrice?.price?.toInt()} ريال",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp),
                color = MaterialTheme.colorScheme.primary
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(comparison!!.quotes) { quote ->
                    SupplierQuoteCard(quote)
                }
            }
        }
    }
}

@Composable
fun SupplierQuoteCard(quote: SupplierQuote) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (quote.price == quote.price) 
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(quote.supplierName, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("السعر: ${quote.price.toInt()} ريال")
                Text("⭐ ${quote.reliability.toInt()}%")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(top = 8.dp)) {
                Text("يوم واحد: ${quote.deliveryDays}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("الحد الأدنى: ${quote.minOrder}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun CartTab(manager: InternalOrderManager, state: InternalOrderState) {
    var supplierSelected by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (state.cart.isEmpty()) {
            Text("السلة فارغة", modifier = Modifier.padding(32.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.cart) { item ->
                    CartItemCard(item) {
                        manager.removeFromCart(item.itemId)
                    }
                }
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            Text("الإجمالي: ${state.cartTotal.toInt()} ريال", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 12.dp))

            Button(
                onClick = { },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("تأكيد الطلب")
            }

            Button(
                onClick = { manager.clearCart() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(top = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("مسح السلة")
            }
        }
    }
}

@Composable
fun CartItemCard(item: InternalOrderItem, onRemove: () -> Unit) {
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
                Text(item.name, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("${item.quantity} × ${item.unitPrice.toInt()} = ${item.totalPrice.toInt()} ريال", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
