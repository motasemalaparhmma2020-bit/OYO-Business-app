package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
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

@Composable
private fun WideInventoryScreen(repository: BusinessRepository) {
    var showAddDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var sellPriceText by remember { mutableStateOf("") }
    var stockText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("قطعة") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OyoCss.background)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "إدارة المخزون والأصناف",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = OyoCss.foreground
            )
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("+ إضافة صنف جديد", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (repository.products.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("المخزون فارغ حالياً.", color = OyoCss.mutedForeground)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(repository.products) { product ->
                        ProductRow(product)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("إضافة صنف جديد للمخزون") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الصنف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("الباركود") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = buyPriceText, onValueChange = { buyPriceText = it }, label = { Text("سعر الشراء (ريال)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = sellPriceText, onValueChange = { sellPriceText = it }, label = { Text("سعر البيع (ريال)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = stockText, onValueChange = { stockText = it }, label = { Text("الكمية الأولية بالمخزون") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("التصنيف") }, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("الوحدة (قطعة، كيلو، إلخ)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val buyRials = buyPriceText.toLongOrNull()
                    val sellRials = sellPriceText.toLongOrNull() ?: 0L
                    val stock = stockText.ifBlank { "0" }.toDoubleOrNull()

                    if (name.isNotBlank() && buyRials != null && buyRials in 0L..(Long.MAX_VALUE / 100) && sellRials in 1L..(Long.MAX_VALUE / 100) && stock != null) {
                        val success = repository.addProduct(
                            Product(
                                id = "p-${repository.products.size + 1}",
                                name = name,
                                barcode = barcode.ifBlank { "100${repository.products.size + 1}" },
                                buyPrice = buyRials * 100, // convert to minor units
                                sellPrice = sellRials * 100,
                                stockQuantity = stock,
                                category = category.ifBlank { "عام" },
                                unit = unit
                            )
                        )
                        if (!success) { error = "تعذر حفظ الصنف: راجع الكمية والسعر والباركود."; return@Button }
                        error = null
                        showAddDialog = false
                        name = ""; barcode = ""; buyPriceText = ""; sellPriceText = ""; stockText = ""; category = ""
                    } else { error = "أدخل بيانات الصنف والأسعار والكمية بصورة صحيحة." }
                }) {
                    Text("حفظ وإضافة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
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
