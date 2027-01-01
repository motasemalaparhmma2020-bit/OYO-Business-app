package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.oyoPhone
import com.oyoplast.myoyobusinessapp.ui.platformPhoneContactPicker
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius

internal fun partyBalanceLabel(customer: Boolean, balance: Long?, plural: Boolean = false): String {
    val party = if (customer) if (plural) "العملاء" else "العميل" else if (plural) "الموردين" else "المورد"
    return when {
        balance == null -> "صافي حساب $party"
        balance == 0L -> if (plural) "صافي حساب $party" else "لا مستحقات"
        (balance > 0L) == customer -> "${if (plural) "صافي " else ""}لك على $party"
        else -> "${if (plural) "صافي " else ""}عليك ${if (plural && !customer) "للموردين" else if (plural) "للعملاء" else if (customer) "للعميل" else "للمورد"}"
    }
}

internal fun partyBalanceAmount(balance: Long?): String = balance?.rials()?.removePrefix("-") ?: "—"

@Composable
fun CustomersSuppliersScreen(repository: BusinessRepository, initialFilter: Int = 0, collectionMode: Boolean = true) {
    var nativeParty by remember { mutableStateOf<Contact?>(null) }
    var nativeVoucher by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showVoucherDialog by remember { mutableStateOf<Contact?>(null) }
    var accountContact by remember { mutableStateOf<Contact?>(null) }
    val lookupCall = postingReader()
    val contactPicker = platformPhoneContactPicker()
    var lookupState by remember { mutableStateOf("") }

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

    val listState = rememberLazyListState()
    val account = accountContact?.let { picked -> repository.contacts.firstOrNull { it.id == picked.id } ?: picked }
    if (account != null) {
        ContactAccountScreen(
            repository = repository, contact = account,
            onBack = { accountContact = null },
            onVoucher = { error = null; showVoucherDialog = account },
            onNativeDebts = { nativeParty = account },
        )
    } else Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OyoCss.background)
            .padding(horizontal = 16.dp),
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = listState,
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
                            listOf(Contact.ContactType.CUSTOMER, Contact.ContactType.SUPPLIER).forEach { kind ->
                                val balance = runCatching { allForFilter.filter { it.type == kind }.fold(0L) { acc, c -> checkedAdd(acc,c.balance) } }.getOrNull()
                                Column(Modifier.weight(1f)) {
                                    Text(partyBalanceLabel(kind == Contact.ContactType.CUSTOMER, balance, plural = true), fontSize = 13.sp, color = OyoCss.mutedForeground)
                                    Text(partyBalanceAmount(balance), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                                }
                            }
                        }
                    } else {
                        Text(partyBalanceLabel(filter == 1, totalReceivables, plural = true), fontSize = 14.sp, color = OyoCss.mutedForeground)
                        Text(partyBalanceAmount(totalReceivables), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                    HorizontalDivider(color = OyoCss.border)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("عدد الحسابات", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            Text(allForFilter.size.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                        Box(Modifier.width(1.dp).height(38.dp).background(OyoCss.border))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("أرصدة مستحقة", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            Text(owingCount.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        }
                    }
                }
            }
            item {
                OyoSearchField(query, { query = it.take(100) }, "ابحث بالاسم أو رقم الهاتف...") {
                    contactPicker?.let { pick ->
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(OyoCss.primarySoft)
                                .clickable(role = Role.Button) {
                                    pick { _, phonePicked ->
                                        val digits = phonePicked.filter { it.isDigit() }
                                        query = digits.takeLast(9)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Glyph("people", OyoCss.primary, Modifier.size(18.dp)) }
                    }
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
                            .clickable(role = Role.Button) { accountContact = contact }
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
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(partyBalanceLabel(contact.type == Contact.ContactType.CUSTOMER, contact.balance),
                                fontSize = 12.sp, color = OyoCss.mutedForeground)
                            Text(partyBalanceAmount(contact.balance),
                                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = if (contact.balance == 0L) OyoCss.mutedForeground else OyoCss.primaryDeep)
                        }
                        Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(20.dp))
                    }
                }
            }
        }
        BigButton(onClick = {
            type = if (filter == 2) Contact.ContactType.SUPPLIER else Contact.ContactType.CUSTOMER
            error = null
            showAddDialog = true
        }, modifier = Modifier.padding(bottom = 8.dp)) {
            Glyph("plus", OyoCss.primaryForeground, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(when (filter) {
                1 -> "إضافة عميل"
                2 -> "إضافة مورد"
                else -> "إضافة حساب"
            }, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (showAddDialog) {
        var showOpening by remember { mutableStateOf(initialBalanceRials != "0") }
        OyoSheet(onDismiss = { showAddDialog = false }, title = "إضافة حساب") {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton(onClick = { type = Contact.ContactType.CUSTOMER }, modifier = Modifier.weight(1f),
                        variant = if (type == Contact.ContactType.CUSTOMER) OyoButtonVariant.Primary else OyoButtonVariant.Outline) {
                        Text("عميل")
                    }
                    BigButton(onClick = { type = Contact.ContactType.SUPPLIER }, modifier = Modifier.weight(1f),
                        variant = if (type == Contact.ContactType.SUPPLIER) OyoButtonVariant.Primary else OyoButtonVariant.Outline) {
                        Text("مورد")
                    }
                }
                OyoFormField("الاسم", name, { name = it })
                OyoFormField("رقم الهاتف (اختياري)", phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) })
                contactPicker?.let { pick ->
                    TextButton(onClick = {
                        pick { pickedName, pickedPhone ->
                            val digits = pickedPhone.filter { it.isDigit() }
                            if (digits.isNotEmpty()) phone = if (digits.startsWith("967")) digits.drop(3).take(9) else digits.takeLast(9)
                            if (pickedName.isNotBlank() && name.isBlank()) name = pickedName.take(60)
                        }
                    }) { Text("اختيار الرقم من دليل الهاتف") }
                }
                LaunchedEffect(phone) {
                    lookupState = ""
                    val normalized = oyoPhone(phone)
                    if (normalized.isEmpty()) return@LaunchedEffect
                    delay(350)
                    runCatching {
                        val res = api(lookupCall, req("lookup") { put("phone", normalized) }) as JsonObject
                        val oyoName = res.str("name")
                        if (oyoName.isNotBlank() && name.isBlank()) name = oyoName.take(60)
                        lookupState = buildList {
                            add("مشترك في أويو: $oyoName")
                            res.str("shop_name").takeIf { it.isNotBlank() }?.let { add("المحل: $it") }
                            res.str("activity").takeIf { it.isNotBlank() }?.let { add("النشاط: $it") }
                            val place = listOf("governorate", "district", "azla", "area", "market")
                                .map { res.str(it) }.filter { it.isNotBlank() }.joinToString(" · ")
                            if (place.isNotBlank()) add(place)
                        }.joinToString("\n")
                    }.onFailure { lookupState = "لا يوجد مشترك في أويو بهذا الرقم، أو تعذر الاتصال بالدليل." }
                }
                if (lookupState.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Glyph("check", OyoCss.primaryStrong, Modifier.size(16.dp))
                        Text(lookupState, fontSize = 12.sp, color = OyoCss.primaryDeep, modifier = Modifier.weight(1f))
                    }
                }
                OyoPickerField("الرصيد الافتتاحي (اختياري)", if (showOpening) "إخفاء التفاصيل" else initialBalanceRials,
                    selected = showOpening) { showOpening = !showOpening }
                if (showOpening) {
                    OyoFormField("الرصيد الافتتاحي (ريال)", initialBalanceRials, { initialBalanceRials = it }, decimal = true)
                    Text(if (type == Contact.ContactType.CUSTOMER) "رصيد لك على العميل" else "رصيد عليك للمورد",
                        fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
                error?.let { Text(it, color = OyoCss.destructive) }
            }
            Spacer(Modifier.height(8.dp))
            BigButton(onClick = {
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
                    if (!success) { error = "تعذر حفظ الحساب أو ترحيل الرصيد الافتتاحي."; return@BigButton }
                    error = null
                    showAddDialog = false
                    name = ""; phone = ""; initialBalanceRials = "0"
                } else { error = "أدخل الاسم ورصيداً افتتاحياً صحيحاً." }
            }) { Text("حفظ الحساب", fontWeight = FontWeight.Bold) }
            TextButton(onClick = { showAddDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("إلغاء") }
        }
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


