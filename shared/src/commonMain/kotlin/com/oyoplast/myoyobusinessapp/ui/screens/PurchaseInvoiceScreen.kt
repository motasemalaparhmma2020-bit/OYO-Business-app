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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

private val Ink = Color(0xFF1F2937)
private val Gray = Color(0xFF6B7280)
private val Hint = Color(0xFF9CA3AF)
private val Hair = Color(0xFFE5E9F0)
private val ReturnPink = Color(0xFFE11D2A)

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
    var showDetails by remember { mutableStateOf(false) }
    var showReview by remember { mutableStateOf(false) }
    val title = if (ui.title.isNotBlank()) ui.title
        else if (ui.isReturn) "مرتجع شراء" else if (ui.credit) "شراء آجل" else "شراء نقدي"

    // Reset review step after a successful save clears the lines.
    LaunchedEffect(ui.lines.isEmpty(), ui.notice) {
        if (ui.notice != null && ui.lines.isEmpty()) showReview = false
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (showReview || ui.readOnly) {
            InvoiceReviewContent(
                ui = ui,
                title = if (ui.readOnly) title else "مراجعة الفاتورة",
                onBack = { if (ui.readOnly) onAction(PurchaseAction.Back) else showReview = false },
                onAction = onAction,
            )
            return@CompositionLocalProvider
        }

        Column(Modifier.fillMaxSize().background(OyoCss.background)) {
            OyoTopBar(title = title, onBack = { onAction(PurchaseAction.Back) }) {
                if (!ui.readOnly) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).clickable { onAction(PurchaseAction.PickImage) },
                        contentAlignment = Alignment.Center,
                    ) { Glyph("camera", Color.White, Modifier.size(21.dp)) }
                }
            }

            if (ui.proof.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().background(OyoCss.primarySoft).padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Glyph("camera", OyoCss.primary, Modifier.size(16.dp))
                    Text("صورة المستند مرفقة", fontSize = 12.sp, color = OyoCss.primary, fontWeight = FontWeight.SemiBold)
                }
            }

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (ui.notice != null) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFDCFCE7)).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Glyph("check", OyoCss.success, Modifier.size(18.dp))
                            Text(ui.notice, color = Color(0xFF166534), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (ui.error != null) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFFDE8EA)).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Glyph("warning", OyoCss.destructive, Modifier.size(18.dp))
                            Text(ui.error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Party, payment mode, date & warehouse card
                item {
                    Panel(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable { onAction(PurchaseAction.PickSupplier) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Glyph("person", OyoCss.mutedForeground, Modifier.size(18.dp))
                            Text(ui.partnerCaption, fontSize = 13.sp, color = Gray)
                            Text(
                                ui.supplier.ifBlank { ui.partnerPlaceholder },
                                Modifier.weight(1f),
                                color = if (ui.supplier.isBlank()) Hint else Ink,
                                fontSize = 15.sp,
                                fontWeight = if (ui.supplier.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                            )
                            Glyph("chevronLeft", Gray, Modifier.size(16.dp))
                        }
                        HorizontalDivider(color = Hair)
                        OyoSegmentedSwitch(
                            options = listOf(false to "نقدي", true to "آجل"),
                            selected = ui.credit,
                            onSelect = { onChange(ui.copy(credit = it)) },
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Glyph("calendar", Gray, Modifier.size(16.dp))
                            Text("التاريخ", fontSize = 13.sp, color = Gray, modifier = Modifier.weight(1f))
                            Text(ui.date, fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Glyph("box", Gray, Modifier.size(16.dp))
                            Text("المخزن", fontSize = 13.sp, color = Gray, modifier = Modifier.weight(1f))
                            PickMenu(ui.warehouse, ui.warehouses, size = 14) { onChange(ui.copy(warehouse = it)) }
                        }
                        if (!ui.credit) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Glyph("wallet", Gray, Modifier.size(16.dp))
                                Text("الصندوق", fontSize = 13.sp, color = Gray, modifier = Modifier.weight(1f))
                                PickMenu(ui.fund.ifBlank { "الصندوق" }, ui.funds, size = 14) { onChange(ui.copy(fund = it)) }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Glyph("coins", Gray, Modifier.size(16.dp))
                            Text("العملة", fontSize = 13.sp, color = Gray, modifier = Modifier.weight(1f))
                            PickMenu(ui.currency, ui.currencies, size = 14) { onChange(ui.copy(currency = it)) }
                            Spacer(Modifier.width(12.dp))
                            Row(
                                Modifier.clickable { onChange(ui.copy(isReturn = !ui.isReturn)) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("مرتجع", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                SquareCheck(ui.isReturn) { onChange(ui.copy(isReturn = it)) }
                            }
                        }
                    }
                }

                // Smart Entry button + barcode/item search bar
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(OyoCss.primarySoft)
                                .border(1.dp, OyoCss.primary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .clickable { onAction(PurchaseAction.PickImage) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Glyph("camera", OyoCss.primary, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("إدخال بالكاميرا", color = OyoCss.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OyoSearchField(
                                value = ui.itemQuery,
                                onChange = { onChange(ui.copy(itemQuery = it)) },
                                placeholder = "ابحث عن صنف أو امسح الباركود",
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(OyoCss.primary)
                                    .clickable { onAction(PurchaseAction.AddItem) },
                                contentAlignment = Alignment.Center,
                            ) { Glyph("plusThick", Color.White, Modifier.size(22.dp)) }
                        }
                        if (ui.suggestions.isNotEmpty()) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(Color.White).border(1.dp, Hair, RoundedCornerShape(12.dp)),
                            ) {
                                ui.suggestions.forEach { suggestion ->
                                    Text(
                                        suggestion,
                                        Modifier.fillMaxWidth().clickable { onSuggestion(suggestion) }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        color = Ink,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                    )
                                    HorizontalDivider(color = Hair)
                                }
                            }
                        }
                    }
                }

                // Items header
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "الأصناف (${ui.lines.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "+ إضافة صنف",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OyoCss.primary,
                            modifier = Modifier.clickable { onAction(PurchaseAction.AddItem) },
                        )
                    }
                }

                if (ui.lines.isEmpty()) {
                    item {
                        Panel(Modifier.fillMaxWidth()) {
                            Text(
                                "لم تتم إضافة أصناف بعد. اضغط «+» لاختيار صنف.",
                                fontSize = 13.sp,
                                color = Gray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            )
                        }
                    }
                }

                items(ui.lines, key = { it.id }) { line ->
                    Row(
                        Modifier.fillMaxWidth().oyoCard(RoundedCornerShape(14.dp), borderColor = Hair)
                            .clickable { onLineClick(line) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Tile("box", OyoCss.primary, dim = 38)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(line.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${line.qty} ${line.unit.ifBlank { "" }} × ${line.price}".trim(),
                                fontSize = 12.sp,
                                color = Gray,
                                maxLines = 1,
                            )
                        }
                        Text("${line.total} ر.ي", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                    }
                }

                // Collapsible discount / tax / notes / reference number
                item {
                    Panel(Modifier.fillMaxWidth(), onClick = { showDetails = !showDetails }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("الخصم والرسوم والتفاصيل", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
                            Glyph(if (showDetails) "chevronDown" else "chevronLeft", Gray, Modifier.size(16.dp))
                        }
                        if (showDetails) {
                            HorizontalDivider(color = Hair, modifier = Modifier.padding(vertical = 6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Field(ui.number, "رقم المرجع", Modifier.weight(1f), label = "رقم") { onChange(ui.copy(number = it)) }
                                Field(ui.notes, "ملاحظات", Modifier.weight(1.5f)) { onChange(ui.copy(notes = it)) }
                            }
                            OyoInfoRow("الخصم", "${ui.discount.ifBlank { "0" }} ر.ي")
                            OyoInfoRow("الضريبة", "${ui.tax.ifBlank { "0" }}%")
                            if (ui.credit) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("المبلغ المدفوع", fontSize = 13.sp, color = Gray, modifier = Modifier.weight(1f))
                                    Field(ui.paid, "0", Modifier.width(120.dp), number = true, height = 34) { onChange(ui.copy(paid = it)) }
                                }
                                OyoInfoRow("المتبقي", "${ui.remaining} ر.ي", valueColor = OyoCss.destructive, bold = true)
                            }
                            Text(
                                "تعديل الخصم والمدفوع",
                                fontSize = 13.sp,
                                color = OyoCss.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp).clickable { onAction(PurchaseAction.OpenDiscount) },
                            )
                        }
                    }
                }
            }

            OyoBottomActionBar(
                primaryLabel = "مراجعة الفاتورة",
                onPrimary = { showReview = true },
                enabled = ui.lines.isNotEmpty(),
                summaryLabel = if (ui.credit) "الإجمالي (المتبقي: ${ui.remaining})" else "الإجمالي",
                summaryValue = "${ui.net} ر.ي",
            )
        }
    }
}

