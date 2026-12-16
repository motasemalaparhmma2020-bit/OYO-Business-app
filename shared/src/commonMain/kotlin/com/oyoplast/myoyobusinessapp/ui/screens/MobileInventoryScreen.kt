package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

private enum class InventoryPage(val title: String) {
    HOME("المخزون"), LIST("الأصناف"), ADD("إضافة صنف"), DETAIL("تفاصيل الصنف"),
    EDIT("تعديل الصنف"), BARCODE("البحث بالباركود"), WAREHOUSES("المخازن")
}

@Composable
internal fun MobileInventoryScreen(repository: BusinessRepository) {
    var page by remember { mutableStateOf(InventoryPage.HOME) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    var barcode by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var countProduct by remember { mutableStateOf<Product?>(null) }
    val products = repository.products
    val selected = products.find { it.id == selectedId }
    val empty = products.filter { it.stockQuantity == 0.0 }
    fun open(product: Product) { selectedId = product.id; message = null; page = InventoryPage.DETAIL }
    fun navigate(target: InventoryPage) { message = null; page = target }

    fun stockList(index:Int) { filter=index; query=""; navigate(InventoryPage.LIST) }
    Column(Modifier.fillMaxSize().background(Bg)) {
        if (page != InventoryPage.HOME) Surface(color = Bg, contentColor = Ink) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(page.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                if (page != InventoryPage.HOME) {
                    TextButton(onClick = {
                        navigate(when (page) {
                            InventoryPage.EDIT -> InventoryPage.DETAIL
                            InventoryPage.DETAIL, InventoryPage.ADD -> InventoryPage.LIST
                            else -> InventoryPage.HOME
                        })
                    }, colors = ButtonDefaults.textButtonColors(contentColor = Blue)) { Text("رجوع") }
                }
            }
        }
        when (page) {
            InventoryPage.HOME -> LazyColumn(Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(onClick = { stockList(0) },color = OyoPrimary, contentColor = Color.White, shape = Shape) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("قيمة المخزون بالتكلفة")
                            Text(runCatching { products.fold(0L){ sum,p -> checkedAdd(sum,p.inventoryValue) }.rials() }.getOrNull() ?: "تعذّر الحساب",
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InventoryMetric("إجمالي الأصناف", products.size.toString(), Modifier.weight(1f)){stockList(0)}
                        InventoryMetric("متوفر", (products.size - empty.size).toString(), Modifier.weight(1f)){stockList(1)}
                        InventoryMetric("نفد المخزون", empty.size.toString(), Modifier.weight(1f)){stockList(2)}
                    }
                }
                item { Text("إدارة المخزون", fontWeight = FontWeight.Bold) }
                item { OutlinedButton(onClick = { navigate(InventoryPage.WAREHOUSES) }, Modifier.fillMaxWidth()) { Text("المخازن والتحويلات") } }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { filter = 0; query = ""; navigate(InventoryPage.LIST) }, Modifier.weight(1f)) { Text("الأصناف") }
                        OutlinedButton(onClick = { navigate(InventoryPage.ADD) }, Modifier.weight(1f)) { Text("+ إضافة") }
                        OutlinedButton(onClick = { barcode = ""; navigate(InventoryPage.BARCODE) }, Modifier.weight(1f)) { Text("الباركود") }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("تنبيهات نفاد المخزون", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { filter = 2; query = ""; navigate(InventoryPage.LIST) }) { Text("عرض الكل") }
                    }
                }
                if (empty.isEmpty()) item { Text("لا توجد أصناف نافدة حالياً.") }
                items(empty.take(5), key = { it.id }) { InventoryItemCard(it) { open(it) } }
                item { Text("تُعرض البيانات من مستودع أويو المحلي.", style = MaterialTheme.typography.bodySmall) }
            }
            InventoryPage.LIST -> Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("ابحث بالاسم أو الباركود") })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("الكل", "متوفر", "نفد").forEachIndexed { index, title ->
                        FilterChip(filter == index, { filter = index }, label = { Text(title) })
                    }
                }
                val visible = products.filter { p ->
                    (filter == 0 || (filter == 1 && p.stockQuantity > 0) || (filter == 2 && p.stockQuantity == 0.0)) &&
                        (p.name.contains(query, ignoreCase = true) || p.barcode.contains(query) || p.id.contains(query))
                }
                Text("${visible.size} صنف", fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (visible.isEmpty()) item { Text("لا توجد أصناف مطابقة.") }
                    items(visible, key = { it.id }) { InventoryItemCard(it) { open(it) } }
                }
                Button(onClick = { navigate(InventoryPage.ADD) }, Modifier.fillMaxWidth()) { Text("إضافة صنف جديد") }
            }
            InventoryPage.ADD, InventoryPage.EDIT -> {
                val editing = if (page == InventoryPage.EDIT) selected else null
                key(page, editing?.id) {
                    InventoryProductForm(editing, onSave = { name, code, buy, sell, quantity, category, unit ->
                        val saved = if (editing == null) repository.addProduct(Product(
                            "p-${products.size + 1}", name, code, buy, sell, quantity, category, unit
                        )) else repository.editProduct(editing.id, name, code, sell, category)
                        if (saved) navigate(if (editing == null) InventoryPage.LIST else InventoryPage.DETAIL)
                        saved
                    })
                }
            }
            InventoryPage.DETAIL -> if (selected == null) {
                Text("الصنف غير موجود.", Modifier.padding(12.dp))
            } else {
                val p = selected
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { InventoryItemCard(p) }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    InventoryLine("الوحدة الأساسية", p.unit)
                                    InventoryLine("المتاح في المخزن الرئيسي", repository.warehouseQuantity(p.id, "MAIN").toString())
                                    InventoryLine("التصنيف", p.category)
                                    InventoryLine("سعر الشراء المتوسط", p.buyPrice.rials())
                                    InventoryLine("سعر البيع", p.sellPrice.rials())
                                    InventoryLine("القيمة الدفترية", p.inventoryValue.rials())
                                }
                            }
                        }
                        item { Text("آخر حركات الصنف", fontWeight = FontWeight.Bold) }
                        val movements = repository.invoices.asReversed().filter { invoice -> invoice.items.any { it.productId == p.id } }
                        if (movements.isEmpty()) item { Text("لا توجد فواتير لهذا الصنف.") }
                        items(movements, key = { it.id }) { invoice ->
                            val quantity = invoice.items.filter { it.productId == p.id }.sumOf { it.quantity }
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                    InventoryLine(when (invoice.type) {
                                        Invoice.InvoiceType.SALE -> "فاتورة بيع"
                                        Invoice.InvoiceType.PURCHASE -> "فاتورة شراء"
                                        Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
                                        Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
                                    }, quantity.toString())
                                    Text(invoice.id, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    OutlinedButton(onClick = { countProduct = p.copy(stockQuantity = repository.warehouseQuantity(p.id, "MAIN")) }, Modifier.fillMaxWidth()) { Text("جرد وتسوية الكمية") }
                    Button(onClick = { navigate(InventoryPage.EDIT) }, Modifier.fillMaxWidth()) { Text("تعديل بيانات الصنف") }
                }
            }
            InventoryPage.WAREHOUSES -> WarehouseScreen(repository)
            InventoryPage.BARCODE -> Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("أدخل الباركود للبحث في المخزون المحلي.")
                OutlinedTextField(barcode, { barcode = it; message = null }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("الباركود") })
                Button(onClick = {
                    val product = products.find { it.barcode.isNotBlank() && it.barcode == barcode.trim() }
                    if (product != null) open(product) else message = "لم يتم العثور على الصنف."
                }, enabled = barcode.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("بحث") }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("البحث اليدوي متاح؛ مسح الكاميرا غير مدمج بعد.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    countProduct?.let { original ->
        var counted by remember(original.id) { mutableStateOf(original.stockQuantity.toString()) }
        var reason by remember(original.id) { mutableStateOf("") }
        var error by remember(original.id) { mutableStateOf(false) }
        val requestId = remember(original.id) {
            val max = repository.accountingEngine.getJournalEntries()
                .mapNotNull { if (it.id.startsWith("COUNT-")) it.id.removePrefix("COUNT-").toLongOrNull() else null }
                .maxOrNull() ?: 9999L
            if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L) + 1L).toString()
        }
        val quantity = normalizeInventoryNumber(counted).toDoubleOrNull()
        AlertDialog(onDismissRequest = { countProduct = null }, title = { Text("جرد: " + original.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الكمية الدفترية: " + original.stockQuantity)
                    Text("تُسجل الزيادة أو العجز بالتكلفة الدفترية، ولا تعدل الفواتير الأصلية.")
                    OutlinedTextField(counted, { counted = it.take(20); error = false }, label = { Text("الكمية الفعلية") }, singleLine = true)
                    OutlinedTextField(reason, { reason = it.take(200); error = false }, label = { Text("سبب التسوية") })
                    if (error) Text("تعذر الترحيل. تحقق من الكمية والتكلفة أو تغير الرصيد.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(enabled = quantity != null && quantity.isFinite() && quantity >= 0 &&
                quantity != original.stockQuantity && reason.isNotBlank() && requestId.isNotBlank(), onClick = {
                if (quantity != null && repository.adjustStockCount(requestId, original.id, original.stockQuantity, quantity, reason)) countProduct = null
                else error = true
            }) { Text("ترحيل التسوية") } },
            dismissButton = { TextButton(onClick = { countProduct = null }) { Text("إلغاء") } })
    }
}

