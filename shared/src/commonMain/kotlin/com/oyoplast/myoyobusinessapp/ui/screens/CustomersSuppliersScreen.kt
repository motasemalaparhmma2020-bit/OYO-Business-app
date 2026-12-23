package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius

@Composable
fun CustomersSuppliersScreen(repository: BusinessRepository, initialFilter: Int = 0, collectionMode: Boolean = true) {
    var nativeParty by remember { mutableStateOf<Contact?>(null) }
    var nativeVoucher by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showVoucherDialog by remember { mutableStateOf<Contact?>(null) }
    var selectedContact by remember { mutableStateOf<Contact?>(null) }

    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(Contact.ContactType.CUSTOMER) }
    var initialBalanceRials by remember { mutableStateOf("0") }
    var historyParty by remember { mutableStateOf<Contact?>(null) }

    var filter by remember(initialFilter) { mutableStateOf(initialFilter) }
    var query by remember { mutableStateOf("") }
    val allForFilter = repository.contacts.filter { c ->
        filter == 0 || (filter == 1) == (c.type == Contact.ContactType.CUSTOMER)
    }
    val visible = allForFilter.filter { c ->
        query.isBlank() || c.name.contains(query, true) || c.phone.contains(query)
    }
    val totalReceivables = runCatching {
        allForFilter.fold(0L) { acc, c -> checkedAdd(acc, c.balance) }
    }.getOrNull()
    val owingCount = allForFilter.count { it.balance > 0L }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OyoCss.background)
            .padding(horizontal = 16.dp),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
        ) {
            if (initialFilter != 0 && collectionMode) {
                item {
                    Heading(if (initialFilter == 1) "اختر العميل للتحصيل" else "اختر المورد للسداد")
                }
            }
            // Reference summary panel (customers.tsx:65-72).
            item {
                Panel(Modifier.fillMaxWidth()) {
                    if (filter == 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf(Contact.ContactType.CUSTOMER to "مستحقات العملاء", Contact.ContactType.SUPPLIER to "مستحقات الموردين").forEach { (kind, label) ->
                                val balance = runCatching { allForFilter.filter { it.type == kind }.fold(0L) { acc, c -> checkedAdd(acc,c.balance) } }.getOrNull()
                                Column(Modifier.weight(1f)) {
                                    Text(label, fontSize = 13.sp, color = OyoCss.mutedForeground)
                                    Text(balance?.rials() ?: "—", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                }
                            }
                        }
                    } else {
                        Text(if (filter == 1) "مستحقات العملاء" else "مستحقات الموردين", fontSize = 14.sp, color = OyoCss.mutedForeground)
                        Text(totalReceivables?.rials() ?: "—", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                    HorizontalDivider(color = OyoCss.border)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("عدد الحسابات", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            Text(allForFilter.size.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                        Box(Modifier.width(1.dp).height(38.dp).background(OyoCss.border))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("عليهم مستحقات", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            Text(owingCount.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                    }
                }
            }
            // Reference primary add button (customers.tsx:74).
            item {
                BigButton(onClick = {
                    type = if (filter == 2) Contact.ContactType.SUPPLIER else Contact.ContactType.CUSTOMER
                    error = null
                    showAddDialog = true
                }) {
                    Glyph("plus", OyoCss.primaryForeground, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (filter == 2) "إضافة مورد" else "إضافة عميل",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            // Reference rounded-2xl white search bar (customers.tsx:75-78).
            item {
                Row(
                    Modifier.fillMaxWidth().height(48.dp).oyoCard(OyoRadius.cardShape).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Glyph("search", OyoCss.mutedForeground, Modifier.size(20.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.take(100) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text("ابحث بالاسم أو رقم الهاتف...", fontSize = 14.sp, color = OyoCss.mutedForeground)
                                }
                                inner()
                            }
                        },
                    )
                }
            }
            if (initialFilter == 0) {
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("الكل", "العملاء", "الموردون").forEachIndexed { i, label ->
                            OyoChip(label, filter == i) { filter = i }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("قائمة الحسابات", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("النتائج: ${visible.size}", fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
            }
            if (visible.isEmpty()) {
                item {
                    EmptyState("لا توجد حسابات مطابقة", "أضف عميلاً أو مورداً أو غيّر كلمة البحث", "people")
                }
            } else {
                // Reference customer card (customers.tsx:89-93): 40dp primary-soft icon tile + text + chevronLeft.
                items(visible, key = { it.id }) { contact ->
                    val typeStr = if (contact.type == Contact.ContactType.CUSTOMER) "عميل" else "مورد"
                    Row(
                        Modifier.fillMaxWidth()
                            .oyoCard(OyoRadius.cardShape)
                            .clickable(role = Role.Button) { selectedContact = contact }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft),
                            contentAlignment = Alignment.Center) {
                            Glyph("people", OyoCss.primary, Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(contact.name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$typeStr · ${contact.phone.ifBlank { "لا يوجد رقم هاتف" }}",
                                fontSize = 12.sp, color = OyoCss.mutedForeground,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("رصيد مستحق", fontSize = 12.sp, color = OyoCss.mutedForeground)
                                Text(
                                    contact.balance.rials(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (contact.balance > 0L) OyoCss.destructive else OyoCss.success,
                                )
                            }
                        }
                        Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    // Reference detail bottom sheet (customers.tsx:100-111) wired to real voucher & debt engines.
    selectedContact?.let { contact ->
        val typeStr = if (contact.type == Contact.ContactType.CUSTOMER) "عميل" else "مورد"
        OyoSheet(onDismiss = { selectedContact = null }, title = contact.name) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("النوع", fontSize = 14.sp, color = OyoCss.mutedForeground)
                    Text(typeStr, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("رقم الهاتف", fontSize = 14.sp, color = OyoCss.mutedForeground)
                    Text(contact.phone.ifBlank { "غير مسجل" }, fontSize = 14.sp, color = OyoCss.foreground)
                }
                HorizontalDivider(color = OyoCss.border)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("رصيد مستحق", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text(
                        contact.balance.rials(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (contact.balance > 0L) OyoCss.destructive else OyoCss.success,
                    )
                }
                BigButton(
                    onClick = { error = null; showVoucherDialog = contact; selectedContact = null },
                    enabled = repository.baseContactBalance(contact.id) > 0,
                ) {
                    Text(
                        if (contact.type == Contact.ContactType.CUSTOMER) "سند قبض (تحصيل)" else "سند صرف (سداد)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton(
                        onClick = { historyParty = contact; selectedContact = null },
                        variant = OyoButtonVariant.Outline,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("السندات", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    if (repository.nativeDebts(contact.id).isNotEmpty()) {
                        BigButton(
                            onClick = { nativeParty = contact; selectedContact = null },
                            variant = OyoButtonVariant.Outline,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("ديون العملات", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("إضافة عميل أو مورد جديد") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth(), shape = OyoRadius.buttonShape)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, modifier = Modifier.fillMaxWidth(), shape = OyoRadius.buttonShape)
                    OutlinedTextField(value = initialBalanceRials, onValueChange = { initialBalanceRials = it }, label = { Text("الرصيد الافتتاحي (ريال)") }, modifier = Modifier.fillMaxWidth(), shape = OyoRadius.buttonShape)
                    error?.let { Text(it, color = OyoCss.destructive) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = type == Contact.ContactType.CUSTOMER, onClick = { type = Contact.ContactType.CUSTOMER })
                        Text("عميل")
                        Spacer(modifier = Modifier.width(16.dp))
                        RadioButton(selected = type == Contact.ContactType.SUPPLIER, onClick = { type = Contact.ContactType.SUPPLIER })
                        Text("مورد")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val balRials = initialBalanceRials.toLongOrNull()
                    if (name.isNotBlank() && balRials != null && balRials in 0L..(Long.MAX_VALUE / 100)) {
                        val success = repository.addContact(
                            Contact(
                                id = "c-${repository.contacts.size + 1}",
                                name = name,
                                phone = phone.trim(),
                                type = type,
                                balance = balRials * 100,
                            ),
                        )
                        if (!success) { error = "تعذر حفظ الحساب أو ترحيل الرصيد الافتتاحي."; return@Button }
                        error = null
                        showAddDialog = false
                        name = ""; phone = ""; initialBalanceRials = "0"
                    } else { error = "أدخل الاسم ورصيداً افتتاحياً صحيحاً." }
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") }
            },
        )
    }

    nativeParty?.let { party ->
        AlertDialog(onDismissRequest = { nativeParty = null }, title = { Text("ديون العملات — " + party.name) }, text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                repository.nativeDebts(party.id).forEach { d ->
                    Text(d.invoice.id + " • " + repository.currencyCatalog.nativeMoney(d.terms.code, d.native), fontWeight = FontWeight.Bold)
                    TextButton({ nativeParty = null; nativeVoucher = d.invoice.id }) { Text("تسوية الفاتورة") }
                    HorizontalDivider(color = OyoCss.border)
                }
            }
        }, confirmButton = { TextButton({ nativeParty = null }) { Text("إغلاق") } })
    }
    nativeVoucher?.let { NativeDebtVoucherEditor(repository, it) { nativeVoucher = null } }
    showVoucherDialog?.let { contact ->
        BusinessVoucherEditor(repository, contact) { showVoucherDialog = null }
    }
    historyParty?.let { contact ->
        AlertDialog(onDismissRequest = { historyParty = null }, title = { Text("سندات " + contact.name) }, text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val old = repository.vouchers.filter { it.contactId == contact.id }
                val fx = repository.currencyCash.movements.filter { it.settlement?.partyId == contact.id }
                if (old.isEmpty() && fx.isEmpty()) Text("لا توجد سندات محفوظة.")
                old.asReversed().forEach { v ->
                    Text((if (v.type == Voucher.VoucherType.RECEIPT) "سند قبض" else "سند صرف") + " • " + v.amount.rials(), fontWeight = FontWeight.Bold)
                    Text(v.id + " • " + personalDate(v.timestamp), fontSize = 12.sp)
                    if (v.notes.isNotBlank()) Text(v.notes)
                    HorizontalDivider(color = OyoCss.border)
                }
                fx.asReversed().forEach { CurrencyVoucherLine(repository.currencyCatalog, "YER", it); HorizontalDivider(color = OyoCss.border) }
            }
        }, confirmButton = { TextButton({ historyParty = null }) { Text("إغلاق") } })
    }
}

