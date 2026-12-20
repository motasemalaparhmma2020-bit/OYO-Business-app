package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.ui.theme.*

private enum class PosStep { CATALOG, CART, PAYMENT, RECEIPT }
private enum class PaymentKind(val title: String) { CASH("مدفوع"), CREDIT("آجل"), PARTIAL("جزئي وآجل") }

/**
 * Mobile selling flow. Real repository data only: prices, stock, customers
 * and posting come from the business engines. Camera scanning, item photos
 * and printing are not implemented here.
 */
@Composable
internal fun MobilePosScreen(repository: BusinessRepository, onCart: (Boolean) -> Unit = {}) {
    var step by remember { mutableStateOf(PosStep.CATALOG) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    val cart = remember { mutableStateListOf<InvoiceItem>() }
    val hasItems = cart.isNotEmpty()
    SideEffect { onCart(hasItems) }
    var discountText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf(PaymentKind.CASH) }
    var funds by remember { mutableStateOf(FundsAccount.CASH) }
    var customerId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var receipt by remember { mutableStateOf<Invoice?>(null) }
    val subtotal = try { cart.fold(0L) { sum, item -> checkedAdd(sum, item.total) } } catch (_: ArithmeticException) { null }
    val discount = parseRialMinor(discountText)
    val due = if (subtotal != null && discount != null && discount in 0L..subtotal) subtotal - discount else null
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

    fun reset() {
        cart.clear()
        discountText = "0"
        paidText = ""
        customerId = null
        payment = PaymentKind.CASH
        funds = FundsAccount.CASH
        receipt = null
        message = null
        step = PosStep.CATALOG
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        PosHeader(
            when (step) {
                PosStep.CATALOG -> "نقطة البيع السريع (POS)"
                PosStep.CART -> "سلة المبيعات"
                PosStep.PAYMENT -> "العميل وطريقة الدفع"
                PosStep.RECEIPT -> "فاتورة البيع"
            },
            when (step) {
                PosStep.CATALOG -> "cart"; PosStep.CART -> "cart"; PosStep.PAYMENT -> "hand"; PosStep.RECEIPT -> "receipt"
            },
            back = when (step) {
                PosStep.CART, PosStep.PAYMENT -> ({
                    message = null
                    step = if (step == PosStep.PAYMENT) PosStep.CART else PosStep.CATALOG
                })
                else -> null
            }
        )
        Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                PosStep.CATALOG -> {
                    PosSearch(query, { query = it }) {
                        message = "مسح الكاميرا غير متاح في هذه الشاشة. اكتب الباركود في مربع البحث."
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
                                "جرّب اسمًا آخر أو امسح الباركود", "box")
                        }
                    } else {
                        // Reference grid is a fixed three columns, gap-2 (pos.tsx:88).
                        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(visible, key = { it.id }) { product ->
                                val available = repository.warehouseQuantity(product.id, "MAIN")
                                // Reference card (pos.tsx:88-105): rounded-2xl, p-2, centered content,
                                // name 14px bold truncate, unit 12px muted truncate, then a row with a
                                // 24px primary "+" square and the price at 14px.
                                Column(Modifier.oyoCard().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(OyoRadius.lg)).background(OyoCss.primarySoft),
                                        contentAlignment = Alignment.Center) {
                                        Glyph("box", OyoCss.primary, Modifier.size(22.dp))
                                    }
                                    Text(product.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OyoCss.foreground,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth())
                                    Text(
                                        if (product.cartonUnit.isNotBlank()) "المتاح $available · ${product.cartonUnit}"
                                        else "المتاح $available",
                                        fontSize = 12.sp, color = if (available >= 1.0) OyoCss.mutedForeground else OyoCss.destructive,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth())
                                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(24.dp).clip(RoundedCornerShape(8.dp))
                                            .background(if (available >= 1.0) OyoCss.primary else OyoCss.muted)
                                            .clickable(enabled = available >= 1.0, role = Role.Button) { changeQuantity(product, 1, product.sellPrice) },
                                            contentAlignment = Alignment.Center) {
                                            Glyph("plus", if (available >= 1.0) Color.White else OyoCss.mutedForeground, Modifier.size(15.dp))
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Text(product.sellPrice.rials(), color = OyoCss.foreground, fontWeight = FontWeight.Bold,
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
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(cart.toList(), key = { "${it.productId}:${it.unitPrice}" }) { item ->
                            val product = repository.products.find { it.id == item.productId }
                            // Reference cart line (cart.tsx:61-79): Panel p-2.5, 56px rounded-xl image,
                            // name text-base bold / unit text-xs / "qty × price ريال", then a column
                            // holding the qty stepper and the line total, and a bare destructive trash.
                            Panel(Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                        .background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                                        Glyph("box", OyoCss.primary, Modifier.size(30.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(item.productName, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                            color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(product?.cartonUnit?.takeIf { it.isNotBlank() } ?: "حبة",
                                            fontSize = 12.sp, color = OyoCss.mutedForeground,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${item.quantity} × ${item.unitPrice.rials()} ريال",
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
                    OutlinedTextField(discountText, { discountText = it }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("الخصم (ريال)") }, shape = OyoRadius.buttonShape,
                        isError = discount == null || due == null)
                    PosTotals(subtotal, discount, due)
                    BigButton(onClick = { message = null; step = PosStep.PAYMENT },
                        enabled = cart.isNotEmpty() && due != null && due > 0L) {
                        Text("متابعة", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                PosStep.PAYMENT -> {
                    val amount = due
                    val paid = when (payment) {
                        PaymentKind.CASH -> amount
                        PaymentKind.CREDIT -> 0L
                        PaymentKind.PARTIAL -> parseRialMinor(paidText)
                    }
                    val validPaid = amount != null && amount > 0L && paid != null && paid in 0L..amount &&
                        (payment != PaymentKind.PARTIAL || (paid > 0L && paid < amount))
                    val needsCustomer = amount != null && paid != null && paid < amount
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                Text("طريقة الدفع", fontWeight = FontWeight.Bold, color = Ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PaymentKind.entries.forEach { kind ->
                                        OyoChip(kind.title, payment == kind) { payment = kind; message = null }
                                    }
                                }
                            }
                        }
                        if (payment != PaymentKind.CREDIT) item {
                            Panel(Modifier.fillMaxWidth()) {
                                Text("حساب الاستلام", fontWeight = FontWeight.Bold, color = Ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FundsAccount.entries.forEach { option ->
                                        OyoChip(when (option) {
                                            FundsAccount.CASH -> "الصندوق"
                                            FundsAccount.WALLET -> "المحفظة"
                                            FundsAccount.BANK -> "البنك"
                                        }, funds == option) { funds = option }
                                    }
                                }
                            }
                        }
                        if (payment != PaymentKind.CASH) {
                            item {
                                Panel(Modifier.fillMaxWidth()) {
                                    Text("اختر العميل", fontWeight = FontWeight.Bold, color = Ink)
                                    if (customers.isEmpty()) Text("لا توجد حسابات عملاء. أضف عميلاً أولاً.", color = Muted)
                                    customers.forEach { customer ->
                                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { customerId = customer.id },
                                            verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(customerId == customer.id, { customerId = customer.id })
                                            Text(customer.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f))
                                            Text(customer.balance.rials(), fontSize = 12.sp, color = Muted, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                        if (payment == PaymentKind.PARTIAL) item {
                            OutlinedTextField(paidText, { paidText = it }, Modifier.fillMaxWidth(),
                                label = { Text("المدفوع (ريال)") }, singleLine = true, shape = OyoRadius.buttonShape)
                        }
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                PosRow("صافي الفاتورة", amount, strong = true)
                                PosRow("المدفوع", paid)
                                PosRow("المتبقي", if (validPaid) amount!! - paid!! else null)
                            }
                        }
                    }
                    BigButton(onClick = {
                        if (amount != null && paid != null && discount != null) {
                            val contact = if (needsCustomer) selectedCustomer else null
                            val posting = postingItems()
                            if (posting == null) {
                                message = "تعذر دمج أسعار الصنف بدقة محاسبية. افصل البيع في فاتورتين."
                            } else if (repository.processSale(contact?.id, contact?.name, posting, paid, discount, funds)) {
                                receipt = repository.invoices.lastOrNull()
                                message = null
                                step = PosStep.RECEIPT
                            } else message = "لم تُحفظ الفاتورة. راجع الكمية والأرصدة أو أعد فتح التطبيق."
                        }
                    }, enabled = validPaid && (!needsCustomer || selectedCustomer != null)) {
                        Text("تأكيد البيع", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                PosStep.RECEIPT -> {
                    val invoice = receipt
                    if (invoice != null) {
                        Column(Modifier.fillMaxWidth()
                            .shadow(OyoElevation.fab, OyoRadius.heroShape, clip = false, spotColor = OyoPrimary)
                            .background(OyoGradientBrush, OyoRadius.heroShape).clip(OyoRadius.heroShape)
                            .padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center) {
                                Glyph("check", Color.White, Modifier.size(28.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("تم حفظ الفاتورة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("رقم الفاتورة: ${invoice.id}", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 1)
                            Text(invoice.contactName ?: "عميل نقدي", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(invoice.items) { item ->
                                PosLine("${item.productName} × ${item.quantity}", item.total)
                            }
                        }
                        Panel(Modifier.fillMaxWidth()) {
                            PosRow("الإجمالي قبل الخصم", runCatching { checkedAdd(invoice.totalAmount, invoice.discount) }.getOrNull())
                            PosRow("الخصم", invoice.discount)
                            HorizontalDivider(color = Border)
                            PosRow("الصافي", invoice.totalAmount, strong = true)
                            PosRow("المدفوع", invoice.paidAmount)
                            PosRow("المتبقي", invoice.totalAmount - invoice.paidAmount)
                        }
                    } else {
                        EmptyState("تم ترحيل العملية", "راجع سجل الفواتير", "receipt")
                        Spacer(Modifier.weight(1f))
                    }
                    BigButton(onClick = { reset() }) { Text("بيع جديد", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
            message?.let {
                Row(Modifier.fillMaxWidth().clip(OyoRadius.buttonShape).background(OyoDangerSoft).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph("warning", Red, Modifier.size(16.dp))
                    Text(it, color = Red, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PosHeader(title: String, icon: String, back: (() -> Unit)?) {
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
                if (back != null) Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = back),
                    contentAlignment = Alignment.Center) {
                    Glyph("back", Color.White, Modifier.size(20.dp))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Bg))
    }
}

@Composable
private fun PosSearch(value: String, onChange: (String) -> Unit, onScan: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(48.dp).oyoCard(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(4.dp).size(36.dp).clip(RoundedCornerShape(12.dp)).background(Blue), contentAlignment = Alignment.Center) {
                Glyph("search", Color.White, Modifier.size(20.dp))
            }
            androidx.compose.foundation.text.BasicTextField(value, onChange,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp), singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Ink),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text("ابحث عن صنف أو امسح الباركود", fontSize = 13.sp, color = Muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                })
        }
        Box(Modifier.size(48.dp).oyoCard().clickable(role = Role.Button, onClick = onScan), contentAlignment = Alignment.Center) {
            Glyph("scan", Blue, Modifier.size(24.dp))
        }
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
        Text(total?.rials() ?: "—", fontWeight = FontWeight.Bold, color = OyoCss.foreground, fontSize = 20.sp, maxLines = 1)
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
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Pale)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Blue, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
            HorizontalDivider(color = Border)
            PosRow("الصافي", net, strong = true)
        }
    }
}

@Composable
private fun PosRow(label: String, amount: Long?, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (strong) Ink else Muted, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            fontSize = if (strong) 16.sp else 14.sp)
        Text(amount?.rials() ?: "—", color = if (strong) Blue else Ink,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (strong) 18.sp else 14.sp, maxLines = 1)
    }
}

@Composable
private fun PosLine(label: String, amount: Long?) {
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            Text(amount?.rials() ?: "—", color = Blue, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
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
