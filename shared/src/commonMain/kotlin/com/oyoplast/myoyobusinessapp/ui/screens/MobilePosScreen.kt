package com.oyoplast.myoyobusinessapp.ui.screens

import com.oyoplast.myoyobusinessapp.data.DocShareTemplate
import com.oyoplast.myoyobusinessapp.data.ShopLetterhead
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.platformDocShareActions
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.oyoplast.myoyobusinessapp.data.DocOutbox
import com.oyoplast.myoyobusinessapp.data.InvoiceSendResult
import com.oyoplast.myoyobusinessapp.data.buildInvoiceDoc
import com.oyoplast.myoyobusinessapp.data.newDocUuid
import com.oyoplast.myoyobusinessapp.data.normalizeYemeniPhone
import com.oyoplast.myoyobusinessapp.data.sendInvoiceDoc
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.oyoPhone
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.ui.platformDocumentAction
import com.oyoplast.myoyobusinessapp.ui.theme.*
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

private fun Long.amount(): String = rials().substringBefore(" ")

private enum class PosStep { CATALOG, CART, CUSTOMER, PAYMENT, RECEIPT }
private enum class PaymentKind(val title: String) { CASH("مدفوع"), CREDIT("آجل"), PARTIAL("جزئي وآجل") }

/** OYO-SYNC-04: a credit sale handed to the documents path — nothing is posted on this device
 *  until the customer approves; [queued] means it is waiting in the outbox for connectivity. */
private data class PendingSaleDoc(
    val id: String, val peerName: String, val items: List<InvoiceItem>,
    val discount: Long, val total: Long, val queued: Boolean
)

/**
 * Mobile selling flow. Real repository data only: prices, stock, customers
 * and posting come from the business engines. Camera scanning, item photos
 * and printing are not implemented here.
 */
