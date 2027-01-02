@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.Quote
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-QUOTE-03 (B13): offers and purchase orders, accepted once into an invoice. */
@Composable
internal fun QuotesScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var cancelling by remember { mutableStateOf<Quote?>(null) }
    var cancelReason by remember { mutableStateOf("") }
    val quotes = repository.quotes.sortedByDescending { it.timestamp }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.oyoTap(onClick = onBack)) { Glyph("back", OyoCss.foreground, Modifier.height(22.dp)) }
            Spacer(Modifier.height(8.dp))
            Text("عروض الأسعار وأوامر الشراء", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                modifier = Modifier.padding(start = 8.dp))
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("العرض أو أمر الشراء لا يحرّك مخزونًا ولا مالًا. عند القبول يُنشأ قيد الفاتورة مرة واحدة فقط.",
                fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            Spacer(Modifier.height(8.dp))
            BigButton(onClick = { creating = true; message = "" }, modifier = Modifier.fillMaxWidth()) { Text("عرض / أمر شراء جديد") }
            if (message.isNotBlank()) Text(message, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp))
        }
        if (quotes.isEmpty()) {
            Panel(Modifier.fillMaxWidth()) { Text("لا توجد عروض بعد.", fontSize = 13.sp, color = OyoCss.mutedForeground) }
        }
        quotes.forEach { quote ->
            Panel(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text((if (quote.purchase) "أمر شراء " else "عرض سعر ") + quote.id, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    Text(when {
                        quote.acceptedAt != null -> "مقبول → فاتورة"
                        quote.cancelledReason.isNotBlank() -> "ملغى"
                        else -> "مفتوح"
                    }, fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                }
                Text((quote.contactName ?: "—") + " · " + personalDate(quote.timestamp), fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                quote.items.forEach { item ->
                    Text(item.productName + " × " + item.quantity + " = " + item.total.rials(), fontSize = 12.5.sp, color = OyoCss.foreground)
                }
                Text("الإجمالي: " + quote.totalAmount.rials(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                if (quote.notes.isNotBlank()) Text("ملاحظات: " + quote.notes, fontSize = 12.sp, color = OyoCss.mutedForeground)
                if (quote.cancelledReason.isNotBlank()) Text("سبب الإلغاء: " + quote.cancelledReason, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                if (quote.acceptedAt == null && quote.cancelledReason.isBlank()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            message = if (repository.convertQuote(quote.id)) "تم قبول العرض وإنشاء الفاتورة." else "رفض التحويل: تحقق من الكمية أو السعر أو الفرع."
                        }) { Text("قبول وتوليد فاتورة") }
                        TextButton(onClick = { cancelling = quote; cancelReason = "" }) { Text("إلغاء") }
                    }
                }
            }
        }
    }

    if (creating) QuoteDialog(repository) { saved -> message = saved; creating = false }

    cancelling?.let { quote ->
        AlertDialog(onDismissRequest = { cancelling = null }, title = { Text("إلغاء " + quote.id) },
            text = {
                OutlinedTextField(cancelReason, { cancelReason = it.take(120) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("سبب الإلغاء") })
            },
            confirmButton = {
                TextButton(enabled = cancelReason.isNotBlank(), onClick = {
                    message = if (repository.cancelQuote(quote.id, cancelReason)) "تم إلغاء العرض." else "رفض الإلغاء."
                    cancelling = null
                }) { Text("تأكيد") }
            },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text("رجوع") } })
    }
}

@Composable
private fun QuoteDialog(repository: BusinessRepository, onDone: (String) -> Unit) {
    var purchase by remember { mutableStateOf(false) }
    val parties = repository.contacts.filter { it.type == if (purchase) com.oyoplast.myoyobusinessapp.model.Contact.ContactType.SUPPLIER else com.oyoplast.myoyobusinessapp.model.Contact.ContactType.CUSTOMER }
    var partyId by remember { mutableStateOf<String?>(null) }
    var productId by remember { mutableStateOf<String?>(null) }
    var quantity by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }
    val products = repository.products
    AlertDialog(onDismissRequest = { onDone("") }, title = { Text("عرض / أمر شراء") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OyoChip("عرض سعر", !purchase) { purchase = false; partyId = null }
                    OyoChip("أمر شراء", purchase) { purchase = true; partyId = null }
                }
                Text("الطرف", fontSize = 12.sp, color = OyoCss.mutedForeground)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    parties.forEach { p -> OyoChip(p.name, partyId == p.id) { partyId = p.id } }
                }
                Text("الصنف", fontSize = 12.sp, color = OyoCss.mutedForeground)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.forEach { p -> OyoChip(p.name, productId == p.id) { productId = p.id } }
                }
                OutlinedTextField(quantity, { quantity = it.take(10) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("الكمية") })
                OutlinedTextField(notes, { notes = it.take(200) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("ملاحظات") })
            }
        },
        confirmButton = {
            TextButton(enabled = partyId != null && productId != null && quantity.toDoubleOrNull() != null, onClick = {
                val party = parties.firstOrNull { it.id == partyId }
                val product = products.firstOrNull { it.id == productId }
                val qty = quantity.toDoubleOrNull() ?: 0.0
                if (party == null || product == null || qty <= 0.0) { onDone("رفض: تحقق من الطرف والصنف والكمية."); return@TextButton }
                val price = if (purchase) product.buyPrice else product.sellPrice
                val item = InvoiceItem(product.id, product.name, qty, price, kotlin.math.round(qty * price).toLong())
                val ok = repository.createQuote(purchase, party.id, party.name, listOf(item), notes)
                onDone(if (ok) "تم حفظ المستند." else "رفض: تحقق من البيانات.")
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = { onDone("") }) { Text("إلغاء") } })
}
