package com.oyoplast.myoyobusinessapp.ui.screens

// واجهة عرض فقط: لا حسابات ولا قيود هنا.
// المبالغ تصل جاهزة من نفس الدالة التي تقيّد الفاتورة.
// OYO-LOOK-02: القياسات مأخوذة بالبكسل من لقطة المرجع (540px = 360dp، 1.5px لكل dp):
// شريط 44dp بتدرّج أفقي (#1C5089 ← #0A6EA9 ← #1C5089)، بطاقة بحدّ #2A6590 بسماكة 1dp وهامش 1.5dp،
// الصفوف 44/26/40/40dp بارتفاع كلي 156dp، مربع البحث 41dp، ترويسة الجدول 33dp، التذييل 4 صفوف × 26dp.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private val BarEdge = Color(0xFF1C5089)
private val BarBetween = Color(0xFF156597)
private val BarMid = Color(0xFF0A6EA9)
private val Edge = Color(0xFF2A6590)
private val Pink = Color(0xFFD45783)
private val Ink = Color(0xFF141414)
private val Gray = Color(0xFF8C8C8C)
private val Hint = Color(0xFF9E9E9E)
private val Underline = Color(0xFF8A8A8A)
private val Hair = Color(0xFFABABAB)
private val ReturnPink = Color(0xFFE8467C)
private val Page = Color(0xFFFAFAFA)

data class PurchaseLine(val id: String, val name: String, val qty: String, val price: String, val total: String, val unit: String = "")

data class PurchaseUi(
    val credit: Boolean, val isReturn: Boolean,
    val warehouse: String, val currency: String, val rate: String?,
    val supplier: String, val date: String, val number: String, val notes: String,
    val itemQuery: String, val lines: List<PurchaseLine>,
    val discount: String, val tax: String, val otherCosts: String, val paid: String,
    val net: String, val remaining: String,
    val canSave: Boolean, val error: String?,
    // OYO-PUR-02: additions from the review — tax amount under net, discount/other costs shown disabled.
    val taxAmount: String = "",
    val discountEnabled: Boolean = false,
    val otherCostsEnabled: Boolean = false,
    val notice: String? = null,
    // OYO-SALE-01: the same screen also draws a sale invoice; the host supplies its own title and
    // partner labels, purchases keep the defaults.
    val title: String = "",
    val partnerCaption: String = "المورد",
    val partnerPlaceholder: String = "اختر المورد",
    // OYO-LOOK-03: القوائم المنسدلة — الصندوق (عند نقد) والمخازن والعملات المسجّلة.
    val fund: String = "",
    val funds: List<String> = emptyList(),
    val warehouses: List<String> = emptyList(),
    val currencies: List<String> = emptyList(),
    // OYO-LOOK-04: اقتراحات الأصناف أثناء الكتابة (اختيار حر).
    val suggestions: List<String> = emptyList(),
    // OYO-LOOK-05: فاتورة محفوظة تُفتح بنفس الواجهة للعرض فقط.
    val readOnly: Boolean = false,
    // OYO-AI-01: صورة المستند الملتقطة (JPEG data URL) لحفظها محليًا مع الفاتورة.
    val proof: String = ""
)

enum class PurchaseAction {
    Back, Save, Print, Pdf, Search, Delete, Share, Sms, WhatsApp, Thermal,
    PickWarehouse, PickCurrency, PickSupplier, PickDate, PickImage, AddItem, OpenDiscount
}

