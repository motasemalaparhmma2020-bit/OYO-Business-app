package com.oyoplast.myoyobusinessapp.ui.screens

// واجهة عرض فقط: لا حسابات ولا قيود هنا.
// المبالغ تصل جاهزة من نفس الدالة التي تقيّد الفاتورة.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Blue = Color(0xFF1677FF)
private val BlueDark = Color(0xFF0A58D8)
private val Ink = Color(0xFF1F2937)
private val Muted = Color(0xFF6B7280)
private val Line = Color(0xFFE5E7EB)
private val Page = Color(0xFFF6F8FB)

data class PurchaseLine(val id: String, val name: String, val qty: String, val price: String, val total: String)

data class PurchaseUi(
    val credit: Boolean, val isReturn: Boolean,
    val warehouse: String, val currency: String, val rate: String?,
    val supplier: String, val date: String, val number: String, val notes: String,
    val itemQuery: String, val lines: List<PurchaseLine>,
    val discount: String, val tax: String, val otherCosts: String, val paid: String,
    val net: String, val remaining: String,
    val canSave: Boolean, val error: String?
)

enum class PurchaseAction {
    Back, Save, Print, Pdf, Search, Delete, Share, Sms, WhatsApp, Thermal,
    PickWarehouse, PickCurrency, PickSupplier, PickDate, PickImage, AddItem
}

@Composable
fun PurchaseInvoiceScreen(
    ui: PurchaseUi,
    onChange: (PurchaseUi) -> Unit,
    onAction: (PurchaseAction) -> Unit,
    onLineClick: (PurchaseLine) -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(Page)) {
            TopBar(ui, onAction)
            PurchaseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(ui.credit, { onChange(ui.copy(credit = it)) })
                    Text(if (ui.credit) "آجل" else "نقدي", Modifier.padding(horizontal = 8.dp), color = Ink)
                    Pick(ui.warehouse, Modifier.weight(1f)) { onAction(PurchaseAction.PickWarehouse) }
                    Checkbox(ui.isReturn, { onChange(ui.copy(isReturn = it)) })
                    Text("مرتجع", color = Ink)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pick(ui.currency, Modifier.weight(1f)) { onAction(PurchaseAction.PickCurrency) }
                    if (ui.rate != null) Field(ui.rate, "سعر الصرف", Modifier.weight(1f), true) { onChange(ui.copy(rate = it)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pick(ui.supplier.ifBlank { "اختر المورد" }, Modifier.weight(1f)) { onAction(PurchaseAction.PickSupplier) }
                    Pick(ui.date, Modifier.width(120.dp)) { onAction(PurchaseAction.PickDate) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(ui.number, "رقم", Modifier.width(88.dp)) { onChange(ui.copy(number = it)) }
                    Field(ui.notes, "ملاحظات", Modifier.weight(1f)) { onChange(ui.copy(notes = it)) }
                    TextButton({ onAction(PurchaseAction.PickImage) }) { Text("صورة") }
                }
            }
            PurchaseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(ui.itemQuery, "اكتب اسم الصنف أو الباركود", Modifier.weight(1f)) { onChange(ui.copy(itemQuery = it)) }
                    Button({ onAction(PurchaseAction.AddItem) }, Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) {
                        Text("+", fontSize = 24.sp)
                    }
                }
            }
            Cells("الصنف", "الكمية", "السعر", "الإجمالي", header = true)
            LazyColumn(Modifier.weight(1f).background(Color.White)) {
                items(ui.lines, key = { it.id }) { line ->
                    Cells(line.name, line.qty, line.price, line.total, onClick = { onLineClick(line) })
                    HorizontalDivider(color = Line)
                }
            }
            Footer(ui, onChange)
        }
    }
}

@Composable
private fun TopBar(ui: PurchaseUi, onAction: (PurchaseAction) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(BlueDark, Blue)))
            .height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (ui.isReturn) "مرتجع شراء" else "فاتورة شراء",
            Modifier.weight(1f).padding(start = 12.dp),
            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1
        )
        BarButton("حفظ", ui.canSave) { onAction(PurchaseAction.Save) }
        BarButton("طباعة") { onAction(PurchaseAction.Print) }
        BarButton("PDF") { onAction(PurchaseAction.Pdf) }
        Box {
            BarButton("⋮") { menu = true }
            DropdownMenu(menu, { menu = false }) {
                listOf(
                    "بحث" to PurchaseAction.Search, "حذف" to PurchaseAction.Delete,
                    "مشاركة" to PurchaseAction.Share, "إشعار رسالة" to PurchaseAction.Sms,
                    "إشعار واتساب" to PurchaseAction.WhatsApp, "طابعة حرارية" to PurchaseAction.Thermal
                ).forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; onAction(action) })
                }
            }
        }
        BarButton("←") { onAction(PurchaseAction.Back) }
    }
}

@Composable
private fun BarButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 48.dp).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f), fontSize = 14.sp) }
}

@Composable
private fun PurchaseCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .background(Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp),
        content = content
    )
}

@Composable
private fun Pick(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(40.dp).clickable(onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Text(label, Modifier.padding(horizontal = 4.dp), color = Ink, maxLines = 1)
    }
}

@Composable
private fun Field(value: String, hint: String, modifier: Modifier, number: Boolean = false, onValue: (String) -> Unit) {
    BasicTextField(
        value = value, onValueChange = onValue, singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 15.sp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
        modifier = modifier.height(40.dp).padding(horizontal = 4.dp),
        decorationBox = { inner ->
            Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxHeight()) {
                Box {
                    if (value.isEmpty()) Text(hint, color = Muted, fontSize = 14.sp, maxLines = 1)
                    inner()
                }
                HorizontalDivider(Modifier.padding(top = 4.dp), color = Line)
            }
        }
    )
}

@Composable
private fun Cells(name: String, qty: String, price: String, total: String, header: Boolean = false, onClick: (() -> Unit)? = null) {
    val color = if (header) Muted else Ink
    val size = if (header) 13.sp else 14.sp
    Row(
        Modifier.fillMaxWidth().background(Color.White)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = if (header) 32.dp else 48.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, Modifier.weight(2f), color = color, fontSize = size)
        Text(qty, Modifier.weight(1f), color = color, fontSize = size, textAlign = TextAlign.Center)
        Text(price, Modifier.weight(1.2f), color = color, fontSize = size, textAlign = TextAlign.Center)
        Text(total, Modifier.weight(1.3f), color = color, fontSize = size, textAlign = TextAlign.End)
    }
}

@Composable
private fun Footer(ui: PurchaseUi, onChange: (PurchaseUi) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White).border(1.dp, Blue).padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (ui.error != null) Text(ui.error, color = Color(0xFFDC2626), fontSize = 13.sp)
        Entry("الخصم", ui.discount, "الأصناف", ui.lines.size.toString()) { onChange(ui.copy(discount = it)) }
        Entry("الضريبة %", ui.tax, "الصافي", ui.net) { onChange(ui.copy(tax = it)) }
        Entry("تكاليف أخرى", ui.otherCosts, "", "") { onChange(ui.copy(otherCosts = it)) }
        Entry("المدفوع", ui.paid, "المتبقي", ui.remaining) { onChange(ui.copy(paid = it)) }
    }
}

@Composable
private fun Entry(label: String, value: String, resultLabel: String, result: String, onValue: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(88.dp), color = Muted, fontSize = 13.sp)
        Field(value, "0", Modifier.width(80.dp), true, onValue)
        Spacer(Modifier.weight(1f))
        Text(resultLabel, color = Muted, fontSize = 13.sp)
        Text(result, Modifier.padding(start = 8.dp), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
