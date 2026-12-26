@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Product
import kotlin.time.Clock

// OYO-PUR-03: approved designs (أ) supplier picker, (ب) item picker, (ج) quantity sheet.
private val Ink = Color(0xFF1F2937)
private val Muted = Color(0xFF6B7280)
private val Line = Color(0xFFE5E7EB)
private val Blue = Color(0xFF1677FF)

private fun minorText(minor: Long): String = minor.rials().substringBefore(" ")

@Composable
private fun Sheet(title: String, onClose: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Color.White)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink)
                TextButton(onClick = onClose) { Text("إغلاق") }
            }
            body()
        }
    }
}

@Composable
private fun SheetField(value: String, label: String, modifier: Modifier = Modifier, number: Boolean = false, onValue: (String) -> Unit) {
    BasicTextField(
        value = value, onValueChange = onValue, singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 15.sp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        decorationBox = { inner ->
            Column {
                Text(label, fontSize = 11.sp, color = Muted)
                Box(Modifier.padding(top = 6.dp)) { inner() }
                HorizontalDivider(Modifier.padding(top = 6.dp), color = Line)
            }
        }
    )
}

/** (أ) منتقي المورد: بحث + قائمة + «مورد جديد» داخل الورقة. */
@Composable
internal fun SupplierPickerSheet(repository: BusinessRepository, onPick: (Contact) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("") }
    val suppliers = repository.contacts.filter { it.type == Contact.ContactType.SUPPLIER }
        .filter { query.isBlank() || it.name.contains(query) || it.phone.contains(query) }
    Sheet("المورد", onClose) {
        SheetField(query, "بحث بالاسم أو الهاتف") { query = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { adding = !adding }) { Text(if (adding) "إلغاء" else "مورد جديد") }
        }
        if (adding) {
            SheetField(name, "الاسم") { name = it }
            SheetField(phone, "الهاتف", number = true) { phone = it.filter { ch -> ch.isDigit() } }
            SheetField(opening, "رصيد افتتاحي", number = true) { opening = it.filter { ch -> ch.isDigit() } }
            Box(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (name.isBlank()) Line else Blue)
                    .clickable(enabled = name.isNotBlank()) {
                        val id = "C-" + Clock.System.now().toEpochMilliseconds()
                        val fresh = Contact(id, name.trim(), phone, Contact.ContactType.SUPPLIER, parsePersonalMoney(opening) ?: 0L)
                        if (repository.addContact(fresh)) onPick(fresh)
                    }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("إضافة واختيار", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            items(suppliers, key = { it.id }) { supplier ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(supplier) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(supplier.name, color = Ink, fontSize = 15.sp)
                        if (supplier.phone.isNotBlank()) Text(supplier.phone, color = Muted, fontSize = 12.sp)
                    }
                    Text(minorText(supplier.balance), color = Muted, fontSize = 13.sp)
                }
                HorizontalDivider(color = Line)
            }
        }
    }
}

/** OYO-SALE-01: the customer picker of the sale invoice — same sheet as the supplier picker. */
@Composable
internal fun CustomerPickerSheet(repository: BusinessRepository, onPick: (Contact) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("") }
    val customers = repository.contacts.filter { it.type == Contact.ContactType.CUSTOMER }
        .filter { query.isBlank() || it.name.contains(query) || it.phone.contains(query) }
    Sheet("العميل", onClose) {
        SheetField(query, "بحث بالاسم أو الهاتف") { query = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { adding = !adding }) { Text(if (adding) "إلغاء" else "عميل جديد") }
        }
        if (adding) {
            SheetField(name, "الاسم") { name = it }
            SheetField(phone, "الهاتف", number = true) { phone = it.filter { ch -> ch.isDigit() } }
            SheetField(opening, "رصيد افتتاحي", number = true) { opening = it.filter { ch -> ch.isDigit() } }
            Box(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (name.isBlank()) Line else Blue)
                    .clickable(enabled = name.isNotBlank()) {
                        val id = "C-" + Clock.System.now().toEpochMilliseconds()
                        val fresh = Contact(id, name.trim(), phone, Contact.ContactType.CUSTOMER, parsePersonalMoney(opening) ?: 0L)
                        if (repository.addContact(fresh)) onPick(fresh)
                    }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("إضافة واختيار", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            items(customers, key = { it.id }) { customer ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(customer) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(customer.name, color = Ink, fontSize = 15.sp)
                        if (customer.phone.isNotBlank()) Text(customer.phone, color = Muted, fontSize = 12.sp)
                    }
                    Text(minorText(customer.balance), color = Muted, fontSize = 13.sp)
                }
                HorizontalDivider(color = Line)
            }
        }
    }
}