@Composable
fun PurchaseInvoiceScreen(
    ui: PurchaseUi,
    onChange: (PurchaseUi) -> Unit,
    onAction: (PurchaseAction) -> Unit,
    onLineClick: (PurchaseLine) -> Unit,
    onSuggestion: (String) -> Unit = {}
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(Page)) {
            TopBar(ui, onAction)
            if (ui.proof.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFEAF2FF)).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Glyph("camera", Color(0xFF1677FF), Modifier.size(16.dp))
                    Text("صورة المستند مرفقة", fontSize = 12.sp, color = Color(0xFF1677FF), fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(2.dp))
            // بطاقة البيانات: 44 + 26 + 40 + 40 = 150dp + 6dp حشوة = 156dp (كما في اللقطة 107→341px).
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 1.5.dp).clip(RoundedCornerShape(3.dp))
                    .background(Color.White).border(1.dp, Edge, RoundedCornerShape(3.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                // صف 1: آجل/نقد + الصندوق يمينًا (ينزل تحت المفتاح عند «نقد») · المخزن وسطًا · مرتجع يسارًا.
                Row(
                    Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(
                            Modifier.clickable { onChange(ui.copy(credit = !ui.credit)) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiniSwitch(ui.credit) { onChange(ui.copy(credit = it)) }
                            Spacer(Modifier.width(6.dp))
                            Text(if (ui.credit) "آجل" else "نقد", color = Ink, fontSize = 15.sp, maxLines = 1)
                        }
                        if (!ui.credit) {
                            Spacer(Modifier.height(2.dp))
                            PickMenu(ui.fund.ifBlank { "الصندوق" }, ui.funds, size = 14) { onChange(ui.copy(fund = it)) }
                        }
                    }
                    PickMenu(ui.warehouse, ui.warehouses, size = 15) { onChange(ui.copy(warehouse = it)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("مرتجع", color = Ink, fontSize = 15.sp, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        SquareCheck(ui.isReturn) { onChange(ui.copy(isReturn = it)) }
                    }
                }
                // صف 2: العملة في الوسط — الضغط يفتح العملات المسجّلة سابقًا.
                Row(
                    Modifier.fillMaxWidth().height(26.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PickMenu(ui.currency, ui.currencies, size = 14) { onChange(ui.copy(currency = it)) }
                    if (ui.rate != null) Field(ui.rate, "سعر الصرف", Modifier.width(90.dp), true) { onChange(ui.copy(rate = it)) }
                }
                // صف 3: العميل يمينًا بخط وردي · التاريخ يسارًا.
                Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { onAction(PurchaseAction.PickSupplier) }
                    ) {
                        Text(
                            ui.supplier.ifBlank { ui.partnerCaption },
                            Modifier.fillMaxWidth(),
                            color = if (ui.supplier.isBlank()) Gray else Ink,
                            fontSize = 14.sp, maxLines = 1, textAlign = TextAlign.Start
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.fillMaxWidth().height(1.5.dp).background(Pink))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(ui.date, Modifier.width(74.dp), color = Ink, fontSize = 14.sp, maxLines = 1)
                }
                // صف 4: رقم الفاتورة وملاحظات على خط واحد يبدأ بعد 80dp من اليسار.
                Column(Modifier.fillMaxWidth().padding(end = 68.dp)) {
                    Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("رقم", color = Ink, fontSize = 14.sp, maxLines = 1)
                        Field(ui.number, "", Modifier.width(64.dp), label = null) { onChange(ui.copy(number = it)) }
                        Field(ui.notes, "ملاحظات", Modifier.weight(1f)) { onChange(ui.copy(notes = it)) }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Underline))
                }
            }
            Spacer(Modifier.height(1.dp))
            // مربع البحث: 41dp (341→403px) مع دائرة «+» يسارًا.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 1.5.dp).height(41.dp)
                    .clip(RoundedCornerShape(3.dp)).background(Color.White)
                    .border(1.dp, Edge, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Field(ui.itemQuery, "اكتب اسم الصنف", Modifier.weight(1f), height = 36, enabled = !ui.readOnly) { onChange(ui.copy(itemQuery = it)) }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(Edge)
                        .clickable(enabled = !ui.readOnly) { onAction(PurchaseAction.AddItem) },
                    contentAlignment = Alignment.Center
                ) { Glyph("plus", Color.White, Modifier.size(15.dp)) }
            }
            if (!ui.readOnly && ui.suggestions.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 1.5.dp).background(Color.White).border(1.dp, Hair)) {
                    ui.suggestions.forEach { suggestion ->
                        Text(suggestion, Modifier.fillMaxWidth().clickable { onSuggestion(suggestion) }.padding(horizontal = 12.dp, vertical = 10.dp), color = Ink, fontSize = 15.sp, maxLines = 1)
                        HorizontalDivider(color = Color(0xFFEFEFEF))
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            // ترويسة الجدول: 33dp (403→452px) وخط فاصل #ABABAB.
            Column(Modifier.fillMaxWidth().background(Color.White)) {
                Cells("الصنف", "الوحدة", "الكمية", "السعر", "الاجمالي", header = true)
                HorizontalDivider(color = Hair)
            }
            LazyColumn(Modifier.weight(1f).background(Color.White)) {
                items(ui.lines, key = { it.id }) { line ->
                    Cells(line.name, line.unit, line.qty, line.price, line.total, onClick = { onLineClick(line) })
                    HorizontalDivider(color = Color(0xFFE9E9E9))
                }
            }
            Footer(ui, onChange, onAction)
        }
    }
}