@Composable
private fun InvoiceReviewContent(
    ui: PurchaseUi,
    title: String,
    onBack: () -> Unit,
    onAction: (PurchaseAction) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        OyoTopBar(title = title, onBack = onBack)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ui.error != null) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFDE8EA)).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Glyph("warning", OyoCss.destructive, Modifier.size(18.dp))
                        Text(ui.error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (ui.notice != null) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFDCFCE7)).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Glyph("check", OyoCss.success, Modifier.size(18.dp))
                        Text(ui.notice, color = Color(0xFF166534), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    if (ui.number.isNotBlank()) OyoInfoRow("رقم الفاتورة", ui.number, icon = "doc")
                    OyoInfoRow(ui.partnerCaption, ui.supplier.ifBlank { "نقدي" }, icon = "person")
                    OyoInfoRow("التاريخ", ui.date, icon = "calendar")
                    OyoInfoRow("المخزن", ui.warehouse, icon = "box")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("نوع الدفع", fontSize = 13.sp, color = Gray, modifier = Modifier.weight(1f))
                        OyoPill(if (ui.credit) "آجل" else "نقدي", if (ui.credit) OyoTone.Info else OyoTone.Success)
                    }
                }
            }
            item {
                Text("الأصناف (${ui.lines.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    ui.lines.forEachIndexed { idx, line ->
                        if (idx > 0) HorizontalDivider(color = Hair, modifier = Modifier.padding(vertical = 4.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(line.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                Text("${line.qty} ${line.unit} × ${line.price}".trim(), fontSize = 12.sp, color = Gray)
                            }
                            Text("${line.total} ر.ي", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    OyoInfoRow("الخصم", "${ui.discount.ifBlank { "0" }} ر.ي")
                    OyoInfoRow("الضريبة", "${ui.taxAmount.ifBlank { "0" }} ر.ي")
                    HorizontalDivider(color = Hair, modifier = Modifier.padding(vertical = 4.dp))
                    OyoInfoRow("الإجمالي", "${ui.net} ر.ي", bold = true)
                    if (!ui.credit) OyoInfoRow("الصندوق", ui.fund.ifBlank { "الصندوق الرئيسي" }, icon = "wallet")
                    OyoInfoRow("المدفوع", "${ui.paid.ifBlank { "0" }} ر.ي")
                    OyoInfoRow("المتبقي", "${ui.remaining} ر.ي", valueColor = if (ui.credit) OyoCss.destructive else OyoCss.success, bold = true)
                }
            }
        }
        if (!ui.readOnly) {
            OyoBottomActionBar(
                primaryLabel = "اعتماد وحفظ",
                onPrimary = { onAction(PurchaseAction.Save) },
                enabled = ui.canSave,
            )
        }
    }
}

/** مربع الاختيار 18dp بحدّ 1.5dp. */
@Composable
private fun SquareCheck(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(if (on) ReturnPink else Color.White)
            .border(1.5.dp, if (on) ReturnPink else Ink, RoundedCornerShape(4.dp))
            .clickable { onChange(!on) },
        contentAlignment = Alignment.Center,
    ) { if (on) Glyph("check", Color.White, Modifier.size(13.dp)) }
}

/** قائمة منسدلة: نص + ▾، وعند الضغط قائمة خيارات بيضاء. */
@Composable
private fun PickMenu(label: String, options: List<String>, size: Int = 14, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clickable(enabled = options.isNotEmpty()) { open = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Ink, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Glyph("chevronDown", Gray, Modifier.size(14.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option, color = Ink, fontSize = 14.sp) }, onClick = { open = false; onPick(option) })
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
                HorizontalDivider(Modifier.padding(top = 2.dp), color = if (enabled) OyoCss.border else Color(0xFFDDDDDD))
            }
        }
    )
}