@Composable
internal fun MobilePosScreen(repository: BusinessRepository, onCart: (Boolean) -> Unit = {}, onBack: (() -> Unit)? = null, onMulti: (() -> Unit)? = null) {
    val documentAction=platformDocumentAction()
    val shareActions=platformDocShareActions()
    val books=LocalDeviceBooks.current
    val letterhead=remember(books){ShopLetterhead.load(books)}
    var step by remember { mutableStateOf(PosStep.CATALOG) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    val cart = remember { mutableStateListOf<InvoiceItem>() }
    val hasItems = cart.isNotEmpty()
    SideEffect { onCart(hasItems) }
    var discountText by remember { mutableStateOf("0") }
    var discountPercent by remember { mutableStateOf(true) }
    var paidText by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf(PaymentKind.CASH) }
    var funds by remember { mutableStateOf(FundsAccount.CASH) }
    var costCenter by remember { mutableStateOf<String?>(null) }
    var warehouse by remember { mutableStateOf("MAIN") }
    var customerId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var receipt by remember { mutableStateOf<Invoice?>(null) }
    var sendingDoc by remember { mutableStateOf(false) }
    var sentDoc by remember { mutableStateOf<PendingSaleDoc?>(null) }
    val scope = rememberCoroutineScope()
    val subtotal = try { cart.fold(0L) { sum, item -> checkedAdd(sum, item.total) } } catch (_: ArithmeticException) { null }
    val discountPct = discountText.trim().toLongOrNull()
    val discount: Long? = if (discountPercent) {
        if (discountPct == null || discountPct !in 0L..100L || subtotal == null) null else subtotal * discountPct / 100
    } else parseRialMinor(discountText)
    val customers = repository.contacts.filter { it.type == Contact.ContactType.CUSTOMER }
    val selectedCustomer = customers.find { it.id == customerId }

    fun changeQuantity(product: Product, delta: Int, price: Long? = null) {
        val unitPrice = price ?: product.sellPrice
        val index = cart.indexOfFirst { it.productId == product.id && it.unitPrice == unitPrice }
        val existing = cart.getOrNull(index)
        val qty = (existing?.quantity?.toLong() ?: 0L) + delta
        if (qty <= 0) {
            if (index >= 0) cart.removeAt(index)
            message = null
            return
        }
        val otherQuantity = cart.filterIndexed { i, item -> i != index && item.productId == product.id }.sumOf { it.quantity }
        if (otherQuantity + qty > repository.warehouseQuantity(product.id, "MAIN") || unitPrice <= 0L || qty > Long.MAX_VALUE / unitPrice) {
            message = "الكمية غير متاحة أو السعر غير محدد."
            return
        }
        val line = InvoiceItem(product.id, product.name, qty.toDouble(), unitPrice, unitPrice * qty)
        if (index < 0) cart.add(line) else cart[index] = line
        message = null
    }

    fun postingItems(): List<InvoiceItem>? {
        return try {
            cart.groupBy { it.productId }.values.map { rows ->
                val quantity = rows.sumOf { it.quantity }.toLong()
                val total = rows.fold(0L) { sum, row -> checkedAdd(sum, row.total) }
                if (quantity <= 0L || total % quantity != 0L) return null
                rows.first().copy(quantity = quantity.toDouble(), unitPrice = total / quantity, total = total)
            }
        } catch (_: ArithmeticException) { null }
    }

    // OYO-TAX-02: net payable shown to the cashier is the amount processSale will post (VAT included).
    val salePreview = if (discount != null) postingItems()?.let { repository.previewSaleTotals(it, discount) } else null
    val due = salePreview?.total
    val saleTax = salePreview?.tax ?: 0L

    fun reset() {
        cart.clear()
        discountText = "0"
        discountPercent = true
        paidText = ""
        customerId = null
        payment = PaymentKind.CASH
        funds = FundsAccount.CASH
        receipt = null
        sentDoc = null
        message = null
        step = PosStep.CATALOG
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        PosHeader(
            when (step) {
                PosStep.CATALOG -> "نقطة البيع السريع (POS)"
                PosStep.CART -> "سلة المبيعات"
                PosStep.CUSTOMER -> "العميل والخصم"
                PosStep.PAYMENT -> "اختيار العميل وطريقة الدفع"
                PosStep.RECEIPT -> "فاتورة البيع"
            },
            when (step) {
                PosStep.CATALOG -> "cart"; PosStep.CART -> "cart"; PosStep.CUSTOMER -> "person"; PosStep.PAYMENT -> "hand"; PosStep.RECEIPT -> "receipt"
            },
            back = when (step) {
                PosStep.CART -> ({ message = null; step = PosStep.CATALOG })
                PosStep.CUSTOMER -> ({ message = null; step = PosStep.CART })
                PosStep.PAYMENT -> ({ message = null; step = PosStep.CUSTOMER })
                else -> onBack
            },
            onMulti = if (step == PosStep.CATALOG) onMulti else null
        )
        Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                PosStep.CATALOG -> {
                    PosSearch(query, { query = it }) {
                        ProductBarcodeScanner(compact = true) { scanned ->
                            query = scanned
                            category = ""
                            val match = repository.products.singleOrNull { it.barcode == scanned.trim() }
                            if (match != null) changeQuantity(match, 1, match.sellPrice)
                            else message = "لم يُعثر على صنف بهذا الباركود."
                        }
                    }
                    val categories = repository.products.map { it.category }.filter { it.isNotBlank() }.distinct()
                    // Reference chip row: gap-2 (8px), "الكل" first and active (pos.tsx:78-85).
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { OyoChip("الكل", category.isEmpty()) { category = "" } }
                        items(categories) { c -> OyoChip(c, category == c) { category = c } }
                    }
                    val visible = repository.products.filter {
                        (category.isEmpty() || category == it.category) &&
                            (it.name.contains(query, ignoreCase = true) || it.barcode.contains(query))
                    }
                    if (visible.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            EmptyState(
                                if (repository.products.isEmpty()) "أضف أصنافاً من قسم المخزون" else "لا توجد نتائج",
                                "جرّب اسمًا آخر أو رقم الباركود", "box")
                        }
                    } else {
                        // Reference grid is a fixed three columns, gap-2 (pos.tsx:88).
                        LazyVerticalGrid(columns = GridCells.Adaptive(108.dp), modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(visible, key = { it.id }) { product ->
                                val available = repository.warehouseQuantity(product.id, "MAIN")
                                // Reference card (pos.tsx:88-105): rounded-2xl, p-2, centered content,
                                // name 14px bold truncate, unit 12px muted truncate, then a row with a
                                // 24px primary "+" square and the price at 14px.
                                Column(Modifier.oyoCard().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    ProductImage(product, dim = 84.dp)
                                    Text(product.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OyoCss.foreground,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth())
                                    Text(
                                        product.unit.ifBlank { product.cartonUnit },
                                        fontSize = 12.sp, color = OyoCss.mutedForeground,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth())
                                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(50))
                                            .background(if (available >= 1.0) OyoCss.primary else OyoCss.muted)
                                            .clickable(enabled = available >= 1.0, role = Role.Button) { changeQuantity(product, 1, product.sellPrice) },
                                            contentAlignment = Alignment.Center) {
                                            Glyph("plus", if (available >= 1.0) Color.White else OyoCss.mutedForeground, Modifier.size(15.dp))
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Text(product.sellPrice.amount() + " ريال", color = OyoCss.foreground, fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (product.unitsPerCarton > 1 && product.wholesalePrice > 0L &&
                                        product.wholesalePrice <= Long.MAX_VALUE / product.unitsPerCarton) {
                                        OutlinedButton(
                                            onClick = { changeQuantity(product, product.unitsPerCarton, product.wholesalePrice) },
                                            enabled = available >= product.unitsPerCarton,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("${product.cartonUnit} • ${(product.wholesalePrice * product.unitsPerCarton).rials()}", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    CartBar(cart.size, subtotal)
                    BigButton(onClick = { message = null; step = PosStep.CART }, enabled = cart.isNotEmpty() && subtotal != null) {
                        Text("إتمام البيع", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                PosStep.CART -> {
                    var discountSheet by remember { mutableStateOf(false) }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(cart.toList(), key = { "${it.productId}:${it.unitPrice}" }) { item ->
                            val product = repository.products.find { it.id == item.productId }
                            // Reference cart line (cart.tsx:61-79): Panel p-2.5, 56px rounded-xl image,
                            // name text-base bold / unit text-xs / "qty × price ريال", then a column
                            // holding the qty stepper and the line total, and a bare destructive trash.
                            Panel(Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (product != null) ProductImage(product, dim = 68.dp, rounded = 12.dp)
                                    else Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                        .background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                                        Glyph("box", OyoCss.primary, Modifier.size(30.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(item.productName, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                            color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(product?.cartonUnit?.takeIf { it.isNotBlank() } ?: "حبة",
                                            fontSize = 12.sp, color = OyoCss.mutedForeground,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${item.quantity} × ${item.unitPrice.rials().substringBefore(" ")} ريال",
                                            fontSize = 12.sp, color = OyoCss.foreground,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Column(horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            QtyButton("−") { product?.let { changeQuantity(it, -1, item.unitPrice) } }
                                            Text(item.quantity.toLong().toString(), fontWeight = FontWeight.Bold,
                                                modifier = Modifier.widthIn(min = 24.dp), textAlign = TextAlign.Center)
                                            QtyButton("+") { product?.let { changeQuantity(it, 1, item.unitPrice) } }
                                        }
                                        Text(item.total.rials(), fontWeight = FontWeight.Bold,
                                            color = OyoCss.foreground, fontSize = 14.sp, maxLines = 1)
                                    }
                                    Box(Modifier.clip(OyoRadius.pillShape)
                                        .clickable(role = Role.Button) { cart.remove(item) }
                                        .padding(4.dp), contentAlignment = Alignment.Center) {
                                        Glyph("trash", OyoCss.destructive, Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                    // Reference cart summary (cart.tsx:82-104): items subtotal, tappable discount row
                    // with edit icon opening bottom sheet, and highlighted primary-soft "الصافي" bar.
                    Panel(Modifier.fillMaxWidth()) {
                        PosRow("إجمالي الأصناف (${cart.size})", subtotal)
                        HorizontalDivider(color = OyoCss.border)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { discountSheet = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("الخصم", color = OyoCss.mutedForeground, fontSize = 14.sp)
                                Glyph("edit", OyoCss.primary, Modifier.size(15.dp))
                            }
                            Text(
                                if (discount == null) "قيمة غير صالحة"
                                else if (discount > 0L) "-${discount.rials()}"
                                else discount.rials(),
                                color = if (discount == null || discount > 0L) OyoCss.destructive else OyoCss.foreground,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(OyoCss.primarySoft)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("الصافي", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                            Text(due?.rials() ?: "—", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                        }
                    }
                    BigButton(onClick = { message = null; step = PosStep.CUSTOMER },
                        enabled = cart.isNotEmpty() && due != null && due > 0L) {
                        Text("متابعة", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    if (discountSheet) {
                        OyoSheet(onDismiss = { discountSheet = false }, title = "قيمة الخصم") {
                            OutlinedTextField(discountText, { discountText = it }, Modifier.fillMaxWidth(),
                                singleLine = true, label = { Text(if (discountPercent) "الخصم (%)" else "الخصم (ريال)") }, shape = OyoRadius.buttonShape,
                                isError = discount == null || due == null)
                            Spacer(Modifier.height(12.dp))
                            BigButton(onClick = { discountSheet = false }) {
                                Text("تطبيق الخصم", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                PosStep.CUSTOMER -> {
                    var customerQuery by remember { mutableStateOf("") }
                    val list = customers.filter {
                        customerQuery.isBlank() || it.name.contains(customerQuery, true) || it.phone.contains(customerQuery)
                    }
                    // Phone is the key: any OYO subscriber number is found, added and selected in one tap.
                    val lookupCall = postingReader()
                    var peer by remember { mutableStateOf<JsonObject?>(null) }
                    var peerNote by remember { mutableStateOf("") }
                    var peers by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
                    LaunchedEffect(customerQuery) {
                        peer = null; peerNote = ""; peers = emptyList()
                        val normalized = oyoPhone(customerQuery)
                        if (normalized.isEmpty()) {
                            // Directory search by name / shop / city for non-numeric queries.
                            val text = customerQuery.trim()
                            if (text.length >= 2) {
                                delay(350)
                                runCatching { api(lookupCall, req("search") { put("q", text) }) as JsonObject }
                                    .onSuccess { res -> peers = (res["people"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().take(6) }
                            }
                            return@LaunchedEffect
                        }
                        val digits = normalized.takeLast(9)
                        if (customers.any { it.phone.filter { ch -> ch.isDigit() }.endsWith(digits) }) return@LaunchedEffect
                        delay(350)
                        runCatching { api(lookupCall, req("lookup") { put("phone", normalized) }) as JsonObject }
                            .onSuccess { peer = it }
                            .onFailure { peerNote = "تعذر البحث في دليل أويو الآن. تحقق من الاتصال." }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                OyoSearchField(customerQuery, { customerQuery = it }, "ابحث عن عميل بالاسم أو الرقم...", Modifier.weight(1f))
                                Row(Modifier.height(48.dp).clip(OyoRadius.pillShape).background(OyoCss.primary)
                                    .clickable(role = Role.Button) { message = "أضف العملاء من شاشة العملاء والموردون." }
                                    .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Glyph("person", Color.White, Modifier.size(18.dp))
                                    Text("إضافة عميل", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                        item {
                            val found = peer
                            if (found != null) {
                                Panel(Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                        val digits = oyoPhone(customerQuery).takeLast(9)
                                        val newId = "oyo-$digits"
                                        val oyoName = found.str("name").ifBlank { "مشترك أويو" }
                                        if (customers.none { it.id == newId }) {
                                            repository.addContact(Contact(newId, oyoName, digits, Contact.ContactType.CUSTOMER, 0L))
                                        }
                                        customerId = newId
                                        customerQuery = ""
                                    }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                                            Glyph("person", OyoCss.primary, Modifier.size(20.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text("مشترك في أويو: ${found.str("name")}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                            val bits = listOf(found.str("shop_name"), found.str("activity"), found.str("governorate"), found.str("market"))
                                                .filter { it.isNotBlank() }.joinToString(" · ")
                                            if (bits.isNotBlank()) Text(bits, fontSize = 11.5.sp, color = OyoCss.mutedForeground, maxLines = 2)
                                            Text("اضغط لإضافته واختياره فورًا", fontSize = 11.5.sp, color = OyoCss.primary)
                                        }
                                        Glyph("plus", OyoCss.primary, Modifier.size(18.dp))
                                    }
                                }
                            } else if (peerNote.isNotBlank()) {
                                Text(peerNote, fontSize = 12.sp, color = OyoCss.mutedForeground)
                            }
                            peers.forEach { person ->
                                val personPhone = person.str("phone").filter { ch -> ch.isDigit() }.takeLast(9)
                                Panel(Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                        val newId = "oyo-$personPhone"
                                        if (customers.none { it.id == newId }) {
                                            repository.addContact(Contact(newId, person.str("name").ifBlank { "مشترك أويو" }, personPhone, Contact.ContactType.CUSTOMER, 0L))
                                        }
                                        customerId = newId
                                        customerQuery = ""
                                    }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                                            Glyph("person", OyoCss.primary, Modifier.size(20.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text("${person.str("name")} · $personPhone", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                            val bits = listOf(person.str("shop_name"), person.str("activity"), person.str("governorate"), person.str("market"))
                                                .filter { it.isNotBlank() }.joinToString(" · ")
                                            if (bits.isNotBlank()) Text(bits, fontSize = 11.5.sp, color = OyoCss.mutedForeground, maxLines = 2)
                                        }
                                        Glyph("plus", OyoCss.primary, Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("قائمة العملاء (${customers.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                Glyph("people", OyoCss.primary, Modifier.size(18.dp))
                            }
                        }
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                list.forEach { c ->
                                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { customerId = c.id }.padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (c.phone.isNotBlank()) Text(c.phone, fontSize = 12.sp, color = OyoCss.mutedForeground, maxLines = 1)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("رصيد مستحق", fontSize = 11.sp, color = OyoCss.mutedForeground)
                                            Text(c.balance.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                                color = if (c.balance > 0) OyoCss.destructive else OyoCss.foreground, maxLines = 1)
                                        }
                                        PosRadio(customerId == c.id)
                                    }
                                    HorizontalDivider(color = OyoCss.border)
                                }
                                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { customerId = null }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text("عميل نقدي", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                        Text("بدون حساب", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                    }
                                    PosRadio(customerId == null)
                                }
                            }
                        }
                        item {
                            Text("الخصم", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().clip(OyoRadius.pillShape).background(OyoCss.muted)
                                    .padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    PosSegment("نسبة مئوية", discountPercent) { discountPercent = true; discountText = "0" }
                                    PosSegment("مبلغ ثابت", !discountPercent) { discountPercent = false; discountText = "0" }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column {
                                        Text("قيمة الخصم", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                        Text((discount ?: 0L).rials().substringBefore(" ") + " ريال", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                            color = if (discount == null) OyoCss.destructive else OyoCss.primary)
                                    }
                                    Row(Modifier.weight(1f).height(46.dp).oyoCard(OyoRadius.cardShape, borderColor = OyoCss.border)
                                        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        BasicTextField(discountText, { discountText = it }, Modifier.weight(1f), singleLine = true,
                                            textStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, textAlign = TextAlign.End),
                                            decorationBox = { inner -> Box(contentAlignment = Alignment.CenterEnd) { inner() } })
                                        Text(if (discountPercent) " %" else " ريال", fontSize = 14.sp, color = OyoCss.mutedForeground)
                                    }
                                }
                            }
                        }
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                PosRow("إجمالي الفاتورة", subtotal)
                                PosRow("الخصم", discount)
                                if (saleTax > 0L) PosRow("ضريبة القيمة المضافة", saleTax)
                                HorizontalDivider(color = OyoCss.border)
                                PosRow("الإجمالي المطلوب", due, strong = true)
                            }
                        }
                    }
                    BigButton(onClick = { message = null; step = PosStep.PAYMENT },
                        enabled = cart.isNotEmpty() && due != null && due > 0L) {
                        Text("متابعة للدفع", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                PosStep.PAYMENT -> {
                    var customerSheet by remember { mutableStateOf(false) }
                    val amount = due
                    val paid = when (payment) {
                        PaymentKind.CASH -> amount
                        PaymentKind.CREDIT -> 0L
                        PaymentKind.PARTIAL -> parseRialMinor(paidText)
                    }
                    val validPaid = amount != null && amount > 0L && paid != null && paid in 0L..amount &&
                        (payment != PaymentKind.PARTIAL || (paid > 0L && paid < amount))
                    val needsCustomer = amount != null && paid != null && paid < amount
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Reference customer picker (payment.tsx:87-98): h-13 rounded-2xl border card opening BottomSheet.
                        item {
                            Text("العميل", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                Modifier.fillMaxWidth().height(52.dp)
                                    .oyoCard(OyoRadius.cardShape, borderColor = OyoCss.border)
                                    .clickable(role = Role.Button) { customerSheet = true }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft),
                                    contentAlignment = Alignment.Center) {
                                    Glyph("person", OyoCss.primary, Modifier.size(20.dp))
                                }
                                Text(
                                    selectedCustomer?.name ?: if (needsCustomer) "اختر العميل" else "عميل نقدي",
                                    Modifier.weight(1f),
                                    fontWeight = FontWeight.Bold,
                                    color = if (needsCustomer && selectedCustomer == null) OyoCss.destructive else OyoCss.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(18.dp))
                            }
                        }
                        // Reference 3-column radio cards (payment.tsx:100-125).
                        item {
                            Text("طريقة الدفع", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PaymentKind.entries.forEach { kind ->
                                    val active = payment == kind
                                    val cardIcon = when (kind) {
                                        PaymentKind.CASH -> "wallet"
                                        PaymentKind.CREDIT -> "calendar"
                                        PaymentKind.PARTIAL -> "coins"
                                    }
                                    Box(
                                        Modifier.weight(1f)
                                            .oyoCard(
                                                OyoRadius.cardShape,
                                                color = if (active) OyoCss.primarySoft else OyoCss.card,
                                                borderColor = if (active) OyoCss.primary else OyoCss.border,
                                            )
                                            .clickable(role = Role.RadioButton) { payment = kind; message = null }
                                            .padding(vertical = 12.dp, horizontal = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (active) {
                                            Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp, end = 2.dp)) {
                                                Glyph("check", OyoCss.primary, Modifier.size(14.dp))
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Glyph(cardIcon, if (active) OyoCss.primary else OyoCss.foreground, Modifier.size(26.dp))
                                            Text(kind.title, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                                color = if (active) OyoCss.primary else OyoCss.foreground, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                        if (payment != PaymentKind.CREDIT) item {
                            Text("حساب الاستلام", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FundsAccount.entries.forEach { option ->
                                    val active = funds == option
                                    val label = when (option) {
                                        FundsAccount.CASH -> "الصندوق"
                                        FundsAccount.WALLET -> "المحفظة"
                                        FundsAccount.BANK -> "البنك"
                                    }
                                    Box(
                                        Modifier.weight(1f)
                                            .oyoCard(
                                                OyoRadius.cardShape,
                                                color = if (active) OyoCss.primarySoft else OyoCss.card,
                                                borderColor = if (active) OyoCss.primary else OyoCss.border,
                                            )
                                            .clickable(role = Role.RadioButton) { funds = option }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                            color = if (active) OyoCss.primary else OyoCss.foreground)
                                    }
                                }
                            }
                        }
                        if (repository.warehouses.size > 1) item {
                            Column(Modifier.fillMaxWidth()) {
                                Text("المخزن", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(repository.warehouses, key = { it.id }) { w ->
                                        OyoChip(w.name, warehouse == w.id) { warehouse = w.id }
                                    }
                                }
                            }
                        }
                        if (repository.costCenters.isNotEmpty()) item {
                            Column(Modifier.fillMaxWidth()) {
                                Text("مركز التكلفة (اختياري)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(repository.costCenters, key = { it.id }) { center ->
                                        OyoChip(center.name, costCenter == center.id) {
                                            costCenter = if (costCenter == center.id) null else center.id
                                        }
                                    }
                                }
                            }
                        }
                        // Reference summary panel (payment.tsx:132-145).
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                PosRow("إجمالي الفاتورة", subtotal)
                                HorizontalDivider(color = OyoCss.border)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text("الخصم", color = OyoCss.mutedForeground, fontSize = 14.sp)
                                    Text(
                                        if (discount != null && discount > 0L) "-${discount.rials()}" else (discount?.rials() ?: "—"),
                                        color = if (discount != null && discount > 0L) OyoCss.destructive else OyoCss.foreground,
                                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                    )
                                }
                                if (saleTax > 0L) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("ضريبة القيمة المضافة", color = OyoCss.mutedForeground, fontSize = 14.sp)
                                    Text(saleTax.rials(), color = OyoCss.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .background(OyoCss.primarySoft)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("الصافي المطلوب", fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep, fontSize = 16.sp)
                                    Text(amount?.rials() ?: "—", fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep, fontSize = 20.sp)
                                }
                            }
                        }
                        // Reference paid amount row (payment.tsx:147-167).
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("المبلغ المدفوع", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                if (payment == PaymentKind.PARTIAL) {
                                    Row(
                                        Modifier.width(176.dp).height(48.dp)
                                            .clip(OyoRadius.cardShape)
                                            .background(OyoCss.successSoft)
                                            .border(1.dp, OyoCss.success.copy(alpha = 0.4f), OyoRadius.cardShape)
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Glyph("wallet", OyoCss.success, Modifier.size(18.dp))
                                        BasicTextField(
                                            value = paidText,
                                            onValueChange = { paidText = it },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            textStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, textAlign = TextAlign.End),
                                        )
                                        Text("ريال", fontSize = 12.sp, color = OyoCss.foreground)
                                    }
                                } else {
                                    Text(paid?.rials() ?: "—", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.success)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            val rem = if (validPaid) amount!! - paid!! else null
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("المتبقي", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                Text(rem?.rials() ?: "—", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                    color = if (rem != null && rem > 0L) OyoCss.destructive else OyoCss.success)
                            }
                        }
                    }
                     BigButton(onClick = {
                         if (amount != null && paid != null && discount != null && !sendingDoc) {
                             val contact = if (needsCustomer) selectedCustomer else null
                             val posting = postingItems()
                             if (posting == null) {
                                 message = "تعذر دمج أسعار الصنف بدقة محاسبية. افصل البيع في فاتورتين."
                             } else {
                                 // OYO-SYNC-04: a credit sale to an OYO subscriber travels as a `sale`
                                 // document (no local posting); anything else keeps the local save.
                                 val oyoPhone = contact?.phone?.let { normalizeYemeniPhone(it) }
                                 val doc = if (payment == PaymentKind.CREDIT && saleTax == 0L && oyoPhone != null)
                                     buildInvoiceDoc(posting, discount) else null
                                 val sendCall = postingReader()
                                 if (doc != null && oyoPhone != null && sendCall != null) {
                                     sendingDoc = true
                                     message = null
                                     scope.launch {
                                         val result = sendInvoiceDoc(sendCall, books?.let { DocOutbox(it) },
                                             newDocUuid(), oyoPhone, "sale", doc, note = "فاتورة بيع")
                                         when (result) {
                                             is InvoiceSendResult.Sent -> {
                                                 sentDoc = PendingSaleDoc(result.id, result.peerName, posting, discount, doc.amount, false)
                                                 receipt = null
                                                 step = PosStep.RECEIPT
                                             }
                                             is InvoiceSendResult.Queued -> {
                                                 sentDoc = PendingSaleDoc(result.id, contact?.name ?: oyoPhone, posting, discount, doc.amount, true)
                                                 receipt = null
                                                 step = PosStep.RECEIPT
                                             }
                                             InvoiceSendResult.NotSubscriber -> {
                                                 if (repository.processSale(contact?.id, contact?.name, posting, paid, discount, funds, costCenterId = costCenter, warehouseId = warehouse)) {
                                                     receipt = repository.invoices.lastOrNull()
                                                     message = null
                                                     step = PosStep.RECEIPT
                                                 } else message = "لم تُحفظ الفاتورة. راجع الكمية والأرصدة أو أعد فتح التطبيق."
                                             }
                                             is InvoiceSendResult.Failed -> message = result.message
                                         }
                                         sendingDoc = false
                                     }
                                 } else if (repository.processSale(contact?.id, contact?.name, posting, paid, discount, funds, costCenterId = costCenter, warehouseId = warehouse)) {
                                     receipt = repository.invoices.lastOrNull()
                                     message = null
                                     step = PosStep.RECEIPT
                                 } else message = "لم تُحفظ الفاتورة. راجع الكمية والأرصدة أو أعد فتح التطبيق."
                             }
                         }
                     }, enabled = validPaid && (!needsCustomer || selectedCustomer != null) && !sendingDoc) {
                         Glyph("check", OyoCss.primaryForeground, Modifier.size(20.dp))
                         Spacer(Modifier.width(6.dp))
                         Text(if (sendingDoc) "جارٍ الإرسال…" else "تأكيد البيع", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                     }
                    if (customerSheet) {
                        OyoSheet(onDismiss = { customerSheet = false }, title = "اختر العميل") {
                            if (customers.isEmpty()) {
                                EmptyState("لا توجد حسابات عملاء", "أضف عميلاً من قسم العملاء والموردين", "people")
                            } else {
                                SheetOptions(
                                    options = customers.map { it.id to "${it.name} · ${it.balance.rials()}" },
                                    value = customerId,
                                    onSelect = { id ->
                                        customerId = id
                                        customerSheet = false
                                    },
                                )
                            }
                        }
                    }
                }
                 PosStep.RECEIPT -> {
                     val invoice = receipt
                     val pendingDoc = sentDoc
                     if (pendingDoc != null) {
                         // OYO-SYNC-04: the credit sale was sent to an OYO customer and is posted on
                         // both books (already inverted for the buyer) once the customer approves.
                         LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                             item {
                                 Column(
                                     Modifier.fillMaxWidth().clip(OyoRadius.cardShape)
                                         .background(OyoCss.primarySoft).padding(12.dp),
                                     horizontalAlignment = Alignment.CenterHorizontally,
                                     verticalArrangement = Arrangement.spacedBy(4.dp),
                                 ) {
                                     Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(OyoCss.primary),
                                         contentAlignment = Alignment.Center) {
                                         Glyph("check", OyoCss.primaryForeground, Modifier.size(24.dp))
                                     }
                                     Text(
                                         if (pendingDoc.queued) "أُضيفت الفاتورة إلى طابور الإرسال"
                                         else "أُرسلت الفاتورة إلى " + pendingDoc.peerName,
                                         fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep,
                                         fontSize = 15.sp, textAlign = TextAlign.Center,
                                     )
                                     Text(
                                         if (pendingDoc.queued) "لا يوجد اتصال — ستُرسل تلقائيًا للموافقة عند عودة الإنترنت."
                                         else "بانتظار موافقة العميل؛ تُقيَّد الفاتورة تلقائيًا في الدفترين بعد موافقته.",
                                         color = OyoCss.foreground, fontSize = 12.sp, textAlign = TextAlign.Center,
                                     )
                                 }
                             }
                             item {
                                 Panel(Modifier.fillMaxWidth()) {
                                     Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                         horizontalArrangement = Arrangement.SpaceBetween) {
                                         Text("فاتورة بيع — إرسال عبر أويو", fontSize = 16.sp,
                                             fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                         OyoPill(if (pendingDoc.queued) "في الطابور" else "قيد الموافقة", OyoTone.Info, "cloud")
                                     }
                                     Spacer(Modifier.height(6.dp))
                                     Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                         .background(OyoCss.muted).padding(horizontal = 8.dp, vertical = 6.dp)) {
                                         Text("الصنف", Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                         Text("الكمية", Modifier.width(42.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                         Text("السعر", Modifier.width(56.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                         Text("الإجمالي", Modifier.width(64.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                                     }
                                     pendingDoc.items.forEach { line ->
                                         Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                             verticalAlignment = Alignment.CenterVertically) {
                                             Text(line.productName, Modifier.weight(1f), fontSize = 13.sp,
                                                 fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                             Text(line.quantity.toLong().toString(), Modifier.width(42.dp),
                                                 fontSize = 12.sp, textAlign = TextAlign.Center)
                                             Text(line.unitPrice.rials(), Modifier.width(56.dp),
                                                 fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                             Text(line.total.rials(), Modifier.width(64.dp),
                                                 fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1)
                                         }
                                         HorizontalDivider(color = OyoCss.border)
                                     }
                                     PosRow("الخصم", pendingDoc.discount)
                                     Row(
                                         Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                             .background(OyoCss.primarySoft).padding(horizontal = 12.dp, vertical = 10.dp),
                                         verticalAlignment = Alignment.CenterVertically,
                                         horizontalArrangement = Arrangement.SpaceBetween,
                                     ) {
                                         Text("الصافي", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                         Text((pendingDoc.total * 100L).rials(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                     }
                                     Text("رقم المستند: " + pendingDoc.id, fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                                 }
                             }
                         }
                     } else if (invoice != null) {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Reference success banner (receipt.tsx:95-101): bg-success-soft rounded-2xl.
                            item {
                                Column(
                                    Modifier.fillMaxWidth().clip(OyoRadius.cardShape)
                                        .background(OyoCss.successSoft).padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(OyoCss.success),
                                        contentAlignment = Alignment.Center) {
                                        Glyph("check", OyoCss.primaryForeground, Modifier.size(24.dp))
                                    }
                                    Text("تم حفظ الفاتورة بنجاح (محليًا)", fontWeight = FontWeight.Bold,
                                        color = OyoCss.success, fontSize = 15.sp, textAlign = TextAlign.Center)
                                    Text("حُفظت الفاتورة ورُحّلت إلى الدفتر على الجهاز",
                                        color = OyoCss.foreground, fontSize = 12.sp, textAlign = TextAlign.Center)
                                }
                            }
                            // Reference invoice card (receipt.tsx:103-166).
                            item {
                                Panel(Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Glyph("receipt", OyoCss.foreground, Modifier.size(24.dp))
                                            Text("فاتورة بيع", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                                        }
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("رقم الفاتورة: ${invoice.id}", fontSize = 12.sp, color = OyoCss.mutedForeground, maxLines = 1)
                                            Text(com.oyoplast.myoyobusinessapp.data.personalDate(invoice.timestamp),
                                                fontSize = 12.sp, color = OyoCss.mutedForeground)
                                            OyoPill("حفظ محلي", OyoTone.Info, "cloud")
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(OyoCss.muted).padding(horizontal = 8.dp, vertical = 6.dp)) {
                                        Text("#", Modifier.width(20.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("الصنف", Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("الكمية", Modifier.width(42.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                        Text("السعر", Modifier.width(56.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                        Text("الإجمالي", Modifier.width(64.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                                    }
                                    invoice.items.forEachIndexed { idx, line ->
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Text((idx + 1).toString(), Modifier.width(20.dp), fontSize = 12.sp)
                                            Text(line.productName, Modifier.weight(1f), fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(line.quantity.toLong().toString(), Modifier.width(42.dp),
                                                fontSize = 12.sp, textAlign = TextAlign.Center)
                                            Text(line.unitPrice.rials(), Modifier.width(56.dp),
                                                fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text(line.total.rials(), Modifier.width(64.dp),
                                                fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1)
                                        }
                                        HorizontalDivider(color = OyoCss.border)
                                    }
                                    PosRow("إجمالي الأصناف", runCatching { checkedAdd(invoice.totalAmount, invoice.discount) }.getOrNull())
                                    PosRow("الخصم", invoice.discount)
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                            .background(OyoCss.primarySoft).padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("الصافي", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                        Text(invoice.totalAmount.rials(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                    }
                                    if (invoice.totalAmount - invoice.paidAmount > 0L) {
                                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("المتبقي على العميل", fontSize = 14.sp, color = OyoCss.foreground)
                                            Text((invoice.totalAmount - invoice.paidAmount).rials(), fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold, color = OyoCss.destructive)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth().padding(top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Glyph("wallet", OyoCss.success, Modifier.size(18.dp))
                                        Text(
                                            "طريقة الدفع: ${payment.title} · ${invoice.contactName ?: "عميل نقدي"}",
                                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (invoice.taxAmount > 0L) PosRow("ضريبة القيمة المضافة", invoice.taxAmount)
                                    invoice.dueDate?.let { due ->
                                        Row(Modifier.fillMaxWidth().padding(top = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Glyph("calendar", OyoCss.foreground, Modifier.size(16.dp))
                                            Text("تاريخ الاستحقاق: " + com.oyoplast.myoyobusinessapp.data.personalDate(due),
                                                fontSize = 13.sp, color = OyoCss.foreground)
                                        }
                                    }
                                    if (invoice.notes.isNotBlank()) {
                                        Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(8.dp))
                                            .background(OyoCss.muted).padding(horizontal = 8.dp, vertical = 6.dp)) {
                                            Text("ملاحظات", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                                            Text(invoice.notes, fontSize = 13.sp, color = OyoCss.foreground)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        EmptyState("لا توجد فاتورة محفوظة على هذا الجهاز بعد", "ابدأ بيعًا جديدًا", "receipt")
                        Spacer(Modifier.weight(1f))
                    }
                    val export=invoice?.let { inv ->
                        buildString {
                            val isCredit = inv.paidAmount < inv.totalAmount
                            val customer = inv.contactName ?: "عميل نقدي"
                            val balance = inv.contactId?.let { id -> repository.contacts.firstOrNull { it.id == id }?.balance }
                            appendLine("فاتورة بيع" + (if (isCredit) " — آجل" else " — نقدي"))
                            appendLine("رقم الفاتورة: " + inv.id + "    التاريخ: " + com.oyoplast.myoyobusinessapp.data.personalDate(inv.timestamp))
                            appendLine("العميل: " + customer + (if (isCredit) "    النوع: آجل" else "    النوع: نقدي"))
                            appendLine("----------------------------------------------")
                            appendLine("الصنف | الكمية | السعر | الإجمالي")
                            appendLine("----------------------------------------------")
                            inv.items.forEach { item ->
                                appendLine(item.productName + " | " + item.quantity + " | " + item.unitPrice.rials() + " | " + item.total.rials())
                            }
                            appendLine("----------------------------------------------")
                            appendLine("الخصم: " + inv.discount.rials())
                            appendLine("الإجمالي: " + inv.totalAmount.rials())
                            appendLine("المدفوع: " + inv.paidAmount.rials())
                            appendLine("المتبقي: " + (inv.totalAmount - inv.paidAmount).rials())
                            if (inv.taxAmount > 0L) appendLine("ضريبة القيمة المضافة: " + inv.taxAmount.rials())
                            inv.dueDate?.let { due ->
                                appendLine("تاريخ الاستحقاق: " + com.oyoplast.myoyobusinessapp.data.personalDate(due))
                            }
                            if (inv.notes.isNotBlank()) appendLine("ملاحظات: " + inv.notes)
                            if (balance != null) appendLine("رصيد " + customer + " الحالي: " + balance.rials())
                            appendLine()
                            appendLine("يرجى مراجعة الفاتورة خلال 3 أيام من استلامها؛ ما لم نكن غير مسؤولين.")
                        }
                    }
                    val customerObj = invoice?.contactId?.let { id -> repository.contacts.firstOrNull { it.id == id } }
                    val customerPhone = customerObj?.phone.orEmpty()
                    val waPhone = oyoWhatsAppPhone(customerPhone)
                    val saleCardPair = invoice?.let { inv ->
                        DocShareTemplate.forInvoice(
                            letterhead = letterhead,
                            invoice = inv,
                            date = com.oyoplast.myoyobusinessapp.data.personalDate(inv.timestamp),
                            balanceMinor = customerObj?.balance ?: 0L,
                        )
                    }
                    // Reference 3-button footer (receipt.tsx:78-91): [1.3fr 1fr 1fr].
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton(onClick = { reset() }, modifier = Modifier.weight(1.3f)) {
                            Glyph("plus", OyoCss.primaryForeground, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("بيع جديد", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        BigButton(onClick = {
                            if (saleCardPair != null && shareActions != null) runCatching { shareActions.print(saleCardPair.first) }.onFailure { message = "تعذر فتح الطباعة" }
                            else if (export != null) runCatching { documentAction?.invoke("print", "فاتورة بيع", export) }.onFailure { message = "تعذر فتح الطباعة" }
                        }, enabled = (saleCardPair != null && shareActions != null) || (export != null && documentAction != null),
                            variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                            Glyph("print", OyoCss.primary, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("طباعة", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        BigButton(onClick = {
                            if (saleCardPair != null && shareActions != null) runCatching { shareActions.sharePdf(saleCardPair.first) }.onFailure { message = "تعذر فتح المشاركة" }
                            else if (export != null) runCatching { documentAction?.invoke("share", "فاتورة بيع", export) }.onFailure { message = "تعذر فتح المشاركة" }
                        }, enabled = (saleCardPair != null && shareActions != null) || (export != null && documentAction != null),
                            variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                            Glyph("share", OyoCss.primary, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة PDF", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    if (saleCardPair != null && waPhone.isNotEmpty()) {
                        val handler = androidx.compose.ui.platform.LocalUriHandler.current
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigButton({
                                if (shareActions != null) runCatching { shareActions.sendWhatsApp(customerPhone, saleCardPair.second, saleCardPair.first) }.onFailure { message = "تعذر فتح واتساب" }
                                else runCatching { handler.openUri("https://wa.me/$waPhone?text=" + oyoUrlEncode(saleCardPair.second)) }.onFailure { message = "تعذر فتح واتساب" }
                            }, variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                                Glyph("share", OyoCss.success, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إشعار واتساب", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            BigButton({
                                if (shareActions != null) runCatching { shareActions.sendSms(customerPhone, saleCardPair.second) }.onFailure { message = "تعذر فتح الرسائل" }
                                else runCatching { handler.openUri("sms:$waPhone?body=" + oyoUrlEncode(saleCardPair.second)) }.onFailure { message = "تعذر فتح الرسائل" }
                            }, variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                                Glyph("doc", OyoCss.primary, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إشعار رسالة", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            message?.let {
                Row(Modifier.fillMaxWidth().clip(OyoRadius.buttonShape).background(OyoDangerSoft).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph("warning", OyoCss.destructive, Modifier.size(16.dp))
                    Text(it, color = OyoCss.destructive, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PosHeader(title: String, icon: String, back: (() -> Unit)?, onMulti: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().background(OyoGradientBrush)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("OYO Business OS", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(icon, Color.White, Modifier.size(24.dp))
                Text(title, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onMulti != null) Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = onMulti),
                    contentAlignment = Alignment.Center) {
                    Glyph("coins", Color.White, Modifier.size(20.dp))
                }
                if (back != null) Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = back),
                    contentAlignment = Alignment.Center) {
                    Glyph("back", Color.White, Modifier.size(20.dp))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(OyoCss.background))
    }
}

@Composable
private fun PosSearch(value: String, onChange: (String) -> Unit, scanner: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.widthIn(min = 48.dp).height(48.dp).oyoCard(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            scanner()
        }
        OyoSearchField(value, onChange, "ابحث عن صنف أو امسح الباركود", Modifier.weight(1f))
    }
}

@Composable
private fun CartBar(count: Int, total: Long?) {
    // Reference cart bar (pos.tsx:39-52): h-12, rounded-2xl, border, bg-card, shadow-card, px-4;
    // "الإجمالي" at text-lg, amount at text-xl in foreground, cart icon size-7 with a 20px badge.
    Row(Modifier.fillMaxWidth().height(48.dp).oyoCard().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الإجمالي", fontWeight = FontWeight.Bold, color = OyoCss.foreground, fontSize = 18.sp)
        Spacer(Modifier.weight(1f))
        Text(total?.let { it.amount() + " ريال" } ?: "—", fontWeight = FontWeight.Bold, color = OyoCss.foreground, fontSize = 20.sp, maxLines = 1)
        Box(contentAlignment = Alignment.TopEnd) {
            Glyph("cart", OyoCss.foreground, Modifier.size(28.dp))
            if (count > 0) Box(Modifier.offset(x = 8.dp, y = (-8).dp).size(20.dp).clip(RoundedCornerShape(50))
                .background(OyoCss.destructive), contentAlignment = Alignment.Center) {
                Text(count.toString(), color = OyoCss.destructiveForeground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun QtyButton(label: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = OyoCss.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun IconText(icon: String, label: String, color: Color, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Glyph(icon, color, Modifier.size(15.dp))
        Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PosTotals(primary: Long?, secondary: Long?, net: Long?, label: String = "إجمالي الأصناف") {
    Panel(Modifier.fillMaxWidth()) {
        PosRow(label, primary)
        if (secondary != null) PosRow("الخصم", secondary)
        if (net != null) {
            HorizontalDivider(color = OyoCss.border)
            PosRow("الصافي", net, strong = true)
        }
    }
}

@Composable
private fun PosRow(label: String, amount: Long?, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (strong) OyoCss.foreground else OyoCss.mutedForeground, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            fontSize = if (strong) 16.sp else 14.sp)
        Text(amount?.rials() ?: "—", color = if (strong) OyoCss.primary else OyoCss.foreground,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (strong) 18.sp else 14.sp, maxLines = 1)
    }
}

@Composable
private fun PosLine(label: String, amount: Long?) {
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            Text(amount?.rials() ?: "—", color = OyoCss.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
        }
    }
}

private fun parseRialMinor(raw: String): Long? {
    val text = raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("").replace('٫', '.')
    val parts = text.split('.')
    if (parts.size !in 1..2 || parts[0].isEmpty() || parts[0].any { it !in '0'..'9' }) return null
    val whole = parts[0].toLongOrNull() ?: return null
    if (whole > Long.MAX_VALUE / 100L) return null
    val fraction = if (parts.size == 1) "" else parts[1]
    if (fraction.length > 2 || fraction.any { it !in '0'..'9' }) return null
    return try { checkedAdd(whole * 100L, fraction.padEnd(2, '0').toLong()) } catch (_: ArithmeticException) { null }
}

@Composable
private fun PosRadio(selected: Boolean) {
    Box(Modifier.size(20.dp).clip(RoundedCornerShape(50))
        .border(1.5.dp, if (selected) OyoCss.primary else OyoCss.border, RoundedCornerShape(50)),
        contentAlignment = Alignment.Center) {
        if (selected) Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(OyoCss.primary))
    }
}

@Composable
private fun RowScope.PosSegment(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.weight(1f).height(38.dp).clip(OyoRadius.pillShape)
        .background(if (selected) OyoCss.card else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) OyoCss.primary else OyoCss.mutedForeground)
    }
}