@Composable
private fun TopBar(ui: PurchaseUi, onAction: (PurchaseAction) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(0f to BarEdge, 0.25f to BarBetween, 0.5f to BarMid, 0.75f to BarBetween, 1f to BarEdge))
            .height(44.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // RTL: first child sits on the right — save (493→523px)، title beside the back arrow (97→167px)، back (27→46px).
        BarIcon("save", ui.canSave) { onAction(PurchaseAction.Save) }
        BarIcon("camera", !ui.readOnly) { onAction(PurchaseAction.PickImage) }
        Text(
            if (ui.title.isNotBlank()) ui.title else if (ui.isReturn) "مرتجع شراء" else if (ui.credit) "شراء آجل" else "شراء نقدي",
            Modifier.weight(1f).padding(end = 34.dp),
            color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, textAlign = TextAlign.End
        )
        BarIcon("back", true) { onAction(PurchaseAction.Back) }
    }
}

@Composable
private fun BarIcon(kind: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Glyph(kind, if (enabled) Color.White else Color.White.copy(alpha = 0.45f), Modifier.size(23.dp)) }
}

/** مفتاح صغير 26×14dp كما في المرجع (458→496px). */
@Composable
private fun MiniSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.width(26.dp).height(14.dp).clip(RoundedCornerShape(7.dp))
            .background(if (on) Edge else Color(0xFFCFCFCF)).clickable { onChange(!on) },
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.padding(horizontal = 1.5.dp).size(11.dp).clip(CircleShape).background(Color.White))
    }
}

/** مربع الاختيار 18dp بحدّ 1.5dp (24→52px). */
@Composable
private fun SquareCheck(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(18.dp).clip(RoundedCornerShape(2.dp)).background(if (on) ReturnPink else Color.White)
            .border(1.5.dp, if (on) ReturnPink else Ink, RoundedCornerShape(2.dp))
            .clickable { onChange(!on) },
        contentAlignment = Alignment.Center
    ) { if (on) Glyph("check", Color.White, Modifier.size(13.dp)) }
}

/** قائمة منسدلة بنفس المرجع: نص + ▾، وعند الضغط قائمة خيارات بيضاء. */
@Composable
private fun PickMenu(label: String, options: List<String>, size: Int = 15, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clickable(enabled = options.isNotEmpty()) { open = true },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Ink, fontSize = size.sp, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text("▾", color = Ink, fontSize = 11.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option, color = Ink, fontSize = 15.sp) }, onClick = { open = false; onPick(option) })
            }
        }
    }
}

@Composable
private fun Field(
    value: String, hint: String, modifier: Modifier, number: Boolean = false, label: String? = null,
    height: Int = 40, enabled: Boolean = true, onValue: (String) -> Unit
) {
    BasicTextField(
        value = value, onValueChange = { if (enabled) onValue(it) }, singleLine = true, enabled = enabled,
        textStyle = TextStyle(color = if (enabled) Ink else Gray, fontSize = 14.sp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
        modifier = modifier.height(height.dp).padding(horizontal = 3.dp),
        decorationBox = { inner ->
            Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (label != null) Text(label, fontSize = 13.sp, color = Gray, maxLines = 1, modifier = Modifier.padding(end = 4.dp))
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = Hint, fontSize = 14.sp, maxLines = 1)
                        inner()
                    }
                }
                HorizontalDivider(Modifier.padding(top = 2.dp), color = if (enabled) Underline else Color(0xFFDDDDDD))
            }
        }
    )
}

