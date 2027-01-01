package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.ContactLedger
import com.oyoplast.myoyobusinessapp.data.ContactLedgerRow
import com.oyoplast.myoyobusinessapp.data.DocShareTemplate
import com.oyoplast.myoyobusinessapp.data.ShopLetterhead
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.platformDocShareActions
import com.oyoplast.myoyobusinessapp.ui.platformDocumentAction
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlin.time.Clock

/** Percent-encodes UTF-8 for wa.me deep links. */
internal fun oyoUrlEncode(text: String): String {
    val bytes = text.encodeToByteArray()
    val out = StringBuilder()
    for (byte in bytes) {
        val value = byte.toInt() and 0xFF
        val ch = value.toChar()
        if (ch.isLetterOrDigit() && value < 128 || ch == '-' || ch == '_' || ch == '.' || ch == '~') out.append(ch)
        else out.append('%').append(value.toString(16).uppercase().padStart(2, '0'))
    }
    return out.toString()
}

internal fun oyoWhatsAppPhone(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
        digits.isEmpty() -> ""
        digits.length == 9 && digits.startsWith("7") -> "967$digits"
        digits.length == 10 && digits.startsWith("0") -> "967${digits.drop(1)}"
        else -> digits
    }
}

internal fun partyLedgerRowMatches(row: ContactLedgerRow, kind: Int, periodDays: Int, now: Long): Boolean {
    val voucher = row.label.startsWith("سند")
    return (kind == 0 || (kind == 2) == voucher) &&
        (periodDays == 0 || row.timestamp in (now - periodDays * 86_400_000L)..now)
}

/**
 * Full account page of a customer/supplier: balance, invoices, vouchers and the
 * running statement, printable/shared as PDF and sendable over WhatsApp.
 */
