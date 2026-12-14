package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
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
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun CustomersSuppliersScreen(repository: BusinessRepository) {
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "العملاء والموردين والديون",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F2937)
            )
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("+ إضافة عميل / مورد", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (repository.contacts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا يوجد عملاء أو موردون مسجلون.", color = Color(0xFF6B7280))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(repository.contacts) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(contact.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                val typeStr = if (contact.type == Contact.ContactType.CUSTOMER) "عميل" else "مورد"
                                Text("النوع: $typeStr | الهاتف: ${contact.phone}", fontSize = 12.sp, color = Color(0xFF6B7280))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "الرصيد: ${contact.balance.toFormattedMoney()}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (contact.balance >= 0) OyoPrimary else Color(0xFFFF4D4F),
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { showVoucherDialog = contact },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF52C41A)),
                                    modifier = Modifier.height(30.dp),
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("حساب القبض أو الصرف")
                    FundsAccount.entries.forEach { option ->
                        FilterChip(funds == option, { funds = option }, label = { Text(option.title) })
                    }
                    Text("الرصيد: " + repository.fundsBalance(funds).toFormattedMoney())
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
