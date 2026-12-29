@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.DocShareTemplate
import com.oyoplast.myoyobusinessapp.data.ShopLetterhead
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.platformDocShareActions
import com.oyoplast.myoyobusinessapp.ui.platformDocumentAction
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-LEDGER-01: the two invoice ledgers opened by the home tiles. */
internal enum class InvoiceLedgerKind(val title: String, val singular: String) {
    SALES("قائمة المبيعات", "فاتورة بيع"),
    PURCHASES("قائمة المشتريات", "فاتورة شراء")
}

private fun Long.wholeRials(): String = moneyText(this)

private fun invoiceNumber(invoice: Invoice): String = invoice.id.substringAfterLast('-').takeLast(6)

private fun isCredit(invoice: Invoice): Boolean = invoice.paidAmount < invoice.totalAmount

/** محاسب سوفت palette for this screen only (deep petrol blue, not Oyo's bright blue). */
private val MsTopStart = Color(0xFF1A508C)
private val MsTopEnd = Color(0xFF0C6DAA)
private val MsHeaderBar = Color(0xFF096FAC)
private val MsRowBorder = Color(0xFFDDE3EA)
private val MsPdfRed = Color(0xFFC0392B)
private val MsBarBrush: Brush = Brush.horizontalGradient(listOf(MsTopStart, MsTopEnd))

private fun currencyLabel(repository: BusinessRepository, invoice: Invoice): String =
    when (repository.invoiceCurrency(invoice.id)?.code) {
        "USD" -> "دولار"
        "SAR" -> "سعودي"
        else -> "ريال"
    }

private fun invoiceTypeTitle(invoice: Invoice): String = when (invoice.type) {
    Invoice.InvoiceType.SALE -> "فاتورة بيع"
    Invoice.InvoiceType.PURCHASE -> "فاتورة شراء"
    Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
    Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
}

/**
 * The purchase / sales ledger: a full-height table (رقم · التاريخ · الاسم · المخزن · المبلغ) with the
 * running total and a «+» button that opens a new purchase invoice on the purchases tile and a new
 * sale invoice (the same entry screen as the purchase invoice) on the sales tile. Tapping any row
 * opens that invoice in full.
 */
