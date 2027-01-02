package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.data.parseExpiryDate
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoGradientBrush
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimaryDeep

private enum class InventoryPage(val title: String) {
    HOME("المخزون"), LIST("الأصناف"), ADD("إضافة صنف"), DETAIL("تفاصيل الصنف"),
    EDIT("تعديل الصنف"), BARCODE("البحث بالباركود"), WAREHOUSES("المخازن"),
    STORE("متجر المحل"), ORDERS("طلبات المتجر")
}

@Composable
internal fun MobileInventoryScreen(repository: BusinessRepository, entry: String = "home") {
    var page by remember(entry) { mutableStateOf(when(entry) {
        "items", "count" -> InventoryPage.LIST
        "barcode" -> InventoryPage.BARCODE
        else -> InventoryPage.HOME
    }) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    var category by remember { mutableStateOf("all") }
    var status by remember { mutableStateOf("all") }
    var barcode by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var countProduct by remember { mutableStateOf<Product?>(null) }
    var deleteTarget by remember { mutableStateOf<Product?>(null) }
    val cart = remember { mutableStateMapOf<String, Int>() }
    val products = repository.products
    val selected = products.find { it.id == selectedId }
    val empty = products.filter { it.stockQuantity == 0.0 }
    val low = products.filter { it.stockQuantity <= it.minimumStock }
    fun open(product: Product) { selectedId = product.id; message = null; page = InventoryPage.DETAIL }
    fun navigate(target: InventoryPage) { message = null; page = target }

    fun stockList(index:Int) { filter=index; query=""; navigate(InventoryPage.LIST) }
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        if (page != InventoryPage.HOME) Surface(color = OyoCss.background, contentColor = OyoCss.foreground) {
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
                    }, colors = ButtonDefaults.textButtonColors(contentColor = OyoCss.primary)) { Text("رجوع") }
                }
            }
        }
        when (page) {
            InventoryPage.HOME -> Column(Modifier.fillMaxSize().background(OyoCss.background)) {
                // Blue header — port of BlueHeader in components/oyo/Headers.tsx
                Column(Modifier.fillMaxWidth().background(OyoGradientBrush).padding(top = 8.dp)) {
                    Text("OYO Business OS", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Glyph("boxes", Color.White, Modifier.size(24.dp))
                            Text("المخزون", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(16.dp)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .background(OyoCss.background))
                }

                val saleValue = runCatching {
                    products.fold(0L) { sum, p -> checkedAdd(sum, (p.sellPrice * p.stockQuantity).toLong()) }
                }.getOrNull()
                val unitsTotal = products.sumOf { it.stockQuantity.toLong() }
                val categories = listOf("all" to "كل الفئات") + products.map { it.category }.filter { it.isNotBlank() }
                    .distinct().map { it to it }
                val statusFilters = listOf("all" to "كل الحالات", "available" to "متوفر", "out" to "نفد المخزون")
                val filtered = products.filter { p ->
                    val q = query.trim()
                    (q.isEmpty() || p.name.contains(q, true) || p.barcode.contains(q, true)) &&
                        (category == "all" || p.category == category) &&
                        when (status) { "available" -> p.stockQuantity > 0.0; "out" -> p.stockQuantity == 0.0; else -> true }
                }

                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!repository.hasDurableStore) item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft)
                            .padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Glyph("store", OyoCss.primaryDeep, Modifier.size(16.dp))
                            Text("بيانات تجريبية موحدة · ليست أرصدة فعلية للفروع", fontSize = 12.sp, color = OyoCss.primaryDeep)
                        }
                    }
                    item {
                        Panel(Modifier.fillMaxWidth()) {
                            Text("قيمة المخزون بأسعار البيع", fontSize = 14.sp, color = OyoCss.mutedForeground)
                            Text(saleValue?.let { it.rials().substringBefore(" ") + " ريال" } ?: "تعذّر الحساب", fontSize = 30.sp,
                                fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                            Text("ليست تكلفة شراء أو قيمة محاسبية", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            HorizontalDivider(Modifier.padding(top = 12.dp), color = OyoCss.border)
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("عدد الأصناف", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                    Text(products.size.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("إجمالي وحدات البيع", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                    Text(unitsTotal.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                }
                            }
                        }
                    }
                    item {
                        OyoSearchField(query, { query = it }, "ابحث باسم الصنف أو رمزه...")
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories) { (id, label) -> OyoChip(label, category == id) { category = id } }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            statusFilters.forEach { (id, label) ->
                                val active = status == id
                                Text(label, Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(if (active) OyoCss.primarySoft else Color.Transparent)
                                    .clickable { status = id }.padding(horizontal = 12.dp, vertical = 8.dp),
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (active) OyoCss.primary else OyoCss.mutedForeground)
                            }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("الأصناف", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Text("${filtered.size} أصناف", fontSize = 12.sp, color = OyoCss.mutedForeground)
                        }
                    }
                    items(filtered, key = { "inv-" + it.id }) { p ->
                        Row(Modifier.fillMaxWidth().oyoCard().clickable { open(p) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProductImage(p, 92.dp, 14.dp)
                            Column(Modifier.weight(1f)) {
                                Text(p.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(p.category + " · " + p.unit, fontSize = 12.sp, color = OyoCss.mutedForeground)
                                Text(p.sellPrice.rials().substringBefore(" ") + " ريال", fontSize = 14.sp, color = OyoCss.foreground)
                                // OYO-ITEM-01: expiry state is visible in the list, not only inside details.
                                p.expiryDate?.let { exp ->
                                    val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
                                    val expired = exp < now
                                    val soon = !expired && exp - now <= 30L * 86_400_000L
                                    if (expired || soon) Text(
                                        (if (expired) "منتهي الصلاحية: " else "قريب الانتهاء: ") + personalDate(exp),
                                        fontSize = 11.sp, color = if (expired) OyoCss.destructive else OyoPrimary)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(p.stockQuantity.toLong().toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                                    Text("وحدة متوفرة", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                }
                                Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(16.dp))
                            }
                        }
                    }
                    if (filtered.isEmpty()) item {
                        EmptyState("لا توجد أصناف مطابقة", "إعادة ضبط البحث", "box")
                    }
                    item {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            Glyph("box", OyoCss.mutedForeground, Modifier.size(16.dp))
                            Text("  عرض فقط · الجرد وتعديل الكميات غير مفعّلين", fontSize = 12.sp, color = OyoCss.mutedForeground)
                        }
                    }
                }
            }
            InventoryPage.LIST -> Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("ابحث بالاسم أو الباركود") })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("الكل", "متوفر", "نفد").forEachIndexed { index, title ->
                        OyoChip(title, filter == index) { filter = index }
                    }
                }
                val visible = products.filter { p ->
                    (filter == 0 || (filter == 1 && p.stockQuantity > 0) || (filter == 2 && p.stockQuantity == 0.0)) &&
                        (p.name.contains(query, ignoreCase = true) || p.barcode.contains(query) || p.id.contains(query))
                }
                Text("${visible.size} صنف", fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (visible.isEmpty()) item { Text("لا توجد أصناف مطابقة.") }
                    items(visible, key = { it.id }) { InventoryItemCard(it) {
                        if (entry == "count") countProduct = it.copy(stockQuantity = repository.warehouseQuantity(it.id, "MAIN"))
                        else open(it)
                    } }
                }
                Button(onClick = { navigate(InventoryPage.ADD) }, Modifier.fillMaxWidth()) { Text("إضافة صنف جديد") }
            }
            InventoryPage.ADD, InventoryPage.EDIT -> {
                val editing = if (page == InventoryPage.EDIT) selected else null
                key(page, editing?.id) {
                    InventoryProductForm(editing, categories = products.map { it.category }, warehouses = repository.warehouses,
                        onCancel = { navigate(if (editing == null) InventoryPage.LIST else InventoryPage.DETAIL) },
                        onSave = { draft, opening ->
                        var nextId = products.size + 1
                        while (products.any { it.id == "p-$nextId" }) nextId += 1
                        val saved = if (editing == null) repository.addProduct(draft.copy(
                            id = "p-$nextId"
                        ), opening) else repository.editProduct(draft.copy(id = editing.id))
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
                            Panel {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    InventoryLine("الوحدة الأساسية", p.unit)
                                    InventoryLine("المتاح في المخزن الرئيسي", repository.warehouseQuantity(p.id, "MAIN").toString())
                                    InventoryLine("التصنيف", p.category)
                                    InventoryLine("سعر الشراء المتوسط", p.buyPrice.rials())
                                    InventoryLine("سعر الجملة", p.wholesalePrice.rials())
                                    InventoryLine("سعر نصف الجملة", p.semiWholesalePrice.rials())
                                    InventoryLine("سعر التجزئة", p.sellPrice.rials())
                                    InventoryLine("وحدة الباكت", "${p.packageUnit} = ${p.unitsPerPackage} ${p.unit}")
                                    InventoryLine("وحدة الكرتون", "${p.cartonUnit} = ${p.unitsPerCarton} ${p.unit}")
                                    InventoryLine("حد تنبيه المخزون", p.minimumStock.toString())
                                    InventoryLine("حالة المتجر", if (p.published) "منشور" else "مخفي")
                                    InventoryLine("تاريخ الصلاحية", p.expiryDate?.let { personalDate(it) } ?: "غير محدد")
                                    InventoryLine("عدد الصور", p.imageUrls.size.toString())
                                    InventoryLine("القيمة الدفترية", p.inventoryValue.rials())
                                    if (p.description.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text("الوصف", color = OyoCss.mutedForeground)
                                        Text(p.description)
                                    }
                                }
                            }
                        }
                        item { Text("آخر حركات الصنف", fontWeight = FontWeight.Bold) }
                        val movements = repository.invoices.asReversed().filter { invoice -> invoice.items.any { it.productId == p.id } }
                        if (movements.isEmpty()) item { Text("لا توجد فواتير لهذا الصنف.") }
                        items(movements, key = { it.id }) { invoice ->
                            val quantity = invoice.items.filter { it.productId == p.id }.sumOf { it.quantity }
                            Panel {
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
                    OutlinedButton(onClick = { deleteTarget = p }, Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OyoCss.destructive)) { Text("حذف الصنف") }
                }
            }
            InventoryPage.WAREHOUSES -> WarehouseScreen(repository)
            InventoryPage.STORE -> ProductStorefront(repository, cart)
            InventoryPage.ORDERS -> StoreOrdersScreen(repository)
            InventoryPage.BARCODE -> {
                val autoScan = platformAutoScanBarcode()
                var scanMessage by remember { mutableStateOf<String?>(null) }
                var scanned by remember { mutableStateOf(false) }
                fun handleBarcode(code: String) {
                    val product = products.find { it.barcode.isNotBlank() && it.barcode == code.trim() }
                    if (product != null) { scanMessage = null; open(product) }
                    else scanMessage = "لا يوجد صنف بهذا الباركود: $code"
                }
                // The camera opens by itself when the tab is shown and keeps reading until a code is found.
                LaunchedEffect(Unit) {
                    if (!scanned) {
                        scanned = true
                        delay(350)
                        autoScan?.invoke { code -> handleBarcode(code) }
                    }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                                Glyph("scan", OyoCss.primary, Modifier.size(24.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("مسح الباركود بالكاميرا", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = OyoCss.foreground)
                                Text("وجّه الكاميرا نحو الباركود فيُقرأ تلقائيًا ويُفتح الصنف فورًا.", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            }
                        }
                    }
                    ProductBarcodeScanner { code -> handleBarcode(code) }
                    OutlinedTextField(barcode, { barcode = it; scanMessage = null }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("أو أدخل الباركود يدويًا") })
                    Button(onClick = { handleBarcode(barcode) }, enabled = barcode.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("بحث") }
                    scanMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    deleteTarget?.let { victim ->
        AlertDialog(onDismissRequest = { deleteTarget = null },
            title = { Text("حذف الصنف") },
            text = { Text("سيُحذف «${victim.name}» من المخزون ويُتلف رصيده الحالي (${victim.stockQuantity}). الأصناف التي لها فواتير لا يمكن حذفها حرصًا على القيود.") },
            confirmButton = { TextButton(onClick = {
                val removed = repository.deleteProduct(victim.id)
                deleteTarget = null
                if (removed) { selectedId = null; navigate(InventoryPage.LIST) } else message = "تعذّر الحذف: الصنف مرتبط بفواتير أو بقيود سابقة."
            }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("إلغاء") } })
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

private fun storeLineTotal(price: Long, quantity: Int): Long? =
    if (quantity > 0 && price >= 0L && price <= Long.MAX_VALUE / quantity) price * quantity else null

internal fun storefrontProducts(products: List<Product>, search: String, category: String): List<Product> =
    products.filter {
        it.published && it.stockQuantity > 0.0 &&
            (category == "الكل" || it.category == category) &&
            (it.name.contains(search, true) || it.description.contains(search, true) ||
                it.barcode.contains(search) || it.category.contains(search, true))
    }

internal fun storefrontCartTotal(products: List<Product>, cart: Map<String, Int>): Long? = runCatching {
    products.filter { it.published && it.stockQuantity > 0.0 && (cart[it.id] ?: 0) > 0 }
        .fold(0L) { total, product ->
            checkedAdd(total, storeLineTotal(product.sellPrice, cart[product.id] ?: 0)
                ?: throw ArithmeticException())
        }
}.getOrNull()

@Composable
private fun ProductStorefront(repository: BusinessRepository, cart: MutableMap<String, Int>) {
    val products = repository.products
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("الكل") }
    var showCart by remember { mutableStateOf(false) }
    var cartMessage by remember { mutableStateOf<String?>(null) }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var orderNote by remember { mutableStateOf("") }
    val published = products.filter { it.published && it.stockQuantity > 0.0 }
    LaunchedEffect(products.map { Triple(it.id, it.published, it.stockQuantity) }) {
        cart.keys.toList().forEach { id ->
            val product = products.find { it.id == id }
            val maximum = product?.let { minOf(999.0, it.stockQuantity).toInt() } ?: 0
            when {
                product == null || !product.published || maximum < 1 -> cart.remove(id)
                (cart[id] ?: 0) > maximum -> cart[id] = maximum
            }
        }
    }
    val categories = listOf("الكل") + published.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    val visible = storefrontProducts(products, search, category)
    val cartProducts = published.filter { (cart[it.id] ?: 0) > 0 }
    val cartCount = cartProducts.sumOf { cart[it.id] ?: 0 }
    val cartTotal = storefrontCartTotal(products, cart)

    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel(color = OyoCss.primary) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text("متجر المحل", color = Color.White, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge)
                Text("${published.size} منتج منشور ومتوفر", color = Color.White)
            }
        }
        OyoSearchField(search, { search = it }, "ابحث عن منتج أو تصنيف")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories, key = { it }) { item ->
                OyoChip(item, category == item) { category = item }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (visible.isEmpty()) item {
                Panel {
                    Text(if (published.isEmpty()) "لا توجد منتجات منشورة ومتوفرة حالياً."
                    else "لا توجد نتائج مطابقة.", Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            items(visible, key = { "store-" + it.id }) { product ->
                val quantity = cart[product.id] ?: 0
                Panel {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProductImagePreview(product.imageUrls.firstOrNull(),
                            Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(product.name, fontWeight = FontWeight.Bold)
                            if (product.description.isNotBlank()) Text(product.description,
                                maxLines = 2, style = MaterialTheme.typography.bodySmall,
                                color = OyoCss.mutedForeground)
                            Text(product.sellPrice.rials(), color = OyoPrimary, fontWeight = FontWeight.Bold)
                            Text("متوفر: ${product.stockQuantity} ${product.unit}",
                                style = MaterialTheme.typography.labelSmall)
                        }
                        if (quantity == 0) {
                            Button(onClick = { cart[product.id] = 1 }) { Text("إضافة") }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                TextButton(onClick = {
                                    if (quantity < product.stockQuantity && quantity < 999) cart[product.id] = quantity + 1
                                }) { Text("+") }
                                Text(quantity.toString(), fontWeight = FontWeight.Bold)
                                TextButton(onClick = {
                                    if (quantity <= 1) cart.remove(product.id) else cart[product.id] = quantity - 1
                                }) { Text("−") }
                            }
                        }
                    }
                }
            }
        }
        Panel(
            onClick = { if (cartCount > 0) showCart = true },
            color = if (cartCount > 0) OyoCss.primary else OyoCss.border,
        ) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("السلة: $cartCount منتج", color = if (cartCount > 0) Color.White else OyoCss.foreground,
                        fontWeight = FontWeight.Bold)
                    Text(cartTotal?.rials() ?: "تعذّر حساب الإجمالي",
                        color = if (cartCount > 0) Color.White else OyoCss.foreground)
                }
                Text("عرض السلة", color = if (cartCount > 0) Color.White else OyoCss.foreground)
            }
        }
        cartMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }

    if (showCart) AlertDialog(
        onDismissRequest = { showCart = false },
        title = { Text("سلة المشتريات") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cartProducts, key = { "cart-" + it.id }) { product ->
                    val quantity = cart[product.id] ?: 0
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${product.name} × $quantity", Modifier.weight(1f))
                        Text(storeLineTotal(product.sellPrice, quantity)?.rials() ?: "تعذّر الحساب")
                    }
                }
                item {
                    HorizontalDivider()
                    InventoryLine("الإجمالي", cartTotal?.rials() ?: "تعذّر الحساب")
                }
                item {
                    OutlinedTextField(customerName, { customerName = it.take(160) }, Modifier.fillMaxWidth(),
                        label = { Text("اسم العميل") }, singleLine = true)
                }
                item {
                    OutlinedTextField(customerPhone, {
                        customerPhone = it.mapNotNull { char -> char.digitToIntOrNull()?.digitToChar() }
                            .joinToString("").take(9)
                    }, Modifier.fillMaxWidth(), label = { Text("رقم الهاتف") },
                        leadingIcon = { Text("🇾🇪 +967") }, singleLine = true)
                }
                item {
                    OutlinedTextField(orderNote, { orderNote = it.take(500) }, Modifier.fillMaxWidth(),
                        label = { Text("ملاحظة الطلب — اختياري") }, maxLines = 3)
                }
                cartMessage?.let { notice -> item { Text(notice, color = MaterialTheme.colorScheme.error) } }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (customerName.isBlank() || customerPhone.length != 9 || cartTotal == null) {
                    cartMessage = "أدخل اسم العميل ورقمًا يمنيًا من 9 أرقام."
                } else if (repository.submitStoreOrder(customerName, customerPhone, cart.toMap(), orderNote)) {
                    cart.clear()
                    showCart = false
                    orderNote = ""
                    cartMessage = "تم إرسال الطلب إلى قائمة طلبات المحل."
                } else {
                    cartMessage = "تعذر إرسال الطلب؛ تحقق من المخزون أو وجود طلب مطابق معلق."
                }
            }) { Text("إرسال الطلب") }
        },
        dismissButton = { TextButton(onClick = { showCart = false }) { Text("متابعة التسوق") } }
    )
}

