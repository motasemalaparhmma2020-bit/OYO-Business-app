package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable
fun InventoryScreen(repository: BusinessRepository) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < 600.dp) MobileInventoryScreen(repository) else WideInventoryScreen(repository)
    }
}

/** OYO-ITEM-01: the wide screen reuses the same product form as the phone instead of its own dialog. */
@Composable
private fun WideInventoryScreen(repository: BusinessRepository) {
    var formOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Product?>(null) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    var filter by remember { mutableStateOf(0) }
    val products = repository.products
    Column(Modifier.fillMaxSize().background(OyoCss.background).padding(16.dp)) {
        if (formOpen || editing != null) {
            Box(Modifier.padding(bottom = 8.dp)) {
                OyoFormHeader(if (editing == null) "إضافة صنف جديد" else "تعديل الصنف") {
                    formOpen = false; editing = null
                }
            }
            InventoryProductForm(editing, categories = products.map { it.category }, warehouses = repository.warehouses,
                onCancel = { formOpen = false; editing = null },
                onSave = { draft, opening ->
                    var nextId = products.size + 1
                    while (products.any { it.id == "p-$nextId" }) nextId += 1
                    val target = editing
                    val saved = if (target == null) repository.addProduct(draft.copy(id = "p-$nextId"), opening)
                        else repository.editProduct(draft.copy(id = target.id))
                    if (saved) { formOpen = false; editing = null }
                    saved
                })
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("إدارة المخزون والأصناف", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Button(onClick = { formOpen = true }, colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                    shape = RoundedCornerShape(8.dp)) { Text("+ إضافة صنف جديد", color = Color.White) }
            }
            Spacer(Modifier.height(12.dp))
            InventoryListControls(products, query, { query = it }, category, { category = it }, filter, { filter = it })
            val visible = inventoryRows(products, query, category, filter)
            Spacer(Modifier.height(8.dp))
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp), modifier = Modifier.fillMaxSize()) {
                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState("لا توجد أصناف مطابقة", "جرّب تغيير البحث أو الفلاتر", "box")
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { it.id }) { product ->
                            Box(Modifier.clickable { editing = product }) { ProductRow(product) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProductRow(product: Product) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(2f)) {
            Text(product.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("الباركود: ${product.barcode} | التصنيف: ${product.category}", fontSize = 12.sp, color = OyoCss.mutedForeground)
        }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text("البيع: ${product.sellPrice.toFormattedMoney()}", fontWeight = FontWeight.Bold, color = OyoPrimary, fontSize = 14.sp)
            Text("المخزون: ${product.stockQuantity} ${product.unit}", fontSize = 13.sp, color = if (product.stockQuantity > 2.0) OyoCss.success else OyoCss.destructive)
        }
    }
}