@Composable
internal fun InvoiceLedgerScreen(
    repository: BusinessRepository,
    kind: InvoiceLedgerKind,
    call: (suspend (String) -> String)? = null,
    onBack: () -> Unit
) {
    var showNew by remember { mutableStateOf(false) }
    var openedId by remember { mutableStateOf<String?>(null) }
    val opened = openedId?.let { id -> repository.invoices.firstOrNull { it.id == id && !it.id.startsWith("RET-") } }

    if (showNew) {
        when (kind) {
            InvoiceLedgerKind.SALES -> OyoSaleInvoiceScreen(repository, call) { showNew = false }
            InvoiceLedgerKind.PURCHASES -> OyoPurchaseInvoiceScreen(repository, call) { showNew = false }
        }
        return
    }
    if (opened != null) {
        when (kind) {
            InvoiceLedgerKind.SALES -> OyoSaleInvoiceScreen(repository, call, existing = opened) { openedId = null }
            InvoiceLedgerKind.PURCHASES -> OyoPurchaseInvoiceScreen(repository, call, existing = opened) { openedId = null }
        }
        return
    }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }   // 0 الكل · 1 نقدي · 2 آجل
    var menuOpen by remember { mutableStateOf(false) }
    val documentAction = platformDocumentAction()
    val warehouses = repository.warehouses
    fun warehouseName(id: String): String = warehouses.firstOrNull { it.id == id }?.name ?: "المخزن الرئيسي"
    val visible = repository.invoices.asReversed().filter { invoice ->
        if (invoice.id.startsWith("RET-")) return@filter false
        val purchase = invoice.type == Invoice.InvoiceType.PURCHASE || invoice.type == Invoice.InvoiceType.PURCHASE_RETURN
        val sameBook = if (kind == InvoiceLedgerKind.PURCHASES) purchase else !purchase
        val credit = isCredit(invoice)
        val samePay = when (filter) { 1 -> !credit; 2 -> credit; else -> true }
        val text = query.trim()
        sameBook && samePay && (text.isEmpty() || invoice.id.contains(text, ignoreCase = true) ||
            invoice.contactName.orEmpty().contains(text, ignoreCase = true) || invoiceNumber(invoice).contains(text))
    }
    val total = visible.fold(0L) { sum, invoice -> sum + invoice.totalAmount }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        // Top bar — محاسب سوفت order (left to right): back arrow · title · search · PDF · ⋮
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth().background(MsBarBrush).height(52.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).clickable { onBack() }, contentAlignment = Alignment.Center) {
                    Glyph("backArrow", Color.White, Modifier.size(25.dp))
                }
                Text(kind.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Normal,
                    modifier = Modifier.padding(start = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).clickable {
                    searchOpen = !searchOpen
                    if (!searchOpen) query = ""
                }, contentAlignment = Alignment.Center) { Glyph("search", Color.White, Modifier.size(24.dp)) }
                Box(Modifier.size(34.dp).clip(CircleShape).background(MsPdfRed).clickable {
                    val text = buildString {
                        appendLine(kind.title + " — ${visible.size} فاتورة")
                        visible.forEach { inv ->
                            appendLine(invoiceNumber(inv) + " | " + personalDate(inv.timestamp) + " | " +
                                (inv.contactName ?: "نقدي") + " | " + warehouseName(inv.warehouseId) + " | " + inv.totalAmount.wholeRials())
                        }
                        appendLine("الإجمالي: " + total.wholeRials())
                    }
                    documentAction?.invoke("print", kind.title, text)
                }, contentAlignment = Alignment.Center) { Glyph("doc", Color.White, Modifier.size(17.dp)) }
                Box {
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { menuOpen = true }, contentAlignment = Alignment.Center) {
                        Glyph("moreV", Color.White, Modifier.size(22.dp))
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            listOf("الكل" to 0, "نقدي فقط" to 1, "آجل فقط" to 2).forEach { (label, value) ->
                                DropdownMenuItem(text = { Text(if (filter == value) "✓ " + label else label) },
                                    onClick = { filter = value; menuOpen = false })
                            }
                            if (searchOpen) DropdownMenuItem(text = { Text("إخفاء البحث") },
                                onClick = { searchOpen = false; query = ""; menuOpen = false })
                        }
                    }
                }
            }
        }
        if (searchOpen) {
            Box(Modifier.fillMaxWidth().background(MsTopEnd).padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
                OyoSearchField(query, { query = it }, "رقم الفاتورة أو اسم الطرف")
            }
        }
        // Column header — six underlined columns: رقم · التاريخ · الاسم ⌄ · المخزن · المبلغ · العملة
        Row(Modifier.fillMaxWidth().background(MsHeaderBar).padding(horizontal = 4.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MsHeader("رقم", Modifier.width(36.dp))
            MsHeader("التاريخ", Modifier.width(70.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                MsHeader("الاسم", Modifier)
                Spacer(Modifier.width(2.dp))
                Glyph("chevronDown", Color.White, Modifier.size(11.dp))
            }
            MsHeader("المخزن", Modifier.width(56.dp))
            MsHeader("المبلغ", Modifier.width(52.dp))
            MsHeader("العملة", Modifier.width(42.dp))
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (visible.isEmpty()) item {
                Text("لا توجد فواتير في هذا السجل بعد.", Modifier.fillMaxWidth().padding(24.dp),
                    color = OyoCss.mutedForeground, textAlign = TextAlign.Center)
            }
            items(visible, key = { it.id }) { invoice ->
                val cancelled = invoice.status == Invoice.InvoiceStatus.CANCELLED
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp).clip(RoundedCornerShape(2.dp))
                    .background(Color.White).border(1.dp, MsRowBorder, RoundedCornerShape(2.dp))
                    .clickable { openedId = invoice.id }.padding(horizontal = 2.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top) {
                    Text(invoiceNumber(invoice), Modifier.width(36.dp), fontSize = 12.sp, color = OyoCss.foreground,
                        textAlign = TextAlign.Center, maxLines = 1)
                    Text(personalDate(invoice.timestamp), Modifier.width(70.dp), fontSize = 11.5.sp,
                        color = OyoCss.foreground, textAlign = TextAlign.Center, maxLines = 1)
                    Column(Modifier.weight(1f).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(invoice.contactName ?: "نقدي", fontSize = 12.5.sp,
                            color = if (cancelled) OyoCss.mutedForeground else OyoCss.foreground, textAlign = TextAlign.Center)
                        if (isCredit(invoice)) Text("آجل", fontSize = 12.sp, color = OyoCss.foreground, textAlign = TextAlign.Center)
                        if (cancelled) Text("ملغاة", fontSize = 11.5.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center)
                    }
                    Text(warehouseName(invoice.warehouseId), Modifier.width(56.dp), fontSize = 10.5.sp,
                        color = OyoCss.foreground, textAlign = TextAlign.Center)
                    Text(invoice.totalAmount.wholeRials(), Modifier.width(52.dp), fontSize = 12.5.sp,
                        fontWeight = FontWeight.Normal, color = OyoCss.foreground, textAlign = TextAlign.Center, maxLines = 1)
                    Text(currencyLabel(repository, invoice), Modifier.width(42.dp), fontSize = 11.5.sp,
                        color = OyoCss.foreground, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        // Bottom bar — total centred, white round + on the right (same gradient as the top bar)
        Row(Modifier.fillMaxWidth().background(MsBarBrush).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White).clickable { showNew = true },
                contentAlignment = Alignment.Center) { Glyph("plusThick", MsTopEnd, Modifier.size(20.dp)) }
            Text(total.wholeRials(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Normal,
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1)
            Spacer(Modifier.width(30.dp))
        }
    }
}

/** Underlined white column header cell (محاسب سوفت). */
@Composable
private fun MsHeader(label: String, modifier: Modifier) {
    Text(label, modifier, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center, maxLines = 1, textDecoration = TextDecoration.Underline)
}

/** One invoice opened from the ledger: every line, total and the print/share actions. */
@Composable
private fun InvoiceLedgerDetail(repository: BusinessRepository, invoice: Invoice, onBack: () -> Unit) {
    val books = LocalDeviceBooks.current
    val letterhead = remember(books) { ShopLetterhead.load(books) }
    val shareActions = platformDocShareActions()
    val documentAction = platformDocumentAction()
    val warehouse = repository.warehouses.firstOrNull { it.id == invoice.warehouseId }?.name ?: "المخزن الرئيسي"
    val party = invoice.contactId?.let { id -> repository.contacts.firstOrNull { it.id == id } }
    val partyPhone = party?.phone.orEmpty()
    val card = remember(invoice.id, letterhead) {
        runCatching {
            DocShareTemplate.forInvoice(
                letterhead = letterhead, invoice = invoice, date = personalDate(invoice.timestamp),
                balanceMinor = party?.balance ?: 0L,
            )
        }.getOrNull()
    }
    val documentText = remember(invoice.id) { invoiceLedgerDocument(invoice, warehouse) }
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().background(OyoCss.primaryStrong).padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).clickable { onBack() }, contentAlignment = Alignment.Center) {
                Glyph("back", Color.White, Modifier.size(22.dp))
            }
            Text(invoiceTypeTitle(invoice) + " رقم " + invoiceNumber(invoice), color = Color.White, fontSize = 19.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(invoice.contactName ?: "نقدي", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    if (partyPhone.isNotBlank()) Text(partyPhone, fontSize = 12.sp, color = OyoCss.mutedForeground)
                    LedgerField("التاريخ", personalDate(invoice.timestamp))
                    LedgerField("المخزن", warehouse)
                    LedgerField("نوع الدفع", if (isCredit(invoice)) "آجل" else "نقدي")
                    if (invoice.status == Invoice.InvoiceStatus.CANCELLED) {
                        LedgerField("الحالة", "ملغاة" + (if (invoice.cancelReason.isNotBlank()) " — " + invoice.cancelReason else ""))
                    }
                    if (invoice.notes.isNotBlank()) LedgerField("ملاحظات", invoice.notes)
                }
            }
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(OyoCss.secondary).padding(horizontal = 6.dp, vertical = 6.dp)) {
                        Text("الصنف", Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        Text("الكمية", Modifier.width(44.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = OyoCss.foreground)
                        Text("السعر", Modifier.width(60.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = OyoCss.foreground)
                        Text("الإجمالي", Modifier.width(68.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = OyoCss.foreground)
                    }
                    invoice.items.forEach { line ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(line.productName, Modifier.weight(1f), fontSize = 13.sp, color = OyoCss.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(quantityText(line.quantity), Modifier.width(44.dp), fontSize = 12.5.sp, textAlign = TextAlign.Center, color = OyoCss.foreground)
                            Text(line.unitPrice.wholeRials(), Modifier.width(60.dp), fontSize = 12.sp, textAlign = TextAlign.Center, color = OyoCss.foreground, maxLines = 1)
                            Text(line.total.wholeRials(), Modifier.width(68.dp), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, color = OyoCss.foreground, maxLines = 1)
                        }
                        HorizontalDivider(color = OyoCss.border)
                    }
                    Spacer(Modifier.height(2.dp))
                    if (invoice.discount > 0L) LedgerField("الخصم", invoice.discount.wholeRials())
                    if (invoice.taxAmount > 0L) LedgerField("ضريبة القيمة المضافة", invoice.taxAmount.wholeRials())
                    if (invoice.discount > 0L || invoice.taxAmount > 0L) {
                        LedgerField("إجمالي الأصناف", (invoice.items.fold(0L) { sum, item -> sum + item.total }).wholeRials())
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("الإجمالي", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                        Text(invoice.totalAmount.wholeRials(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                    LedgerField("المدفوع", invoice.paidAmount.wholeRials())
                    LedgerField("المتبقي", (invoice.totalAmount - invoice.paidAmount).wholeRials())
                    invoice.dueDate?.let { due -> LedgerField("تاريخ الاستحقاق", personalDate(due)) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    if (card != null && shareActions != null) runCatching { shareActions.print(card.first) }
                        .onFailure { documentAction?.invoke("print", invoiceTypeTitle(invoice) + " " + invoice.id, documentText) }
                    else documentAction?.invoke("print", invoiceTypeTitle(invoice) + " " + invoice.id, documentText)
                }) { Text("طباعة") }
                if (shareActions != null && card != null) {
                    TextButton(onClick = { runCatching { shareActions.sharePdf(card.first) } }) { Text("مشاركة PDF") }
                    TextButton(onClick = { runCatching { shareActions.sendWhatsApp(partyPhone, card.second, card.first) } }) { Text("واتساب") }
                    TextButton(onClick = { runCatching { shareActions.sendSms(partyPhone, card.second) } }) { Text("رسالة") }
                }
            }
        }
    }
}

@Composable
private fun LedgerField(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = OyoCss.mutedForeground)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground,
            modifier = Modifier.weight(1f).padding(start = 12.dp), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun invoiceLedgerDocument(invoice: Invoice, warehouse: String): String = buildString {
    appendLine(invoiceTypeTitle(invoice) + " رقم " + invoiceNumber(invoice))
    appendLine("التاريخ: " + personalDate(invoice.timestamp))
    appendLine("الطرف: " + (invoice.contactName ?: "نقدي"))
    appendLine("المخزن: " + warehouse)
    appendLine("----------------------------------------------")
    appendLine("الصنف | الكمية | السعر | الإجمالي")
    invoice.items.forEach { item ->
        appendLine(item.productName + " | " + quantityText(item.quantity) + " | " + item.unitPrice.wholeRials() + " | " + item.total.wholeRials())
    }
    appendLine("----------------------------------------------")
    if (invoice.discount > 0L) appendLine("الخصم: " + invoice.discount.wholeRials())
    if (invoice.taxAmount > 0L) appendLine("الضريبة: " + invoice.taxAmount.wholeRials())
    appendLine("الإجمالي: " + invoice.totalAmount.wholeRials())
    appendLine("المدفوع: " + invoice.paidAmount.wholeRials())
    appendLine("المتبقي: " + (invoice.totalAmount - invoice.paidAmount).wholeRials())
    if (invoice.notes.isNotBlank()) appendLine("ملاحظات: " + invoice.notes)
    if (invoice.status == Invoice.InvoiceStatus.CANCELLED) appendLine("ملغاة" + (if (invoice.cancelReason.isNotBlank()) " — " + invoice.cancelReason else ""))
}
