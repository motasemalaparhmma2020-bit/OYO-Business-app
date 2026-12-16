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
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun CustomersSuppliersScreen(repository: BusinessRepository, initialFilter:Int=0) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showVoucherDialog by remember { mutableStateOf<Contact?>(null) }

    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(Contact.ContactType.CUSTOMER) }
    var initialBalanceRials by remember { mutableStateOf("0") }

    var voucherAmountRials by remember { mutableStateOf("") }
    var voucherNotes by remember { mutableStateOf("") }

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
                                    "الرصيد: ${contact.balance.rials()}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (contact.balance >= 0) OyoPrimary else Color(0xFFFF4D4F),
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { error=null;voucherAmountRials="";voucherNotes="";showVoucherDialog = contact },
                                    colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                                    modifier = Modifier.heightIn(min=44.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(if (contact.type == Contact.ContactType.CUSTOMER) "سند قبض (تحصيل)" else "سند صرف (سداد)", fontSize = 11.sp, color = Color.White)
                                }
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

    showVoucherDialog?.let { contact ->
        var funds by remember(contact.id) { mutableStateOf(FundsAccount.CASH) }
        AlertDialog(
            onDismissRequest = { showVoucherDialog = null },
            title = { Text(if (contact.type == Contact.ContactType.CUSTOMER) "سند قبض من العميل: ${contact.name}" else "سند صرف للمورد: ${contact.name}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("حساب القبض أو الصرف")
                    FundsAccount.entries.forEach { option ->
                        FilterChip(funds == option, { funds = option }, label = { Text(option.title) })
                    }
                    Text("الرصيد: " + repository.fundsBalance(funds).rials())
                    OutlinedTextField(value = voucherAmountRials, onValueChange = { voucherAmountRials = it }, label = { Text("المبلغ (ريال)") }, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedTextField(value = voucherNotes, onValueChange = { voucherNotes = it }, label = { Text("ملاحظات / البيان") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amountRials = voucherAmountRials.toLongOrNull() ?: 0L
                    if (amountRials in 1L..(Long.MAX_VALUE / 100)) {
                        val vType = if (contact.type == Contact.ContactType.CUSTOMER) Voucher.VoucherType.RECEIPT else Voucher.VoucherType.PAYMENT
                        val success = repository.addVoucher(
                            Voucher(
                                id = (10000 + repository.vouchers.size).toString(),
                                type = vType,
                                contactId = contact.id,
                                contactName = contact.name,
                                amount = amountRials * 100,
                                timestamp = 0L, // Repository assigns posting time
                                notes = voucherNotes
                            ), funds
                        )
                        if (!success) { error = "تعذر ترحيل السند: تحقق من الرصيد المستحق ورصيد حساب الدفع."; return@Button }
                        error = null
                        showVoucherDialog = null
                        voucherAmountRials = ""
                        voucherNotes = ""
                    } else { error = "أدخل مبلغاً صحيحاً وموجباً." }
                }) {
                    Text("ترحيل السند")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoucherDialog = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
