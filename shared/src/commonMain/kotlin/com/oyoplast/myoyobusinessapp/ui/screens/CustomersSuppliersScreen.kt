package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun CustomersSuppliersScreen(repository: BusinessRepository, initialFilter:Int=0) {
    var nativeParty by remember{mutableStateOf<Contact?>(null)}
    var nativeVoucher by remember{mutableStateOf<String?>(null)}
    var showAddDialog by remember { mutableStateOf(false) }
    var showVoucherDialog by remember { mutableStateOf<Contact?>(null) }

    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(Contact.ContactType.CUSTOMER) }
    var initialBalanceRials by remember { mutableStateOf("0") }

    var historyParty by remember { mutableStateOf<Contact?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
            .padding(16.dp)
    ) {
        var filter by remember(initialFilter) { mutableStateOf(initialFilter) }
        if(initialFilter!=0) {
            Heading(if(initialFilter==1)"اختر العميل للتحصيل" else "اختر المورد للسداد")
            Spacer(Modifier.height(10.dp))
        }
        var query by remember { mutableStateOf("") }
        val visible=repository.contacts.filter { c ->
            (filter==0 || (filter==1)==(c.type==Contact.ContactType.CUSTOMER)) &&
                (c.name.contains(query,true) || c.phone.contains(query))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(query,{query=it.take(100)},Modifier.weight(1f),label={Text("اسم أو رقم هاتف")},singleLine=true)
            Button({type=if(filter==2)Contact.ContactType.SUPPLIER else Contact.ContactType.CUSTOMER
                error=null;showAddDialog=true}){Text("إضافة")}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            if(initialFilter==0)listOf("الكل","العملاء","الموردون").forEachIndexed{i,label->FilterChip(filter==i,{filter=i},label={Text(label)})}
        }
        Spacer(Modifier.height(8.dp))
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (visible.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد حسابات مطابقة.", color = Color(0xFF6B7280))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible,key={it.id}) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(contact.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                val typeStr = if (contact.type == Contact.ContactType.CUSTOMER) "عميل" else "مورد"
                                Text("النوع: $typeStr | الهاتف: ${contact.phone}", fontSize = 12.sp, color = Color(0xFF6B7280))
                            }
                            Column(Modifier.weight(1f),horizontalAlignment = Alignment.End) {
                                Text(
                                    "القيمة الدفترية: ${contact.balance.rials()}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (contact.balance >= 0) OyoPrimary else Color(0xFFFF4D4F),
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { error=null;showVoucherDialog = contact },
                                    enabled=repository.baseContactBalance(contact.id)>0,
                                    colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                                    modifier = Modifier.heightIn(min=44.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(if (contact.type == Contact.ContactType.CUSTOMER) "سند قبض (تحصيل)" else "سند صرف (سداد)", fontSize = 11.sp, color = Color.White)
                                }
                                if(repository.nativeDebts(contact.id).isNotEmpty())TextButton({nativeParty=contact}){Text("ديون العملات",fontSize=11.sp)}
                                TextButton({historyParty=contact}){Text("السندات",fontSize=11.sp)}
                            }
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
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = initialBalanceRials, onValueChange = { initialBalanceRials = it }, label = { Text("الرصيد الافتتاحي (ريال)") }, modifier = Modifier.fillMaxWidth())

                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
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
                                balance = balRials * 100
                            )
                        )
                        if (!success) { error = "تعذر حفظ الحساب أو ترحيل الرصيد الافتتاحي."; return@Button }
                        error = null
                        showAddDialog = false
                        name = ""; phone = ""; initialBalanceRials = "0"
                    } else { error = "أدخل الاسم ورصيداً افتتاحياً صحيحاً." }
                }) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    nativeParty?.let{party->
        AlertDialog(onDismissRequest={nativeParty=null},title={Text("ديون العملات — "+party.name)},text={
            Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())){
                repository.nativeDebts(party.id).forEach{d->
                    Text(d.invoice.id+" • "+repository.currencyCatalog.nativeMoney(d.terms.code,d.native),fontWeight=FontWeight.Bold)
                    TextButton({nativeParty=null;nativeVoucher=d.invoice.id}){Text("تسوية الفاتورة")}
                    HorizontalDivider()
                }
            }
        },confirmButton={TextButton({nativeParty=null}){Text("إغلاق")}})
    }
    nativeVoucher?.let{NativeDebtVoucherEditor(repository,it){nativeVoucher=null}}
    showVoucherDialog?.let { contact ->
        BusinessVoucherEditor(repository,contact){showVoucherDialog=null}
    }
    historyParty?.let { contact ->
        AlertDialog(onDismissRequest={historyParty=null},title={Text("سندات "+contact.name)},text={
            Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                val old=repository.vouchers.filter{it.contactId==contact.id}
                val fx=repository.currencyCash.movements.filter{it.settlement?.partyId==contact.id}
                if(old.isEmpty()&&fx.isEmpty())Text("لا توجد سندات محفوظة.")
                old.asReversed().forEach{v->
                    Text((if(v.type==Voucher.VoucherType.RECEIPT)"سند قبض" else "سند صرف")+" • "+v.amount.rials(),fontWeight=FontWeight.Bold)
                    Text(v.id+" • "+com.oyoplast.myoyobusinessapp.data.personalDate(v.timestamp),fontSize=12.sp)
                    if(v.notes.isNotBlank())Text(v.notes)
                    HorizontalDivider()
                }
                fx.asReversed().forEach{CurrencyVoucherLine(repository.currencyCatalog,"YER",it);HorizontalDivider()}
            }
        },confirmButton={TextButton({historyParty=null}){Text("إغلاق")}})
    }
}

