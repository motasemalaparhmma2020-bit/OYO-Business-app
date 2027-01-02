package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable
fun PosScreen(repository: BusinessRepository, onBack: (() -> Unit)? = null, onCart: (Boolean) -> Unit = {}) {
    var multi by remember{mutableStateOf(false)}
    var quickCart by remember{mutableStateOf(false)}
    if(multi)MultiCurrencyInvoiceScreen(repository,true,{multi=false},onCart)
    else BoxWithConstraints(Modifier.fillMaxSize()){
        val cartState:(Boolean)->Unit={quickCart=it;onCart(it)}
        if(maxWidth<600.dp)MobilePosScreen(repository,cartState,onBack,{multi=true})else WidePosScreen(repository,cartState)
    }
}

@Composable
private fun WidePosScreen(repository: BusinessRepository, onCart: (Boolean) -> Unit = {}) {
    val cartItems = remember { mutableStateListOf<InvoiceItem>() }
    val hasItems = cartItems.isNotEmpty()
    SideEffect { onCart(hasItems) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedContactId by remember { mutableStateOf<String?>(null) }
    var discountText by remember { mutableStateOf("0") }
    var checkoutMessage by remember { mutableStateOf<String?>(null) }
    var isCreditSale by remember { mutableStateOf(false) }

    val filteredProducts = repository.products.filter {
        it.name.contains(searchQuery, ignoreCase = true) || it.barcode.contains(searchQuery)
    }

    val totalBeforeDiscount = cartItems.sumOf { it.total }
    val discount = (discountText.toLongOrNull() ?: 0L) * 100 // Convert to minor units
    // OYO-TAX-02: the checkout amount is the posted total (VAT included), not subtotal - discount.
    val salePreview = repository.previewSaleTotals(cartItems.toList(), discount)
    val totalAmount = salePreview?.total ?: 0L
    val saleTax = salePreview?.tax ?: 0L

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(OyoCss.background)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left Column: Catalog & Search
        Column(
            modifier = Modifier
                .weight(1.6f)
                .fillMaxHeight()
        ) {
            Text(
                text = "نقطة البيع (POS)",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = OyoCss.foreground
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("بحث بالاسم أو الباركود...") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (repository.products.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد منتجات. أضف منتجات من قسم المخزون.", color = OyoCss.mutedForeground)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredProducts) { product ->
                        ProductPosCard(product.copy(stockQuantity = repository.warehouseQuantity(product.id, "MAIN"))) {
                            val available = repository.warehouseQuantity(product.id, "MAIN")
                            val next = (cartItems.find { it.productId == product.id }?.quantity ?: 0.0) + 1.0
                            if (next > available || product.sellPrice <= 0L || next > (Long.MAX_VALUE / product.sellPrice).toDouble()) {
                                checkoutMessage = "الكمية غير متاحة في المخزن الرئيسي أو السعر غير صالح."
                                return@ProductPosCard
                            }
                            val existingIndex = cartItems.indexOfFirst { it.productId == product.id }
                            if (existingIndex != -1) {
                                val existing = cartItems[existingIndex]
                                val newQty = existing.quantity + 1.0
                                cartItems[existingIndex] = existing.copy(
                                    quantity = newQty,
                                    total = (newQty * product.sellPrice).toLong()
                                )
                            } else {
                                cartItems.add(
                                    InvoiceItem(
                                        productId = product.id,
                                        productName = product.name,
                                        quantity = 1.0,
                                        unitPrice = product.sellPrice,
                                        total = product.sellPrice
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Right Column: Cart & Checkout
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Text(
                    text = "سلة المبيعات",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = OyoCss.foreground
                )
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cartItems) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.productName, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Text("${item.quantity} × ${item.unitPrice.toFormattedMoney()}", fontSize = 12.sp, color = OyoCss.mutedForeground)
                            }
                            Text(item.total.toFormattedMoney(), fontWeight = FontWeight.Bold, color = OyoPrimary, fontSize = 14.sp)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                OutlinedTextField(
                    value = discountText,
                    onValueChange = { discountText = it },
                    label = { Text("قيمة الخصم (ريال)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("نوع البيع:", fontSize = 14.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !isCreditSale, onClick = { isCreditSale = false })
                        Text("نقدي", fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        RadioButton(selected = isCreditSale, onClick = { isCreditSale = true })
                        Text("آجل", fontSize = 13.sp)
                    }
                }

                if (isCreditSale) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val customers = repository.contacts.filter { it.type == Contact.ContactType.CUSTOMER }
                    if (customers.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            customers.forEach { c ->
                                Button(
                                    onClick = { selectedContactId = c.id },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedContactId == c.id) OyoPrimary else Color(0xFFE5E7EB)
                                    ),
                                    contentPadding = PaddingValues(4.dp)
                                ) {
                                    Text(c.name, fontSize = 11.sp, color = if (selectedContactId == c.id) Color.White else Color.Black)
                                }
                            }
                        }
                    } else {
                        Text("لا يوجد عملاء. أضف عميلاً من قسم العملاء والموردين.", fontSize = 11.sp, color = OyoCss.destructive)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("الإجمالي النهائي:", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(totalAmount.toFormattedMoney(), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = OyoPrimary)
                }
                if (saleTax > 0L) Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("منها ضريبة القيمة المضافة:", fontSize = 13.sp)
                    Text(saleTax.toFormattedMoney(), fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (cartItems.isNotEmpty()) {
                            val paid = if (isCreditSale) 0L else totalAmount
                            val contactId = if (isCreditSale) selectedContactId else null
                            val contactName = if (contactId != null) repository.contacts.find { it.id == contactId }?.name else "عميل نقدي"

                            if (isCreditSale && contactId == null) {
                                checkoutMessage = "الرجاء اختيار العميل للبيع الآجل!"
                            } else {
                                val success = repository.processSale(
                                    contactId = contactId,
                                    contactName = contactName,
                                    items = cartItems.toList(),
                                    paidAmount = paid,
                                    discount = discount
                                )
                                if (success) {
                                    checkoutMessage = "تم إتمام الفاتورة وترحيل القيد المزدوج بنجاح!"
                                    cartItems.clear()
                                    discountText = "0"
                                } else {
                                    checkoutMessage = "فشل: كمية المخزون غير كافية أو خطأ محاسبي!"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OyoPrimary),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (isCreditSale) "إتمام البيع الآجل" else "إتمام البيع نقداً", fontSize = 16.sp, color = Color.White)
                }

                checkoutMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        msg,
                        color = if (msg.contains("نجاح")) OyoCss.success else OyoCss.destructive,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ProductPosCard(product: Product, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxWidth()
        ) {
            Text(product.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Spacer(modifier = Modifier.height(4.dp))
            Text("السعر: ${product.sellPrice.toFormattedMoney()}", fontSize = 13.sp, color = OyoPrimary)
            Text("المتاح: ${product.stockQuantity} ${product.unit}", fontSize = 12.sp, color = OyoCss.mutedForeground)
        }
    }
}

