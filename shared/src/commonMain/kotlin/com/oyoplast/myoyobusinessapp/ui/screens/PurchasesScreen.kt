package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius

@Composable
fun PurchasesScreen(repository: BusinessRepository, contacts: (() -> Unit)? = null, inventory: (() -> Unit)? = null) {
    var multi by remember { mutableStateOf(false) }
    if (multi) { MultiCurrencyInvoiceScreen(repository, false, { multi = false }); return }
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
            .background(OyoCss.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BigButton(onClick = { multi = true }, variant = OyoButtonVariant.Outline) {
            Glyph("coins", OyoCss.primary, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("فاتورة مشتريات متعددة العملات", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (suppliers.isEmpty() && contacts != null) {
            Panel(Modifier.fillMaxWidth()) { MenuRow("إضافة مورد", "person", contacts) }
        }
        if (repository.products.isEmpty() && inventory != null) {
            Panel(Modifier.fillMaxWidth()) { MenuRow("إضافة صنف للمخزون", "box", inventory) }
        }
        Panel(modifier = Modifier.fillMaxWidth()) {
            Text("تسجيل فاتورة شراء بضائع", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = OyoCss.foreground)

            if (suppliers.isEmpty()) {
                Text("الرجاء إضافة مورد أولاً من قسم العملاء والموردين.", fontSize = 13.sp, color = OyoCss.destructive)
            } else {
                Text("اختر المورد", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    suppliers.forEach { sup ->
                        OyoChip(sup.name, sup.id == selectedSupplierId) { selectedSupplierId = sup.id }
                    }
                }
            }

            if (repository.products.isEmpty()) {
                Text("أضف صنفًا إلى المخزون أولًا", fontSize = 13.sp, color = OyoCss.mutedForeground)
            } else {
                Text("اختر الصنف", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repository.products.forEach { prod ->
                        OyoChip(prod.name, prod.id == selectedProductId) {
                            selectedProductId = prod.id
                            priceText.value = (prod.buyPrice / 100).toString()
                        }
                    }
                }
            }

            OutlinedTextField(
                value = quantityText.value,
                onValueChange = { quantityText.value = it },
                label = { Text("الكمية المشتراة") },
                shape = OyoRadius.buttonShape,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = priceText.value,
                onValueChange = { priceText.value = it },
                label = { Text("سعر الشراء للوحدة (ريال)") },
                shape = OyoRadius.buttonShape,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = paidText,
                onValueChange = { paidText = it },
                modifier = Modifier.fillMaxWidth(),
                shape = OyoRadius.buttonShape,
                label = { Text("المدفوع (ريال) — صفر للشراء الآجل") },
                singleLine = true,
            )
            Text("حساب الدفع", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FundsAccount.entries.forEach { option ->
                    OyoChip(option.title, funds == option) { funds = option }
                }
            }
            Text("رصيد حساب الدفع: " + repository.fundsBalance(funds).rials(), fontSize = 13.sp, color = OyoCss.mutedForeground)
            Spacer(Modifier.height(4.dp))
            BigButton(
                enabled = suppliers.isNotEmpty() && repository.products.isNotEmpty(),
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
                            message = "قيمة الفاتورة تتجاوز الحد المسموح."; return@BigButton
                        }
                        val total = rawTotal.toLong()
                        val item = InvoiceItem(product.id, product.name, qty, unitPriceMinor, total)
                        val success = repository.processPurchase(
                            supplierId = supplier.id,
                            supplierName = supplier.name,
                            items = listOf(item),
                            paidAmount = paidRials * 100L,
                            funds = funds,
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
            ) {
                Glyph("check", OyoCss.primaryForeground, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("إتمام الشراء وإضافة للمخزون", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            message?.let {
                OyoPill(it, if (it.contains("نجاح")) OyoTone.Success else OyoTone.Danger, if (it.contains("نجاح")) "check" else "warning")
            }
        }
    }
}

