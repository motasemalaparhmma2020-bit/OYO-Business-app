package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository

@Composable
internal fun WarehouseScreen(repository: BusinessRepository) {
    var selected by remember { mutableStateOf("MAIN") }
    var creating by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val locations = repository.warehouses
    val products = repository.products
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("المخازن والتحويلات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("البيع والشراء والجرد من المخزن الرئيسي حالياً. التكلفة موحدة لجميع المخازن.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { creating = true }, modifier = Modifier.weight(1f)) { Text("إضافة مخزن") }
            Button(onClick = { moving = true }, modifier = Modifier.weight(1f),
                enabled = locations.size > 1 && products.isNotEmpty()) { Text("تحويل مخزني") }
        }
        if (message.isNotBlank()) Text(message)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(locations, key = { "warehouse-" + it.id }) { location ->
                FilterChip(selected = selected == location.id, onClick = { selected = location.id },
                    label = { Text(location.name) }, modifier = Modifier.fillMaxWidth())
            }
            item { Text("أرصدة الأصناف", fontWeight = FontWeight.Bold) }
            items(products, key = { "product-" + it.id }) { product ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp)) {
                        Text(product.name, Modifier.weight(1f))
                        Text(repository.warehouseQuantity(product.id, selected).toString() + " " + product.unit)
                    }
                }
            }
            item { Text("سجل التحويلات", fontWeight = FontWeight.Bold) }
            items(repository.stockTransfers.asReversed().filter { it.fromId == selected || it.toId == selected }, key = { "movement-" + it.id }) { move ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(products.find { it.id == move.productId }?.name ?: move.productId)
                        Text((locations.find { it.id == move.fromId }?.name ?: move.fromId) + " إلى " +
                            (locations.find { it.id == move.toId }?.name ?: move.toId))
                        Text("الكمية: " + move.quantityMilli / 1000.0 + " — " + move.reason)
                        Text("رقم الحركة: " + move.id, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { creating = false }, title = { Text("إضافة مخزن") },
            text = { Column {
                OutlinedTextField(name, { name = it.take(120); error = false }, label = { Text("اسم المخزن") })
                if (error) Text("تعذر الحفظ أو الاسم مكرر.", color = MaterialTheme.colorScheme.error)
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                val id = "WH-" + locations.size
                if (repository.addWarehouse(id, name)) { selected = id; creating = false } else error = true
            }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = { creating = false }) { Text("إلغاء") } })
    }
    if (moving) {
        var productId by remember { mutableStateOf(products.first().id) }
        var from by remember { mutableStateOf(selected) }
        var to by remember { mutableStateOf(locations.first { it.id != selected }.id) }
        var raw by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }
        val requestId = remember {
            val max = repository.stockTransfers.mapNotNull { it.id.toLongOrNull() }.maxOrNull() ?: 9999L
            if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        }
        val amount = raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
            .replace('٫', '.').toDoubleOrNull()
        val available = repository.warehouseQuantity(productId, from)
        AlertDialog(onDismissRequest = { moving = false }, title = { Text("تسجيل تحويل مخزني مكتمل") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item { Text("الصنف") }
                    items(products, key = { "product-" + it.id }) { product ->
                        FilterChip(productId == product.id, { productId = product.id; error = false }, label = { Text(product.name) })
                    }
                    item { Text("من") }
                    items(locations, key = { "from-" + it.id }) { location ->
                        FilterChip(from == location.id, { from = location.id; error = false }, label = { Text(location.name) })
                    }
                    item { Text("إلى") }
                    items(locations.filter { it.id != from }, key = { "to-" + it.id }) { location ->
                        FilterChip(to == location.id, { to = location.id; error = false }, label = { Text(location.name) })
                    }
                    item {
                        Text("المتاح: " + available)
                        OutlinedTextField(raw, { raw = it.take(20); error = false }, label = { Text("الكمية") }, singleLine = true)
                        OutlinedTextField(reason, { reason = it.take(200); error = false }, label = { Text("سبب التحويل") })
                        if (error) Text("تعذر الحفظ. تحقق من الرصيد والقفل.", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = { TextButton(enabled = amount != null && amount.isFinite() && amount > 0 &&
                amount <= available && from != to && reason.isNotBlank() && requestId.isNotBlank(), onClick = {
                if (amount != null && repository.transferStock(requestId, productId, from, to, amount, reason)) {
                    selected = to; moving = false; message = "تم تسجيل التحويل."
                } else error = true
            }) { Text("ترحيل") } }, dismissButton = { TextButton(onClick = { moving = false }) { Text("إلغاء") } })
    }
}