@Composable
private fun Cells(name: String, unit: String, qty: String, price: String, total: String, header: Boolean = false, onClick: (() -> Unit)? = null) {
    val color = if (header) Color(0xFF2B2B2B) else Ink
    val size = if (header) 14.sp else 14.sp
    Row(
        Modifier.fillMaxWidth().background(Color.White)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .height(if (header) 32.dp else 44.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // مراكز أعمدة المرجع (px): الاجمالي 105 · السعر 248 · الكمية 351 · الصنف 503 → أوزان 0.92/0.72/0.85/1.2
        // خمسة أعمدة كما في المرجع: الصنف · الوحدة · الكمية · السعر · الاجمالي
        Text(name, Modifier.weight(1.05f), color = color, fontSize = size, maxLines = 1, textAlign = TextAlign.Start)
        Text(unit, Modifier.weight(0.5f), color = color, fontSize = if (header) size else 12.sp, maxLines = 1, textAlign = TextAlign.Center)
        Text(qty, Modifier.weight(0.62f), color = color, fontSize = size, textAlign = TextAlign.Center)
        Text(price, Modifier.weight(0.78f), color = color, fontSize = size, textAlign = TextAlign.Center)
        Text(total, Modifier.weight(1.0f), color = color, fontSize = size, textAlign = TextAlign.End)
    }
}

@Composable
private fun Footer(ui: PurchaseUi, onChange: (PurchaseUi) -> Unit, onAction: (PurchaseAction) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 1.5.dp).clip(RoundedCornerShape(3.dp))
            .background(Color.White).border(1.dp, Edge, RoundedCornerShape(3.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        if (ui.notice != null) Text(ui.notice, color = Color(0xFF16A34A), fontSize = 13.sp)
        if (ui.error != null) Text(ui.error, color = Color(0xFFDC2626), fontSize = 13.sp)
        // صفوف المرجع: الخصم↔الصافي · الضريبة % · رسوم أخرى · المبلغ المدفوع↔المبلغ المتبقي
        val openDiscount: (() -> Unit)? = if (ui.readOnly) null else ({ onAction(PurchaseAction.OpenDiscount) })
        Entry("الخصم", ui.discount, "الصافي", ui.net, editable = ui.discountEnabled && !ui.readOnly, onOpen = openDiscount) { onChange(ui.copy(discount = it)) }
        Entry("الضريبة %", ui.tax, "", "", editable = !ui.readOnly, onOpen = openDiscount) { onChange(ui.copy(tax = it)) }
        Entry("رسوم أخرى", ui.otherCosts, "", "", editable = ui.otherCostsEnabled && !ui.readOnly, onOpen = openDiscount) { onChange(ui.copy(otherCosts = it)) }
        Entry("المبلغ المدفوع", ui.paid, "المبلغ المتبقي", ui.remaining, editable = ui.credit && !ui.readOnly, onOpen = openDiscount) { onChange(ui.copy(paid = it)) }
    }
}

@Composable
private fun Entry(label: String, value: String, resultLabel: String, result: String, editable: Boolean = true, onOpen: (() -> Unit)? = null, onValue: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().height(26.dp).clickable(enabled = onOpen != null) { onOpen?.invoke() }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(96.dp), color = Ink, fontSize = 14.sp, maxLines = 1)
        if (editable) Field(value, "0", Modifier.width(64.dp), true, height = 24, onValue = onValue)
        else Text(value.ifBlank { "0" }, Modifier.width(64.dp).padding(horizontal = 4.dp), color = Ink, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        if (resultLabel.isNotEmpty()) {
            Text(resultLabel, color = Ink, fontSize = 14.sp, maxLines = 1)
            Spacer(Modifier.width(88.dp))
            Text(result, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