@Composable
private fun InventoryMetric(label: String, value: String, modifier: Modifier, open:()->Unit) {
    Card(onClick=open,modifier=modifier, colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, color = OyoPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InventoryItemCard(p: Product, onClick: (() -> Unit)? = null) {
    val content: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.padding(10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, fontWeight = FontWeight.Bold)
                Text(listOf(p.id, p.barcode, p.unit).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(p.stockQuantity.toString(), fontWeight = FontWeight.Bold)
                Text(if (p.stockQuantity > 0) "متوفر" else "نفد",
                    color = if (p.stockQuantity > 0) Color(0xFF16803D) else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    val colors = CardDefaults.cardColors(containerColor = Color.White)
    val shape = RoundedCornerShape(8.dp)
    if (onClick == null) Card(modifier = Modifier.fillMaxWidth(), colors = colors, shape = shape, content = content)
    else Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = colors, shape = shape, content = content)
}

@Composable
private fun InventoryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), color = Color(0xFF64748B))
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InventoryProductForm(existing: Product?, onSave: (String, String, Long, Long, Double, String, String) -> Boolean) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var code by remember { mutableStateOf(existing?.barcode.orEmpty()) }
    var buy by remember { mutableStateOf("0") }
    var sell by remember { mutableStateOf(existing?.let { "${it.sellPrice / 100}.${(it.sellPrice % 100).toString().padStart(2, '0')}" }.orEmpty()) }
    var quantity by remember { mutableStateOf("0") }
    var category by remember { mutableStateOf(existing?.category.orEmpty()) }
    var unit by remember { mutableStateOf(existing?.unit ?: "قطعة") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("اسم الصنف") }, singleLine = true)
            OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("التصنيف") }, singleLine = true)
            OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), label = { Text("الباركود") }, singleLine = true)
            if (existing == null) {
                OutlinedTextField(unit, { unit = it }, Modifier.fillMaxWidth(), label = { Text("الوحدة الأساسية") }, singleLine = true)
                OutlinedTextField(buy, { buy = it }, Modifier.fillMaxWidth(), label = { Text("سعر الشراء (ريال)") }, singleLine = true)
                OutlinedTextField(quantity, { quantity = it }, Modifier.fillMaxWidth(), label = { Text("الكمية الافتتاحية") }, singleLine = true)
                Text("يُرحّل الرصيد الافتتاحي إلى دفتر المخزون عند الحفظ.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("الكمية والتكلفة والوحدة لا تتغير من تعديل البيانات.", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(sell, { sell = it }, Modifier.fillMaxWidth(), label = { Text("سعر البيع (ريال)") }, singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Button(onClick = {
            val b = if (existing == null) parseInventoryMoney(buy) else existing.buyPrice
            val s = parseInventoryMoney(sell)
            val q = if (existing == null) normalizeInventoryNumber(quantity).toDoubleOrNull() else existing.stockQuantity
            if (name.isBlank() || unit.isBlank() || b == null || s == null || s <= 0L || q == null || !q.isFinite() || q < 0) {
                error = "راجع الاسم والوحدة والكميات والأسعار."
            } else if (!onSave(name.trim(), code.trim(), b, s, q, category.trim().ifBlank { "عام" }, unit.trim())) {
                error = "تعذر الحفظ. تحقق من الباركود والرصيد أو التخزين المحلي."
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الصنف") }
    }
}

private fun normalizeInventoryNumber(raw: String): String =
    raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("").replace('٫', '.')

private fun parseInventoryMoney(raw: String): Long? {
    val parts = normalizeInventoryNumber(raw).split('.')
    if (parts.size !in 1..2 || parts[0].isEmpty() || parts[0].any { it !in '0'..'9' }) return null
    val whole = parts[0].toLongOrNull() ?: return null
    if (whole > Long.MAX_VALUE / 100) return null
    val fraction = parts.getOrNull(1).orEmpty()
    if (fraction.length > 2 || fraction.any { it !in '0'..'9' }) return null
    return try { checkedAdd(whole * 100, fraction.padEnd(2, '0').toLong()) } catch (_: ArithmeticException) { null }
}
