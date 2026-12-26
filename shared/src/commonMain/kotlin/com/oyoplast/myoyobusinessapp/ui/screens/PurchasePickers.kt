@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextAlign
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

/** (ج) نافذة الصنف — OYO-LOOK-04: رأس (i · الاسم · ✖)، الكمية مع تاريخ الانتهاء، السعر، أو الإجمالي + الحاسبة،
 *  الوحدة (كرتون/شدة/…)، «تفاصيل أخرى»، وأزرار: إضافة · إلغاء · +إغلاق — كما في المرجع. */
@Composable
internal fun QuantitySheet(
    name: String, initialQty: String, initialPrice: String, confirmLabel: String,
    units: List<String> = emptyList(),
    onConfirm: (qty: Double, price: Long, total: Long) -> Unit, onClose: () -> Unit
) {
    fun totalOf(q: String, p: String): Long =
        kotlin.math.round((q.toDoubleOrNull() ?: 0.0) * (parsePersonalMoney(p) ?: 0L)).toLong()
    var qty by remember { mutableStateOf(initialQty) }
    var price by remember { mutableStateOf(initialPrice) }
    var totalText by remember { mutableStateOf(minorText(totalOf(initialQty, initialPrice))) }
    var unit by remember { mutableStateOf(units.firstOrNull() ?: "") }
    var unitOpen by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf("") }
    var calc by remember { mutableStateOf(false) }
    val qtyValue = qty.trim().toDoubleOrNull() ?: 0.0
    val priceMinor = parsePersonalMoney(price) ?: 0L
    val valid = qtyValue > 0.0 && priceMinor > 0L
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(6.dp)).background(Color.White)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Blue), contentAlignment = Alignment.Center) {
                    Text("i", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(name, Modifier.weight(1f).padding(horizontal = 8.dp), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Start)
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFF8A8A8A)).clickable { onClose() }, contentAlignment = Alignment.Center) {
                    Glyph("close", Color.White, Modifier.size(14.dp))
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp), color = Line)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.width(98.dp)) {
                    Text("الكمية", color = Ink, fontSize = 15.sp)
                    Text("تاريخ الانتهاء 000+", color = Color(0xFF2B6CB0), fontSize = 11.sp, maxLines = 1)
                }
                PinkField(qty, Modifier.weight(1f), big = true) { text ->
                    qty = text.filter { ch -> ch.isDigit() || ch == '.' }
                    totalText = minorText(totalOf(qty, price))
                }
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.width(98.dp)) {
                    Text("السعر", color = Ink, fontSize = 15.sp)
                    Text("000+", color = Color(0xFF2B6CB0), fontSize = 11.sp)
                }
                PinkField(price, Modifier.weight(1f), pink = true) { text ->
                    price = text.filter { ch -> ch.isDigit() }
                    totalText = minorText(totalOf(qty, price))
                }
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.width(98.dp).clickable { calc = true }) {
                    Text("أو الإجمالي", color = Ink, fontSize = 15.sp)
                    Text("الحاسبة", color = Blue, fontSize = 11.sp)
                }
                PinkField(totalText, Modifier.weight(1f)) { text ->
                    totalText = text.filter { ch -> ch.isDigit() }
                    val wanted = parsePersonalMoney(totalText) ?: 0L
                    if (qtyValue > 0.0) price = (wanted / qtyValue / 100.0).toLong().toString()
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Box {
                    Text((unit.ifBlank { "الوحدة" }) + " ▾", Modifier.clickable(enabled = units.size > 1) { unitOpen = true }.padding(vertical = 6.dp, horizontal = 2.dp), color = Ink, fontSize = 15.sp, maxLines = 1)
                    DropdownMenu(expanded = unitOpen, onDismissRequest = { unitOpen = false }) {
                        units.forEach { option ->
                            DropdownMenuItem(text = { Text(option, color = Ink, fontSize = 15.sp) }, onClick = { unit = option; unitOpen = false })
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).border(1.dp, Line, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
                    if (details.isEmpty()) Text("تفاصيل أخرى", color = Muted, fontSize = 13.sp)
                    BasicTextField(value = details, onValueChange = { details = it }, singleLine = true, textStyle = TextStyle(color = Ink, fontSize = 14.sp), modifier = Modifier.fillMaxWidth())
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("+ " + confirmLabel, Modifier.clickable(enabled = valid) { onConfirm(qtyValue, priceMinor, totalOf(qty, price)) }.padding(8.dp),
                    color = if (valid) Ink else Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("إلغاء", Modifier.clickable { onClose() }.padding(8.dp), color = Ink, fontSize = 15.sp)
                Text("+ إغلاق", Modifier.clickable { onClose() }.padding(8.dp), color = Ink, fontSize = 15.sp)
            }
        }
    }
    if (calc) {
        CalcDialog(initial = totalText) { result ->
            totalText = result.filter { ch -> ch.isDigit() }
            val wanted = parsePersonalMoney(totalText) ?: 0L
            if (qtyValue > 0.0) price = (wanted / qtyValue / 100.0).toLong().toString()
            calc = false
        }
    }
}

/** حقل بخط سفلي وردي كبير — كما في نافذة الصنف. */
@Composable
private fun PinkField(value: String, modifier: Modifier = Modifier, big: Boolean = false, pink: Boolean = false, onValue: (String) -> Unit) {
    BasicTextField(
        value = value, onValueChange = onValue, singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = if (big) 22.sp else 20.sp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.padding(vertical = 2.dp),
        decorationBox = { inner ->
            Column {
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) { inner() }
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(if (pink) Color(0xFFD45783) else Color(0xFFC9C9C9)))
            }
        }
    )
}

