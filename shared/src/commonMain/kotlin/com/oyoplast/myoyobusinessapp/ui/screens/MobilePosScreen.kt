package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

private enum class PosStep { CATALOG, CART, PAYMENT, RECEIPT }
private enum class PaymentKind(val title: String) { CASH("مدفوع"), CREDIT("آجل"), PARTIAL("جزئي وآجل") }

/** Mobile flow based on recovered design references 006–010.
 * Real repository data only. Camera scanning, item photos and printing are not implemented here.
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

    fun changeQuantity(product: Product, delta: Int) {
        val index = cart.indexOfFirst { it.productId == product.id }
        val existing = cart.getOrNull(index)
        val qty = (existing?.quantity?.toLong() ?: 0L) + delta
        if (qty <= 0) {
            if (index >= 0) cart.removeAt(index)
            message = null
            return
        }
        if (qty.toDouble() > repository.warehouseQuantity(product.id, "MAIN") || product.sellPrice <= 0L || qty > Long.MAX_VALUE / product.sellPrice) {
            message = "الكمية غير متاحة أو السعر غير صالح."
            return
        }
        val line = InvoiceItem(product.id, product.name, qty.toDouble(), product.sellPrice, product.sellPrice * qty)
        if (index < 0) cart.add(line) else cart[index] = line
        message = null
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

    Column(Modifier.fillMaxSize().background(Color(0xFFF5F7FA))) {
        if (step != PosStep.CATALOG) Surface(color = Bg, contentColor = Ink) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step == PosStep.CART || step == PosStep.PAYMENT) {
                    TextButton(onClick = {
                        message = null
                        step = if (step == PosStep.PAYMENT) PosStep.CART else PosStep.CATALOG
                    }, colors = ButtonDefaults.textButtonColors(contentColor = Blue)) { Text("رجوع") }
                }
                Text(
                    when (step) {
                        PosStep.CATALOG -> "نقطة البيع السريع"
                        PosStep.CART -> "سلة المبيعات"
                        PosStep.PAYMENT -> "العميل وطريقة الدفع"
                        PosStep.RECEIPT -> "فاتورة البيع"
                    },
                    modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )

            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                PosStep.CATALOG -> {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("بحث عن صنف أو باركود") })
                    val categories = repository.products.map { it.category }.filter { it.isNotBlank() }.distinct()
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(category.isEmpty(), { category = "" }, label = { Text("الكل") }) }
                        items(categories) { c -> FilterChip(category == c, { category = c }, label = { Text(c) }) }
                    }
                    val visible = repository.products.filter {
                        (category.isEmpty() || category == it.category) &&
                            (it.name.contains(query, ignoreCase = true) || it.barcode.contains(query))
                    }
                    if (visible.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(if (repository.products.isEmpty()) "أضف أصنافاً من قسم المخزون." else "لا توجد نتائج.")
                        }
                    } else {
                        LazyVerticalGrid(columns = GridCells.Adaptive(152.dp), modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(visible, key = { it.id }) { product ->
                                Card(colors = CardDefaults.cardColors(containerColor = Color.White),
                                    shape = Shape) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                            Tile("box",dim=32)
                                            Text(product.name, fontWeight = FontWeight.Bold, maxLines = 2)
                                        }
                                        Text(product.sellPrice.rials(), color = OyoPrimary, fontWeight = FontWeight.Bold)
                                        Text("المتاح: ${repository.warehouseQuantity(product.id, "MAIN")}", style = MaterialTheme.typography.bodySmall)
                                        Button(onClick = { changeQuantity(product, 1) },
                                            enabled = repository.warehouseQuantity(product.id, "MAIN") >= 1.0, modifier = Modifier.fillMaxWidth(),
                                            contentPadding = PaddingValues(4.dp)) { Text("إضافة إلى السلة") }
                                    }
                                }
                            }
                        }
                    }
                    PosAmount("إجمالي السلة (${cart.size})", subtotal)
                    Button(onClick = { message = null; step = PosStep.CART }, enabled = cart.isNotEmpty() && subtotal != null,
                        modifier = Modifier.fillMaxWidth()) { Text("متابعة البيع") }
                }
                PosStep.CART -> {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(cart.toList(), key = { it.productId }) { item ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(item.productName, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                        Text(item.total.rials(), fontWeight = FontWeight.Bold)
                                    }
                                    val product = repository.products.find { it.id == item.productId }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { product?.let { changeQuantity(it, -1) } }) { Text("−") }
                                        Text(item.quantity.toLong().toString())
                                        TextButton(onClick = { product?.let { changeQuantity(it, 1) } }) { Text("+") }
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = { cart.remove(item) }) { Text("حذف") }
                                    }
                                }
                            }
                        }
                    }
                    PosAmount("إجمالي الأصناف", subtotal)
                    OutlinedTextField(discountText, { discountText = it }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("الخصم (ريال)") }, isError = discount == null || due == null)
                    PosAmount("الصافي", due)
                    Button(onClick = { message = null; step = PosStep.PAYMENT },
                        enabled = cart.isNotEmpty() && due != null && due > 0L,
                        modifier = Modifier.fillMaxWidth()) { Text("متابعة للدفع") }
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
                            Text("طريقة الدفع", fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                PaymentKind.entries.forEach { kind ->
                                    FilterChip(payment == kind, { payment = kind; message = null }, label = { Text(kind.title) })
                                }
                            }
                        }
                        if (payment != PaymentKind.CREDIT) item {
                            Text("حساب الاستلام")
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FundsAccount.entries.forEach { option ->
                                    FilterChip(funds == option, { funds = option }, label = { Text(when (option) {
                                        FundsAccount.CASH -> "الصندوق"
                                        FundsAccount.WALLET -> "المحفظة"
                                        FundsAccount.BANK -> "البنك"
                                    }) })
                                }
                            }
                        }
                        if (payment != PaymentKind.CASH) {
                            item { Text("اختر العميل", fontWeight = FontWeight.Bold) }
                            if (customers.isEmpty()) item { Text("لا توجد حسابات عملاء. أضف عميلاً أولاً.") }
                            items(customers, key = { it.id }) { customer ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(customerId == customer.id, { customerId = customer.id })
                                    Text(customer.name)
                                }
                            }
                        }
                        if (payment == PaymentKind.PARTIAL) item {
                            OutlinedTextField(paidText, { paidText = it }, Modifier.fillMaxWidth(),
                                label = { Text("المدفوع (ريال)") }, singleLine = true)
                        }
                        item { PosAmount("صافي الفاتورة", amount) }
                        item { PosAmount("المدفوع", paid) }
                        item { PosAmount("المتبقي", if (validPaid) amount - paid else null) }
                    }
                    Button(onClick = {
                        if (amount != null && paid != null && discount != null) {
                            val contact = if (needsCustomer) selectedCustomer else null
                            if (repository.processSale(contact?.id, contact?.name, cart.toList(), paid, discount, funds)) {
                                receipt = repository.invoices.lastOrNull()
                                message = null
                                step = PosStep.RECEIPT
                            } else message = "لم تُحفظ الفاتورة. راجع الكمية والأرصدة أو أعد فتح التطبيق."
                        }
                    }, enabled = validPaid && (!needsCustomer || selectedCustomer != null),
                        modifier = Modifier.fillMaxWidth()) { Text("تأكيد البيع") }
                }
                PosStep.RECEIPT -> {
                    val invoice = receipt
                    if (invoice != null) {
                        Text("تم حفظ الفاتورة", color = OyoPrimary, fontWeight = FontWeight.Bold)
                        Text("رقم الفاتورة: ${invoice.id}")
                        Text(invoice.contactName ?: "عميل نقدي")
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(invoice.items) { item ->
                                PosAmount("${item.productName} × ${item.quantity}", item.total)
                            }
                        }
                        PosAmount("الخصم", invoice.discount)
                        PosAmount("الإجمالي", invoice.totalAmount)
                        PosAmount("المدفوع", invoice.paidAmount)
                        PosAmount("المتبقي", invoice.totalAmount - invoice.paidAmount)
                    } else {
                        Text("تم ترحيل العملية. راجع سجل الفواتير.")
                        Spacer(Modifier.weight(1f))
                    }
                    Button(onClick = { reset() }, modifier = Modifier.fillMaxWidth()) { Text("بيع جديد") }
                }
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun PosAmount(label: String, amount: Long?) {
    Surface(shape = RoundedCornerShape(8.dp), color = Color.White) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Text(amount?.rials() ?: "—", color = OyoPrimary, fontWeight = FontWeight.Bold)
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