@Composable
internal fun ContactAccountScreen(
    repository: BusinessRepository,
    contact: Contact,
    onBack: () -> Unit,
    onVoucher: () -> Unit,
    onNativeDebts: (() -> Unit)? = null,
) {
    val documentAction = platformDocumentAction()
    val shareActions = platformDocShareActions()
    val books = LocalDeviceBooks.current
    val letterhead = remember(books) { ShopLetterhead.load(books) }
    val uriHandler = LocalUriHandler.current
    val customer = contact.type == Contact.ContactType.CUSTOMER
    val rows = remember(repository.invoices, repository.vouchers, contact.id) { ContactLedger.rows(repository, contact) }
    val summary = remember(rows) { ContactLedger.summary(rows) }
    val balanceLabel = partyBalanceLabel(customer, contact.balance)
    var editing by remember(contact.id) { mutableStateOf(false) }
    var sharing by remember(contact.id) { mutableStateOf(false) }
    var ledgerKind by remember(contact.id) { mutableStateOf(0) }
    var periodDays by remember(contact.id) { mutableStateOf(0) }
    var filtersExpanded by remember(contact.id) { mutableStateOf(false) }
    val now = Clock.System.now().toEpochMilliseconds()
    val visibleRows = rows.filter { partyLedgerRowMatches(it, ledgerKind, periodDays, now) }

    fun statementText(): String = buildString {
        appendLine("كشف حساب — ${contact.name}")
        appendLine((if (customer) "عميل" else "مورد") + " · " + contact.phone.ifBlank { "بدون رقم هاتف" })
        appendLine("التاريخ: " + personalDate(Clock.System.now().toEpochMilliseconds()))
        appendLine()
        appendLine("التاريخ | البيان | المرجع | مدين | دائن | الرصيد")
        rows.forEach { row ->
            appendLine("${personalDate(row.timestamp)} | ${row.label} | ${row.reference} | " +
                "${if (row.charge > 0L) row.charge.rials() else "-"} | " +
                "${if (row.settle > 0L) row.settle.rials() else "-"} | ${row.balance.rials()}")
        }
        appendLine()
        appendLine("عدد الفواتير: ${summary.invoices} · عدد السندات: ${summary.vouchers}")
        appendLine("إجمالي المستحق: ${summary.totalCharges.rials()} · إجمالي المسدد: ${summary.totalSettled.rials()}")
        appendLine("الرصيد الحالي: ${contact.balance.rials()}")
    }

    fun shareTitle() = "كشف حساب — ${contact.name}"

    fun whatsappText(): String = buildString {
        appendLine("كشف حساب — ${contact.name}")
        appendLine("الرصيد الحالي: ${contact.balance.rials()}")
        appendLine("عدد الفواتير: ${summary.invoices} · عدد السندات: ${summary.vouchers}")
        appendLine("إجمالي المستحق: ${summary.totalCharges.rials()} · إجمالي المسدد: ${summary.totalSettled.rials()}")
        if (rows.isNotEmpty()) {
            appendLine()
            appendLine("آخر الحركات:")
            rows.take(6).forEach { row ->
                appendLine("${personalDate(row.timestamp)} · ${row.label} ${row.reference} · " +
                    "${if (row.charge > 0L) row.charge.rials() else row.settle.rials()}")
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(OyoCss.background).padding(horizontal = 16.dp),
    ) {
        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        OyoFormHeader("حساب ${if (customer) "العميل" else "المورد"}", onBack)
                    }
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(OyoCss.card)
                            .clickable(role = Role.Button, onClick = { editing = true })
                            .semantics { contentDescription = "تعديل بيانات الحساب" },
                        contentAlignment = Alignment.Center,
                    ) { Glyph("edit", OyoCss.foreground, Modifier.size(19.dp)) }
                }
            }

            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(OyoCss.primarySoft),
                            contentAlignment = Alignment.Center) {
                            Glyph("people", OyoCss.primary, Modifier.size(24.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(contact.name, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                color = OyoCss.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (customer) "عميل" else "مورد") + " · " + contact.phone.ifBlank { "بدون رقم" },
                                fontSize = 12.5.sp, color = OyoCss.mutedForeground,
                            )
                        }
                    }
                    HorizontalDivider(color = OyoCss.border)
                    Column(Modifier.fillMaxWidth().clip(OyoRadius.cardShape).background(OyoCss.primarySoft).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(balanceLabel, fontSize = 14.sp, color = OyoCss.mutedForeground)
                        Text(partyBalanceAmount(contact.balance), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("عدد الفواتير", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                            Text(summary.invoices.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("عدد السندات", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                            Text(summary.vouchers.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                        Column(Modifier.weight(1.2f)) {
                            Text("إجمالي المسدد", fontSize = 11.5.sp, color = OyoCss.mutedForeground)
                            Text(summary.totalSettled.rials(), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.success)
                        }
                    }
                }
            }

            item {
                BigButton(onClick = onVoucher, enabled = repository.baseContactBalance(contact.id) > 0) {
                    Text(if (customer) "سند قبض (تحصيل)" else "سند صرف (سداد)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (onNativeDebts != null && repository.nativeDebts(contact.id).isNotEmpty()) {
                item {
                    BigButton(onClick = onNativeDebts, variant = OyoButtonVariant.Outline) {
                        Text("ديون العملات (${repository.nativeDebts(contact.id).size})", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("كشف الحساب", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("عدد الحركات: ${visibleRows.size}", fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("الكل", "الفواتير", "السندات").forEachIndexed { i, label ->
                        OyoChip(label, ledgerKind == i) { ledgerKind = i }
                    }
                }
                TextButton(onClick = { filtersExpanded = !filtersExpanded }) {
                    Text("الفترة: " + if (periodDays == 0) "كل الفترات" else "آخر $periodDays يوم")
                    Spacer(Modifier.width(4.dp))
                    Glyph("chevronDown", OyoCss.primary, Modifier.size(18.dp))
                }
                if (filtersExpanded) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "كل الفترات", 7 to "آخر 7 أيام", 30 to "آخر 30 يومًا").forEach { (days, label) ->
                            OyoChip(label, periodDays == days) { periodDays = days; filtersExpanded = false }
                        }
                    }
                }
            }

            if (visibleRows.isEmpty()) {
                item { EmptyState(
                    if (rows.isEmpty()) "لا توجد حركات لهذا الحساب" else "لا توجد حركات مطابقة",
                    if (rows.isEmpty()) "أي فاتورة أو سند يُنشأ له سيظهر هنا مع الرصيد" else "غيّر نوع الحركة أو الفترة",
                    "receipt") }
            } else {
                items(visibleRows, key = { it.reference + ":" + it.label + ":" + it.charge + ":" + it.settle }) { row ->
                    LedgerRow(row)
                }
            }
        }
        if (shareActions != null || documentAction != null || oyoWhatsAppPhone(contact.phone).isNotEmpty()) {
            BigButton(onClick = { sharing = true }, modifier = Modifier.padding(bottom = 8.dp), variant = OyoButtonVariant.Outline) {
                Glyph("share", OyoCss.primary, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("مشاركة وطباعة الكشف الكامل", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (sharing) OyoSheet(onDismiss = { sharing = false }, title = "مشاركة وطباعة الكشف الكامل") {
        Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            val (stmtCard, stmtMsg) = remember(letterhead, contact, rows) {
                DocShareTemplate.forStatement(letterhead, contact, rows, personalDate(Clock.System.now().toEpochMilliseconds()))
            }
            if (shareActions != null || documentAction != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton(onClick = {
                        if (shareActions != null) shareActions.print(stmtCard)
                        else documentAction?.invoke("print", shareTitle(), statementText())
                    }, variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                        Glyph("print", OyoCss.primaryDeep, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("طباعة", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                    BigButton(onClick = {
                        if (shareActions != null) shareActions.sharePdf(stmtCard)
                        else documentAction?.invoke("share", shareTitle(), statementText())
                    }, variant = OyoButtonVariant.Outline, modifier = Modifier.weight(1f)) {
                        Glyph("share", OyoCss.primaryDeep, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة PDF", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val wa = oyoWhatsAppPhone(contact.phone)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(onClick = {
                    if (shareActions != null) shareActions.sendWhatsApp(contact.phone, stmtMsg, stmtCard)
                    else if (wa.isNotEmpty()) uriHandler.openUri("https://wa.me/$wa?text=" + oyoUrlEncode(stmtMsg))
                }, variant = OyoButtonVariant.Outline, enabled = wa.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Glyph("share", OyoCss.success, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("واتساب", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                BigButton(onClick = {
                    if (shareActions != null) shareActions.sendSms(contact.phone, stmtMsg)
                    else if (wa.isNotEmpty()) uriHandler.openUri("sms:$wa?body=" + oyoUrlEncode(stmtMsg))
                }, variant = OyoButtonVariant.Outline, enabled = wa.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Glyph("doc", OyoCss.primary, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("رسالة", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (editing) ContactEditDialog(contact, repository) { editing = false }
}

/** OYO-CRM-01: rename or re-phone a party without touching its balance or history. */
@Composable
private fun ContactEditDialog(contact: Contact, repository: BusinessRepository, onClose: () -> Unit) {
    var name by remember(contact.id) { mutableStateOf(contact.name) }
    var phone by remember(contact.id) { mutableStateOf(contact.phone) }
    var message by remember(contact.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("تعديل بيانات الحساب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("يتغير الاسم ورقم الهاتف فقط. الرصيد والفواتير والسندات تبقى كما هي.",
                    fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                OyoFormField("الاسم", name, { name = it.take(120) })
                OyoFormField("رقم الهاتف", phone, { phone = it.take(30) })
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error, fontSize = 12.5.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                if (repository.updateContact(contact.id, name, phone)) onClose()
                else message = "تعذر الحفظ: الاسم مطلوب، أو الرقم مستخدم لحساب آخر."
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء") } },
    )
}

@Composable
private fun LedgerRow(row: ContactLedgerRow) {
    val amount = if (row.charge > 0L) row.charge else row.settle
    val incoming = row.charge > 0L
    Column(Modifier.fillMaxWidth().oyoCard(OyoRadius.cardShape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (incoming) OyoCss.primarySoft else OyoCss.successSoft),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(if (row.label.startsWith("سند")) "wallet" else "receipt",
                    if (incoming) OyoCss.primary else OyoCss.success, Modifier.size(17.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(row.label + " · " + row.reference, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(personalDate(row.timestamp), fontSize = 11.5.sp, color = OyoCss.mutedForeground)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text((if (incoming) "+ " else "- ") + amount.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = if (incoming) OyoCss.destructive else OyoCss.success)
                Text("الرصيد: ${row.balance.rials()}", fontSize = 11.5.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.End)
            }
        }
        if (row.note.isNotBlank()) {
            Text(row.note, fontSize = 12.sp, color = OyoCss.mutedForeground, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