/** الحاسبة المنبثقة — نفس شبكة المرجع (7 8 9 ÷ … OK =). */
@Composable
private fun CalcDialog(initial: String, onResult: (String) -> Unit) {
    var display by remember { mutableStateOf(initial.filter { ch -> ch.isDigit() || ch == '.' }) }
    var acc by remember { mutableStateOf(0.0) }
    var op by remember { mutableStateOf("") }
    var fresh by remember { mutableStateOf(true) }
    fun show(v: Double) { display = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString() }
    fun current(): Double = display.toDoubleOrNull() ?: 0.0
    fun apply(): Double = when (op) { "×" -> acc * current(); "÷" -> if (current() != 0.0) acc / current() else 0.0; "+" -> acc + current(); "-" -> acc - current(); else -> current() }
    fun push(ch: String) {
        display = if (fresh || display == "0") ch else if (display.length < 12) display + ch else display
        fresh = false
    }
    fun setOp(next: String) {
        acc = if (op.isBlank()) current() else apply()
        op = next; fresh = true; show(acc)
    }
    fun equals() { val v = if (op.isBlank()) current() else apply(); acc = v; op = ""; show(v); fresh = true }
    val rows = listOf(listOf("7", "8", "9", "÷"), listOf("4", "5", "6", "×"), listOf("1", "2", "3", "-"), listOf(".", "0", "C", "+"), listOf("OK", "="))
    Box(Modifier.fillMaxSize().background(Color(0xAA000000)).clickable { onResult(display) }, contentAlignment = Alignment.Center) {
        Column(Modifier.width(270.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}.padding(10.dp)) {
            Text(display.ifBlank { "0" }, Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        Box(
                            Modifier.weight(1f).height(46.dp).padding(2.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF2F2F2))
                                .clickable {
                                    when (key) {
                                        "C" -> { display = "0"; acc = 0.0; op = ""; fresh = true }
                                        "=" -> equals()
                                        "OK" -> onResult(display)
                                        "+", "-", "×", "÷" -> setOp(key)
                                        else -> push(key)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(key, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (row.size < 4) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** نافذة «الخصم التجاري»: نسبة/مبلغ · الضريبة % · رسوم أخرى · المبلغ المدفوع — كما في المرجع. */
@Composable
internal fun CommercialDiscountSheet(
    subtotalMinor: Long, discountMinor: Long, paidText: String, taxText: String, otherText: String,
    discountEnabled: Boolean, paidEnabled: Boolean,
    onConfirm: (discountMinor: Long, paidText: String) -> Unit, onClose: () -> Unit
) {
    var percentMode by remember { mutableStateOf(false) }
    var discountText by remember { mutableStateOf(if (discountMinor > 0L) minorText(discountMinor) else "0") }
    var paid by remember { mutableStateOf(paidText) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(4.dp)).background(Color.White)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الخصم التجاري", Modifier.weight(1f), color = Ink, fontSize = 15.sp, maxLines = 1)
                Row(Modifier.clickable(enabled = discountEnabled) { percentMode = true }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, if (percentMode) Color(0xFFE8467C) else Muted, CircleShape), contentAlignment = Alignment.Center) {
                        if (percentMode) Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE8467C)))
                    }
                    Text(" نسبة", color = Ink, fontSize = 12.sp)
                }
                Spacer(Modifier.width(6.dp))
                Row(Modifier.clickable(enabled = discountEnabled) { percentMode = false }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, if (!percentMode) Color(0xFFE8467C) else Muted, CircleShape), contentAlignment = Alignment.Center) {
                        if (!percentMode) Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE8467C)))
                    }
                    Text(" مبلغ", color = Ink, fontSize = 12.sp)
                }
                Box(Modifier.width(96.dp).border(1.dp, Line, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    BasicTextField(
                        value = discountText, onValueChange = { if (discountEnabled) discountText = it.filter { ch -> ch.isDigit() || ch == '.' } }, singleLine = true,
                        enabled = discountEnabled, textStyle = TextStyle(color = if (discountEnabled) Ink else Muted, fontSize = 15.sp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp), color = Line)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("الضريبة %", Modifier.weight(1f), color = Ink, fontSize = 15.sp)
                Text(taxText, Modifier.width(110.dp), color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            HorizontalDivider(Modifier.padding(top = 6.dp), color = Line)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("رسوم أخرى", color = Ink, fontSize = 15.sp); Text("أجور نقل", color = Muted, fontSize = 11.sp) }
                Text(otherText, Modifier.width(110.dp), color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            HorizontalDivider(Modifier.padding(top = 6.dp), color = Line)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("المبلغ المدفوع", Modifier.weight(1f), color = Ink, fontSize = 15.sp)
                Box(Modifier.width(96.dp).border(1.dp, Line, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    BasicTextField(
                        value = paid, onValueChange = { if (paidEnabled) paid = it.filter { ch -> ch.isDigit() || ch == '.' } }, singleLine = true,
                        enabled = paidEnabled, textStyle = TextStyle(color = if (paidEnabled) Ink else Muted, fontSize = 15.sp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("موافق", Modifier.clickable {
                    val minor = if (percentMode) {
                        val pct = discountText.toDoubleOrNull() ?: 0.0
                        kotlin.math.round(subtotalMinor * pct / 100.0).toLong()
                    } else parsePersonalMoney(discountText) ?: 0L
                    onConfirm(if (discountEnabled) minor else discountMinor, paid)
                }.padding(8.dp), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("إلغاء", Modifier.clickable { onClose() }.padding(8.dp), color = Ink, fontSize = 15.sp)
            }
        }
    }
}
