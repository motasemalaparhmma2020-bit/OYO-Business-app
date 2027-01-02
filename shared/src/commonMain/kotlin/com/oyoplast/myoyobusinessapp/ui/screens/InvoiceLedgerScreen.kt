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
    SALES("المبيعات", "فاتورة بيع"),
    PURCHASES("المشتريات", "فاتورة شراء")
}

private fun Long.wholeRials(): String = moneyText(this)

private fun invoiceNumber(invoice: Invoice): String = invoice.id.substringAfterLast('-').takeLast(6)

private fun isCredit(invoice: Invoice): Boolean = invoice.paidAmount < invoice.totalAmount

private fun currencyLabel(repository: BusinessRepository, invoice: Invoice): String =
    when (repository.invoiceCurrency(invoice.id)?.code) {
        "USD" -> "دولار"
        "SAR" -> "سعودي"
        else -> "ر.ي"
    }

private fun invoiceTypeTitle(invoice: Invoice): String = when (invoice.type) {
    Invoice.InvoiceType.SALE -> "فاتورة بيع"
    Invoice.InvoiceType.PURCHASE -> "فاتورة شراء"
    Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
    Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
}

/**
 * OYO-UI-01 (Screen 1): Unified sales/purchases ledger matching the approved design.
 * Search bar + filter chips (الكل / نقدي / آجل / مرتجع) + summary card + invoice cards + sticky CTA.
 * Tapping a row opens that invoice; the bottom button opens a new invoice.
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

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 الكل · 1 نقدي · 2 آجل · 3 مرتجع
    var menuOpen by remember { mutableStateOf(false) }
    val documentAction = platformDocumentAction()
    val warehouses = repository.warehouses
    fun warehouseName(id: String): String = warehouses.firstOrNull { it.id == id }?.name ?: "المخزن الرئيسي"
    val visible = repository.invoices.asReversed().filter { invoice ->
        if (invoice.id.startsWith("RET-")) return@filter false
        val purchase = invoice.type == Invoice.InvoiceType.PURCHASE || invoice.type == Invoice.InvoiceType.PURCHASE_RETURN
        val sameBook = if (kind == InvoiceLedgerKind.PURCHASES) purchase else !purchase
        val credit = isCredit(invoice)
        val returned = invoice.type == Invoice.InvoiceType.SALE_RETURN || invoice.type == Invoice.InvoiceType.PURCHASE_RETURN
        val samePay = when (filter) { 1 -> !credit && !returned; 2 -> credit && !returned; 3 -> returned; else -> true }
        val text = query.trim()
        sameBook && samePay && (text.isEmpty() || invoice.id.contains(text, ignoreCase = true) ||
            invoice.contactName.orEmpty().contains(text, ignoreCase = true) || invoiceNumber(invoice).contains(text))
    }
    val total = visible.fold(0L) { sum, invoice -> sum + invoice.totalAmount }
    val partyLabel = if (kind == InvoiceLedgerKind.PURCHASES) "المورد" else "العميل"

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(OyoCss.background)) {
            OyoTopBar(title = kind.title, onBack = onBack) {
                Box {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).clickable { menuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) { Glyph("filter", Color.White, Modifier.size(21.dp)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        listOf("الكل" to 0, "نقدي" to 1, "آجل" to 2, "مرتجع" to 3).forEach { (label, value) ->
                            DropdownMenuItem(
                                text = { Text(if (filter == value) "✓ " + label else label) },
                                onClick = { filter = value; menuOpen = false },
                            )
                        }
                        HorizontalDivider(color = OyoCss.border)
                        DropdownMenuItem(
                            text = { Text("طباعة / PDF") },
                            onClick = {
                                menuOpen = false
                                val text = buildString {
                                    appendLine(kind.title + " — ${visible.size} فاتورة")
                                    visible.forEach { inv ->
                                        appendLine(invoiceNumber(inv) + " | " + personalDate(inv.timestamp) + " | " +
                                            (inv.contactName ?: "نقدي") + " | " + warehouseName(inv.warehouseId) + " | " + inv.totalAmount.wholeRials())
                                    }
                                    appendLine("الإجمالي: " + total.wholeRials())
                                }
                                documentAction?.invoke("print", kind.title, text)
                            },
                        )
                    }
                }
            }

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OyoSearchField(
                        value = query,
                        onChange = { query = it },
                        placeholder = "ابحث باسم $partyLabel أو رقم الفاتورة",
                    )
                }
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("الكل" to 0, "نقدي" to 1, "آجل" to 2, "مرتجع" to 3).forEach { (label, value) ->
                            OyoChip(label = label, active = filter == value) { filter = value }
                        }
                    }
                }
                item {
                    Panel(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Tile("receipt", OyoCss.primary, dim = 42)
                            Column(Modifier.weight(1f)) {
                                Text("إجمالي ${kind.title}", fontSize = 13.sp, color = OyoCss.mutedForeground)
                                Text(
                                    "${total.wholeRials()} ر.ي",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OyoCss.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OyoPill("${visible.size} فاتورة", OyoTone.Info)
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item {
                        EmptyState(
                            title = "لا توجد فواتير في هذا السجل بعد",
                            hint = "اضغط على «فاتورة جديدة» لإضافة أول فاتورة",
                            icon = "receipt",
                        )
                    }
                }
                items(visible, key = { it.id }) { invoice ->
                    val cancelled = invoice.status == Invoice.InvoiceStatus.CANCELLED
                    val returned = invoice.type == Invoice.InvoiceType.SALE_RETURN || invoice.type == Invoice.InvoiceType.PURCHASE_RETURN
                    val credit = isCredit(invoice)
                    val tone = when {
                        cancelled -> OyoTone.Danger
                        returned -> OyoTone.Warning
                        credit -> OyoTone.Info
                        else -> OyoTone.Success
                    }
                    val badge = when {
                        cancelled -> "ملغاة"
                        returned -> "مرتجع"
                        credit -> "آجل"
                        else -> "نقدي"
                    }
                    val prefix = if (kind == InvoiceLedgerKind.PURCHASES) "PUR-" else "SAL-"
                    Row(
                        Modifier.fillMaxWidth().oyoCard(RoundedCornerShape(14.dp), borderColor = OyoCss.border)
                            .clickable { openedId = invoice.id }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                prefix + invoiceNumber(invoice),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (cancelled) OyoCss.mutedForeground else OyoCss.foreground,
                                maxLines = 1,
                            )
                            Text(
                                invoice.contactName ?: "نقدي",
                                fontSize = 13.sp,
                                color = OyoCss.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Glyph("calendar", OyoCss.mutedForeground, Modifier.size(13.dp))
                                Text(personalDate(invoice.timestamp), fontSize = 12.sp, color = OyoCss.mutedForeground)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${invoice.totalAmount.wholeRials()} ${currencyLabel(repository, invoice)}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (cancelled) OyoCss.mutedForeground else OyoCss.foreground,
                                maxLines = 1,
                            )
                            OyoPill(badge, tone)
                        }
                        Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(16.dp))
                    }
                }
            }

            OyoBottomActionBar(
                primaryLabel = "+ فاتورة جديدة",
                onPrimary = { showNew = true },
            )
        }
    }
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