@Composable
private fun StoreOrdersScreen(repository: BusinessRepository) {
    var message by remember { mutableStateOf<String?>(null) }
    val orders = repository.storeOrders.asReversed()
    LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            val pending = orders.count { it.status == StoreOrder.Status.PENDING }
            AmountBanner("طلبات بانتظار المراجعة", pending.toString(), "list", {})
        }
        if (orders.isEmpty()) item {
            Panel {
                Text("لا توجد طلبات متجر حتى الآن.", Modifier.fillMaxWidth().padding(16.dp))
            }
        }
        items(orders, key = { it.id }) { order ->
            Panel {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(order.customerName, fontWeight = FontWeight.Bold)
                        Text(when (order.status) {
                            StoreOrder.Status.PENDING -> "معلق"
                            StoreOrder.Status.COMPLETED -> "قيد التجهيز"
                            StoreOrder.Status.DELIVERED -> "تم التسليم"
                            StoreOrder.Status.REJECTED -> "مرفوض"
                            StoreOrder.Status.CANCELLED -> "ألغاه العميل"
                        }, color = when (order.status) {
                            StoreOrder.Status.PENDING -> OyoCss.warning
                            StoreOrder.Status.COMPLETED, StoreOrder.Status.DELIVERED -> OyoCss.success
                            StoreOrder.Status.REJECTED, StoreOrder.Status.CANCELLED -> MaterialTheme.colorScheme.error
                        })
                    }
                    Text("🇾🇪 +967 ${order.customerPhone}", style = MaterialTheme.typography.bodySmall)
                    order.lines.forEach { line ->
                        InventoryLine("${line.productName} × ${line.quantity}", line.total.rials())
                    }
                    HorizontalDivider()
                    InventoryLine("إجمالي الطلب", order.totalAmount.rials())
                    if (order.note.isNotBlank()) Text("ملاحظة: " + order.note,
                        style = MaterialTheme.typography.bodySmall)
                    order.invoiceId?.let { Text("الفاتورة: $it", style = MaterialTheme.typography.labelSmall) }
                    if (order.status == StoreOrder.Status.PENDING) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                message = if (repository.rejectStoreOrder(order.id)) "تم رفض الطلب دون قيد مالي."
                                else "تعذر رفض الطلب."
                            }, Modifier.weight(1f)) { Text("رفض") }
                            Button(onClick = {
                                message = if (repository.approveStoreOrder(order.id))
                                    "تم إنشاء فاتورة مبيعات وخصم المخزون مرة واحدة."
                                else "تعذر القبول؛ تحقق من المخزون وبيانات الطلب."
                            }, Modifier.weight(1f)) { Text("قبول وفوترة") }
                        }
                    }
                    if (order.status == StoreOrder.Status.COMPLETED) {
                        Button(onClick = {
                            message = if(repository.deliverStoreOrder(order.id)) "تم تسجيل تسليم الطلب للعميل."
                            else "تعذر تحديث حالة التسليم."
                        }, Modifier.fillMaxWidth()) { Text("تأكيد التسليم") }
                    }
                }
            }
        }
        message?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }
    }
}

