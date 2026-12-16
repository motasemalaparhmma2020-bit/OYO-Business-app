package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun PurchasesScreen(repository: BusinessRepository, contacts:(()->Unit)?=null, inventory:(()->Unit)?=null) {
    var multi by remember{mutableStateOf(false)}
    if(multi){MultiCurrencyInvoiceScreen(repository,false,{multi=false});return}
    var selectedSupplierId by remember { mutableStateOf<String?>(null) }
    var selectedProductId by remember { mutableStateOf<String?>(null) }
    val quantityText = remember { mutableStateOf("") }
    val priceText = remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("0") }
    var funds by remember { mutableStateOf(FundsAccount.CASH) }
    var message by remember { mutableStateOf<String?>(null) }

    val suppliers = repository.contacts.filter { it.type == Contact.ContactType.SUPPLIER }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Button({multi=true},Modifier.fillMaxWidth()){Text("فاتورة مشتريات متعددة العملات")}
        if(suppliers.isEmpty() && contacts!=null) MenuRow("إضافة مورد","person",contacts)
        if(repository.products.isEmpty() && inventory!=null) MenuRow("إضافة صنف للمخزون","box",inventory)
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("تسجيل فاتورة شراء بضائع", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                if (suppliers.isEmpty()) {
                    Text("الرجاء إضافة مورد أولاً من قسم العملاء والموردين.", fontSize = 13.sp, color = Red)
                } else {
                    Text("اختر المورد:", fontSize = 13.sp, color = Color(0xFF6B7280))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suppliers.forEach { sup ->
                            val isSelected = sup.id == selectedSupplierId
                            Button(
                                onClick = { selectedSupplierId = sup.id },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isSelected) OyoPrimary else Color(0xFFE5E7EB))
                            ) {
                                Text(sup.name, color = if (isSelected) Color.White else Color.Black, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (repository.products.isEmpty()) Text("أضف صنفًا إلى المخزون أولًا",color=Muted)
                if (repository.products.isNotEmpty()) {
                    Text("اختر الصنف:", fontSize = 13.sp, color = Color(0xFF6B7280))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repository.products.forEach { prod ->
                            val isSelected = prod.id == selectedProductId
                            Button(
                                onClick = {
                                    selectedProductId = prod.id
                                    priceText.value = (prod.buyPrice / 100).toString()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isSelected) OyoPrimary else Color(0xFFE5E7EB))
                            ) {
                                Text(prod.name, color = if (isSelected) Color.White else Color.Black, fontSize = 12.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = quantityText.value,
                    onValueChange = { quantityText.value = it },
                    label = { Text("الكمية المشتراة") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = priceText.value,
                    onValueChange = { priceText.value = it },
                    label = { Text("سعر الشراء للوحدة (ريال)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(paidText, { paidText = it }, Modifier.fillMaxWidth(),
                    label = { Text("المدفوع (ريال) — صفر للشراء الآجل") }, singleLine = true)
                Text("حساب الدفع")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FundsAccount.entries.forEach { option ->
                        FilterChip(funds == option, { funds = option }, label = { Text(option.title) })
                    }
                }
                Text("رصيد حساب الدفع: " + repository.fundsBalance(funds).rials())
                Button(
                    enabled=suppliers.isNotEmpty() && repository.products.isNotEmpty(),
                    onClick = {
                        val qty = quantityText.value.toDoubleOrNull() ?: 0.0
                        val priceRials = priceText.value.toLongOrNull() ?: 0L
                        val product = repository.products.find { it.id == selectedProductId }
                        val supplier = repository.contacts.find { it.id == selectedSupplierId }

                        val paidRials = paidText.toLongOrNull()
                        if (qty.isFinite() && qty > 0 && priceRials in 1L..(Long.MAX_VALUE / 100L) &&
                            paidRials != null && paidRials in 0L..(Long.MAX_VALUE / 100L) && product != null && supplier != null) {
                            val unitPriceMinor = priceRials * 100
                            val rawTotal = qty * unitPriceMinor
                            if (!rawTotal.isFinite() || rawTotal >= Long.MAX_VALUE.toDouble()) {
                                message = "قيمة الفاتورة تتجاوز الحد المسموح."; return@Button
                            }
                            val total = rawTotal.toLong()
                            val item = InvoiceItem(product.id, product.name, qty, unitPriceMinor, total)
                            val success = repository.processPurchase(
                                supplierId = supplier.id,
                                supplierName = supplier.name,
                                items = listOf(item),
                                paidAmount = paidRials * 100L,
                                funds = funds
                            )
                            if (success) {
                                message = "تم تسجيل فاتورة الشراء وتحديث المخزون بنجاح!"
                                quantityText.value = ""; paidText = "0"
                            } else {
                                message = "فشل تسجيل الشراء: تحقق من الكمية والمبلغ ورصيد الدفع."
                            }
                        } else {
                            message = "الرجاء اختيار المورد والصنف وإدخال كمية وسعر صحيحين."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("إتمام الشراء وإضافة للمخزون", color = Color.White)
                }

                message?.let {
                    Text(it, color = if (it.contains("نجاح")) Green else Red, fontSize = 13.sp)
                }
            }
        }
    }
}