/** (ب) منتقي الصنف: بحث + قائمة (المتاح وآخر سعر شراء) + «صنف جديد». */
@Composable
internal fun ItemPickerSheet(repository: BusinessRepository, initialQuery: String, onPick: (Product) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf(initialQuery) }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("قطعة") }
    var buy by remember { mutableStateOf("") }
    var sell by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    val products = repository.products.filter { query.isBlank() || it.name.contains(query) || it.barcode == query }
    Sheet("الصنف", onClose) {
        SheetField(query, "ابحث بالاسم أو امسح الباركود") { query = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { adding = !adding }) { Text(if (adding) "إلغاء" else "صنف جديد") }
        }
        if (adding) {
            SheetField(name, "الاسم") { name = it }
            SheetField(unit, "الوحدة") { unit = it }
            SheetField(buy, "سعر الشراء", number = true) { buy = it.filter { ch -> ch.isDigit() } }
            SheetField(sell, "سعر البيع", number = true) { sell = it.filter { ch -> ch.isDigit() } }
            SheetField(barcode, "الباركود (اختياري)", number = true) { barcode = it.filter { ch -> ch.isDigit() } }
            Box(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (name.isBlank()) Line else Blue)
                    .clickable(enabled = name.isNotBlank()) {
                        val product = Product("P-" + Clock.System.now().toEpochMilliseconds(), name.trim(), barcode,
                            parsePersonalMoney(buy) ?: 0L, parsePersonalMoney(sell) ?: 0L, 0.0, "", unit)
                        if (repository.addProduct(product)) onPick(product)
                    }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("إضافة واختيار", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            items(products, key = { it.id }) { product ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(product) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(product.name, color = Ink, fontSize = 15.sp)
                        Text("المتاح " + product.stockQuantity.toString().substringBefore(".") + " · " + product.unit, color = Muted, fontSize = 12.sp)
                    }
                    Text(minorText(product.buyPrice), color = Muted, fontSize = 13.sp)
                }
                HorizontalDivider(color = Line)
            }
        }
    }
}

/** (ج) نافذة الكمية مع السعر أو الإجمالي — بلا حقل تاريخ انتهاء (لا تدعمه دالة الحفظ). */
@Composable
internal fun QuantitySheet(
    name: String, initialQty: String, initialPrice: String, confirmLabel: String,
    onConfirm: (qty: Double, price: Long, total: Long) -> Unit, onClose: () -> Unit
) {
    fun totalOf(q: String, p: String): Long =
        kotlin.math.round((q.toDoubleOrNull() ?: 0.0) * (parsePersonalMoney(p) ?: 0L)).toLong()
    var qty by remember { mutableStateOf(initialQty) }
    var price by remember { mutableStateOf(initialPrice) }
    var totalText by remember { mutableStateOf(minorText(totalOf(initialQty, initialPrice))) }
    val qtyValue = qty.trim().toDoubleOrNull() ?: 0.0
    val priceMinor = parsePersonalMoney(price) ?: 0L
    val valid = qtyValue > 0.0 && priceMinor > 0L
    Sheet(name, onClose) {
        SheetField(qty, "الكمية", number = true) { text ->
            qty = text.filter { ch -> ch.isDigit() || ch == '.' }
            totalText = minorText(totalOf(qty, price))
        }
        SheetField(price, "السعر", number = true) { text ->
            price = text.filter { ch -> ch.isDigit() }
            totalText = minorText(totalOf(qty, price))
        }
        SheetField(totalText, "أو الإجمالي", number = true) { text ->
            totalText = text.filter { ch -> ch.isDigit() }
            val wanted = parsePersonalMoney(totalText) ?: 0L
            if (qtyValue > 0.0) price = (wanted / qtyValue / 100.0).toLong().toString()
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).border(1.dp, Line, RoundedCornerShape(12.dp))
                    .clickable(onClick = onClose).padding(vertical = 10.dp), contentAlignment = Alignment.Center
            ) { Text("إلغاء", color = Ink) }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (valid) Blue else Line)
                    .clickable(enabled = valid) { onConfirm(qtyValue, priceMinor, totalOf(qty, price)) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text(confirmLabel, color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}