@Composable
private fun InventoryMetric(label: String, value: String, modifier: Modifier, open:()->Unit) {
    Column(modifier.oyoCard().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = open)
        .padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, color = OyoCss.mutedForeground, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(value, color = OyoCss.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
    }
}

@Composable
private fun InventoryItemCard(p: Product, onClick: (() -> Unit)? = null) {
    val stockLabel = when {
        p.stockQuantity == 0.0 -> "نفد" to OyoTone.Danger
        p.stockQuantity <= p.minimumStock -> "منخفض" to OyoTone.Warning
        else -> "متوفر" to OyoTone.Success
    }
    Row(Modifier.fillMaxWidth().oyoCard()
        .then(if (onClick != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick) else Modifier)
        .padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProductImage(p, dim = 44.dp, rounded = 12.dp)
        Column(Modifier.weight(1f)) {
            Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = OyoCss.foreground, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(listOf(p.id, p.barcode, p.unit).filter { it.isNotBlank() }.joinToString(" • "),
                fontSize = 11.sp, color = OyoCss.mutedForeground, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(p.stockQuantity.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OyoCss.foreground)
            OyoPill(stockLabel.first, stockLabel.second)
        }
    }
}

@Composable
private fun InventoryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), color = OyoCss.mutedForeground)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

/** OYO-ITEM-01: one product form for phone and wide screens (add + edit). */
@Composable
internal fun InventoryProductForm(
    existing: Product?,
    categories: List<String> = emptyList(),
    warehouses: List<Warehouse> = listOf(Warehouse("MAIN", "المخزن الرئيسي")),
    onSave: (Product, OpeningStock?) -> Boolean,
    onCancel: () -> Unit = {}
) {
    val books = LocalDeviceBooks.current
    val editing = existing != null
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.description.orEmpty()) }
    var code by remember { mutableStateOf(existing?.barcode.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category?.takeIf { it.isNotBlank() && it != "عام" }.orEmpty()) }
    var newCategory by remember { mutableStateOf("") }
    var categoryMenu by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(existing?.unit ?: "حبة") }
    var cartonUnit by remember { mutableStateOf(existing?.cartonUnit ?: "كرتون") }
    var unitsPerCarton by remember { mutableStateOf((existing?.unitsPerCarton ?: 1).toString()) }
    var retail by remember { mutableStateOf(existing?.sellPrice?.takeIf { it > 0 }?.inventoryMoney().orEmpty()) }
    var cartonPrice by remember { mutableStateOf(existing?.let { p ->
        if (p.wholesalePrice > 0L && p.unitsPerCarton > 1) (p.wholesalePrice * p.unitsPerCarton).inventoryMoney() else "" }.orEmpty()) }
    var openingQty by remember { mutableStateOf("") }
    var openingIsSub by remember { mutableStateOf(false) }
    var openingCost by remember { mutableStateOf("") }
    var openingDate by remember { mutableStateOf(personalDate(kotlin.time.Clock.System.now().toEpochMilliseconds())) }
    var warehouse by remember { mutableStateOf("MAIN") }
    var warehouseMenu by remember { mutableStateOf(false) }
    var expiry by remember { mutableStateOf(existing?.expiryDate?.let { personalDate(it) }.orEmpty()) }
    var imageUrls by remember { mutableStateOf(existing?.imageUrls?.joinToString("\n").orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var advanced by remember { mutableStateOf(false) }
    var semiWholesale by remember { mutableStateOf(existing?.semiWholesalePrice?.takeIf { it > 0 }?.inventoryMoney().orEmpty()) }
    var packageUnit by remember { mutableStateOf(existing?.packageUnit ?: "باكت") }
    var unitsPerPackage by remember { mutableStateOf((existing?.unitsPerPackage ?: 1).toString()) }
    var minimumStock by remember { mutableStateOf((existing?.minimumStock ?: 0.0).toString()) }
    var published by remember { mutableStateOf(existing?.published ?: false) }
    val savedCategories = remember(books) {
        (books?.setting("inventory.categories").orEmpty().split(',').map { it.trim() } + categories)
            .filter { it.isNotBlank() && it != "عام" }.distinct()
    }
    val factorValue = normalizeInventoryNumber(unitsPerCarton.ifBlank { "1" }).toIntOrNull()
    val currentImages = imageUrls.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val subLabel = cartonUnit.ifBlank { "الوحدة الفرعية" }
    val baseLabel = unit.ifBlank { "الوحدة الأساسية" }
    Column(Modifier.fillMaxSize().background(OyoCss.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("البيانات الأساسية", color = OyoPrimaryDeep, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(name, { name = it.take(160) }, Modifier.fillMaxWidth(), label = { Text("اسم الصنف *") }, singleLine = true)
                    // Category: pick from saved list or type a new one that is stored for later.
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }, Modifier.fillMaxWidth()) {
                            Text(category.ifBlank { "المجموعة (اختياري)" })
                        }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            DropdownMenuItem(text = { Text("بدون مجموعة") }, onClick = { category = ""; categoryMenu = false })
                            savedCategories.forEach { c ->
                                DropdownMenuItem(text = { Text(if (category == c) "✓ " + c else c) }, onClick = { category = c; categoryMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(newCategory, { newCategory = it.take(60) }, Modifier.fillMaxWidth(),
                        label = { Text("أو أضف مجموعة جديدة (تُحفظ للاستخدام لاحقًا)") }, singleLine = true)
                    OutlinedTextField(notes, { notes = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text("ملاحظات") })
                }
            }
            Panel {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الباركود والصورة", color = OyoPrimaryDeep, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(code, { code = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("الباركود (اختياري)") }, singleLine = true)
                    ProductBarcodeScanner { scanned -> code = scanned.trim(); error = null }
                    Text("صورة المنتج", fontWeight = FontWeight.Medium)
                    ProductMediaEditor(
                        imageRefs = currentImages,
                        onImageRefsChanged = { imageUrls = if (editing) it.joinToString("\n") else it.takeLast(1).joinToString("\n") },
                        onBarcodeScanned = { code = it }
                    )
                }
            }
            Panel {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الوحدات", color = OyoPrimaryDeep, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(unit, { if (!editing) unit = it.take(40) }, Modifier.fillMaxWidth(),
                        label = { Text("الوحدة الأساسية *") }, singleLine = true, enabled = !editing)
                    OutlinedTextField(cartonUnit, { if (!editing) cartonUnit = it.take(40) }, Modifier.fillMaxWidth(),
                        label = { Text("الوحدة الفرعية (اختياري)") }, singleLine = true, enabled = !editing)
                    OutlinedTextField(unitsPerCarton, { if (!editing) unitsPerCarton = it.take(7) }, Modifier.fillMaxWidth(),
                        label = { Text("عبوة الوحدة الفرعية (كم $baseLabel في 1 $subLabel)") }, singleLine = true, enabled = !editing)
                    if (factorValue != null && factorValue > 1) {
                        Text("1 $subLabel = $factorValue $baseLabel", color = OyoPrimaryDeep, fontWeight = FontWeight.Medium)
                    }
                    if (editing) Text("لا يمكن تغيير الوحدة أو معاملها بعد إنشاء الصنف.", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!editing) {
                Panel {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الرصيد الافتتاحي", color = OyoPrimaryDeep, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(openingQty, { openingQty = it.take(12) }, Modifier.weight(1f),
                                label = { Text("الكمية") }, singleLine = true)
                            OutlinedTextField(openingCost, { openingCost = it.take(12) }, Modifier.weight(1f),
                                label = { Text("تكلفة الوحدة (ريال)") }, singleLine = true)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = !openingIsSub, onClick = { openingIsSub = false }, label = { Text("الكمية بـ $baseLabel") })
                            Spacer(Modifier.width(6.dp))
                            FilterChip(selected = openingIsSub, onClick = { openingIsSub = true },
                                label = { Text("الكمية بـ $subLabel") }, enabled = factorValue != null && factorValue > 1)
                        }
                        Text(if (openingIsSub && factorValue != null && factorValue > 1)
                            "ستُحوَّل تلقائيًا: الكمية × $factorValue = ${baseLabel}، والتكلفة لكل $baseLabel تُحسب من تكلفة الـ$subLabel."
                            else "الكمية والتكلفة هنا لكل $baseLabel.", style = MaterialTheme.typography.bodySmall)
                        Box {
                            OutlinedButton(onClick = { warehouseMenu = true }, Modifier.fillMaxWidth()) {
                                Text("المخزن: " + (warehouses.firstOrNull { it.id == warehouse }?.name ?: "المخزن الرئيسي"))
                            }
                            DropdownMenu(expanded = warehouseMenu, onDismissRequest = { warehouseMenu = false }) {
                                warehouses.forEach { w ->
                                    DropdownMenuItem(text = { Text(w.name) }, onClick = { warehouse = w.id; warehouseMenu = false })
                                }
                            }
                        }
                        OutlinedTextField(openingDate, { openingDate = it.take(10) }, Modifier.fillMaxWidth(),
                            label = { Text("تاريخ الرصيد (YYYY-MM-DD)") }, singleLine = true)
                        OutlinedTextField(expiry, { expiry = it.take(10) }, Modifier.fillMaxWidth(),
                            label = { Text("تاريخ انتهاء الصلاحية (اختياري) YYYY-MM-DD") }, singleLine = true)
                    }
                }
            } else {
                Panel {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الرصيد", color = OyoPrimaryDeep, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("الرصيد الحالي: ${existing!!.stockQuantity} $baseLabel", fontWeight = FontWeight.Medium)
                        Text("تعديل الرصيد والتكلفة من تسوية المخزون.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(expiry, { expiry = it.take(10) }, Modifier.fillMaxWidth(),
                            label = { Text("تاريخ انتهاء الصلاحية (اختياري) YYYY-MM-DD") }, singleLine = true)
                    }
                }
            }
            Panel {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أسعار البيع", color = OyoPrimaryDeep, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(retail, { retail = it.take(12) }, Modifier.fillMaxWidth(),
                        label = { Text("سعر بيع $baseLabel (اختياري)") }, singleLine = true)
                    OutlinedTextField(cartonPrice, { cartonPrice = it.take(12) }, Modifier.fillMaxWidth(),
                        label = { Text("سعر بيع $subLabel كاملًا (اختياري)") }, singleLine = true)
                    val cartonValue = parseInventoryMoney(cartonPrice.ifBlank { "0" })
                    if (cartonValue != null && cartonValue > 0L && factorValue != null && factorValue > 1) {
                        Text("السعر لكل $baseLabel محسوب تقريبًا: ${(basePriceFromPack(cartonValue, factorValue) ?: 0L).inventoryMoney()} (مستقل عن سعر البيع المباشر)",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "إخفاء الخيارات الإضافية" else "خيارات إضافية") }
            if (advanced) {
                OutlinedTextField(packageUnit, { packageUnit = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("اسم وحدة الباكت") }, singleLine = true)
                OutlinedTextField(unitsPerPackage, { unitsPerPackage = it.take(7) }, Modifier.fillMaxWidth(), label = { Text("عدد القطع في الباكت") }, singleLine = true)
                OutlinedTextField(semiWholesale, { semiWholesale = it.take(12) }, Modifier.fillMaxWidth(), label = { Text("سعر نصف الجملة للوحدة الأساسية") }, singleLine = true)
                OutlinedTextField(minimumStock, { minimumStock = it.take(12) }, Modifier.fillMaxWidth(), label = { Text("حد تنبيه المخزون") }, singleLine = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("نشر المنتج في المتجر", fontWeight = FontWeight.Medium)
                        Text(if (published) "ظاهر للعملاء" else "مخفي", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = published, onCheckedChange = { published = it })
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp)) { Text("إلغاء") }
            Button(onClick = {
                val chosenCategory = newCategory.trim().ifBlank { category.trim() }.ifBlank { "عام" }
                val retailValue = parseInventoryMoney(retail.ifBlank { "0" })
                val semiValue = parseInventoryMoney(semiWholesale.ifBlank { "0" })
                val cartonValue = parseInventoryMoney(cartonPrice.ifBlank { "0" })
                val qty = normalizeInventoryNumber(openingQty.ifBlank { "0" }).toDoubleOrNull()
                val cost = parseInventoryMoney(openingCost.ifBlank { "0" })
                val factor = normalizeInventoryNumber(unitsPerCarton.ifBlank { "1" }).toIntOrNull()
                val packageFactor = normalizeInventoryNumber(unitsPerPackage.ifBlank { "1" }).toIntOrNull()
                val minimum = normalizeInventoryNumber(minimumStock).toDoubleOrNull()
                val expiryValue = if (expiry.isBlank()) null else parseExpiryDate(expiry)
                val openingAt = if (openingDate.isBlank()) null else parseExpiryDate(openingDate)
                val images = imageUrls.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                // Sub-unit price is independent of the base price: round to the nearest fils per base unit.
                val wholesaleValue = basePriceFromPack(cartonValue ?: 0L, factor ?: 1) ?: 0L
                error = when {
                    name.isBlank() -> "أدخل اسم الصنف."
                    unit.isBlank() -> "أدخل الوحدة الأساسية."
                    factor == null || factor < 1 || factor > 1_000_000 -> "أدخل عددًا صحيحًا صحيحًا لعبوة الوحدة الفرعية."
                    packageFactor == null || packageFactor < 1 || factor < packageFactor -> "تحقق من عدد القطع في الباكت."
                    retailValue == null -> "أدخل سعر بيع صحيحًا أو اتركه فارغًا."
                    cartonValue == null -> "أدخل سعر بيع صحيحًا للوحدة الفرعية أو اتركه فارغًا."
                    semiValue == null -> "أدخل سعر نصف جملة صحيحًا أو اتركه فارغًا."
                    cartonValue > 0L && retailValue > 0L && retailValue < wholesaleValue -> "سعر بيع $baseLabel أقل من سعر $subLabel المحسوب."
                    semiValue > 0L && retailValue > 0L && retailValue < semiValue -> "سعر نصف الجملة أعلى من سعر التجزئة."
                    minimum == null || !minimum.isFinite() || minimum < 0 -> "أدخل حد تنبيه مخزون صحيحًا."
                    expiry.isNotBlank() && expiryValue == null -> "أدخل تاريخ الصلاحية بصيغة YYYY-MM-DD (مثال 2027-01-31)."
                    !editing && (qty == null || !qty.isFinite() || qty < 0.0) -> "أدخل كمية افتتاحية صحيحة."
                    !editing && cost == null -> "أدخل تكلفة الوحدة بصيغة صحيحة."
                    !editing && qty != null && qty > 0.0 && cost == 0L -> "أدخل تكلفة الوحدة عند تسجيل كمية افتتاحية موجبة."
                    !editing && openingDate.isNotBlank() && openingAt == null -> "أدخل تاريخ الرصيد بصيغة YYYY-MM-DD."
                    !editing && openingIsSub && (factor == null || factor <= 1) -> "عبوة الوحدة الفرعية يجب أن تكون أكبر من 1 لاستخدامها في الرصيد الافتتاحي."
                    images.size > (if (editing) 6 else 1) -> "الحد الأقصى للصور 6 صور."
                    else -> null
                }
                if (error == null) {
                    if (newCategory.isNotBlank()) {
                        val next = (savedCategories + newCategory.trim()).distinct().joinToString(",")
                        books?.saveSetting("inventory.categories", next)
                    }
                    val draft = Product(
                        id = existing?.id.orEmpty(),
                        name = name.trim(),
                        barcode = code.trim(),
                        buyPrice = existing?.buyPrice ?: 0L,
                        sellPrice = retailValue ?: 0L,
                        stockQuantity = 0.0,
                        category = chosenCategory,
                        unit = unit.trim(),
                        inventoryValue = existing?.inventoryValue ?: 0L,
                        description = notes.trim(),
                        imageUrls = images,
                        packageUnit = packageUnit.trim().ifBlank { "باكت" },
                        unitsPerPackage = packageFactor ?: 1,
                        cartonUnit = cartonUnit.trim().ifBlank { "كرتون" },
                        unitsPerCarton = factor ?: 1,
                        wholesalePrice = wholesaleValue,
                        semiWholesalePrice = semiValue ?: 0L,
                        minimumStock = minimum ?: 0.0,
                        published = published && (retailValue ?: 0L) > 0L,
                        expiryDate = expiryValue
                    )
                    val opening = if (editing) null else OpeningStock(
                        quantity = qty ?: 0.0,
                        unitIsSub = openingIsSub,
                        unitCost = cost ?: 0L,
                        warehouseId = warehouse,
                        date = openingAt,
                        expiryDate = expiryValue
                    )
                    val saved = onSave(draft, opening)
                    if (!saved) error = if (editing) "تعذر حفظ التعديلات. تحقق من الباركود أو تغيير الوحدات." else "تعذر الحفظ. تحقق من الباركود والرصيد أو التخزين المحلي."
                }
            }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary)) {
                Text(if (editing) "حفظ التعديلات" else "حفظ الصنف", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun Long.inventoryMoney(): String =
    "${this / 100}.${kotlin.math.abs(this % 100).toString().padStart(2, '0')}"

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



