package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private fun staffRoleLabel(role: String): String = when (role) {
    "cashier" -> "كاشير"
    "purchaser" -> "مسؤول مشتريات"
    "observer" -> "مراجع (قراءة فقط)"
    else -> role
}

/**
 * POS workspace of a delegated employee: opened as its own account next to the
 * employee's personal account and clearly carries the owner's name.
 * OYO-STAFF-03: the cashier sells from the owner's published catalog so the owner
 * can approve the sale as a real invoice with items, cost and stock movement.
 */
@Composable
internal fun StaffPosScreen(desk: JsonObject, onExit: () -> Unit) {
    val call = postingReader()
    val scope = rememberCoroutineScope()
    val shop = desk.str("shop").ifBlank { desk.str("name") }
    val ownerName = desk.str("name")
    val ownerId = desk.str("ownerId").ifBlank { desk["ownerid"]?.toString()?.trim('"').orEmpty() }
    val role = desk.str("role")
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var catalog by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    val cart = remember { mutableStateMapOf<String, Int>() }
    val amount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val canSell = role != "observer"
    val cartTotal = catalog.sumOf { product ->
        (product.str("price").toLongOrNull() ?: 0L) * (cart[product.str("id")] ?: 0).toLong()
    }
    val cartLines = cart.count { it.value > 0 }

    LaunchedEffect(ownerId) {
        if (ownerId.isBlank()) return@LaunchedEffect
        runCatching { api(call, req("staffCatalog") { put("owner", ownerId) }) as JsonObject }
            .getOrNull()?.let { response ->
                catalog = (response["products"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            }
    }

    fun sendSale(amountToSend: Long, payload: String) {
        if (busy) return
        if (amountToSend <= 0L) { error = "أضف صنفًا أو مبلغًا للبيع."; return }
        busy = true; error = ""; message = ""
        scope.launch {
            try {
                val saleId = "st-" + ownerId.takeLast(4) + "-" + amountToSend + "-" + cartLines + "-" +
                    kotlin.random.Random.nextLong(100_000L, 1_000_000L)
                api(call, req("staffSale") {
                    put("owner", ownerId); put("id", saleId)
                    put("amount", amountToSend.toString()); put("items", payload)
                })
                message = "تم إرسال البيع بمبلغ ${amountToSend.rials()} إلى $ownerName — بانتظار الاعتماد."
                amountText = ""; note = ""; cart.clear()
            } catch (e: CancellationException) { throw e }
            catch (e: ExchangeException) { error = e.message.orEmpty().ifBlank { "تعذر إرسال البيع." } }
            catch (_: Exception) { error = "تعذر الاتصال. تحقق من الإنترنت." }
            finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onExit), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("نقطة البيع — $shop", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1)
                Text("المالك: $ownerName · دورك: ${staffRoleLabel(role)}", fontSize = 12.5.sp, color = OyoCss.mutedForeground, maxLines = 1)
            }
        }
        Panel(Modifier.fillMaxWidth(), color = OyoCss.primarySoft) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph("shield", OyoCss.primaryStrong, Modifier.size(18.dp))
                Text("هذا حساب عمل تابع لمحل $ownerName. كل بيع ترسله يصل للمالك باسمك في التطبيق ليعتمده.",
                    fontSize = 12.5.sp, color = OyoCss.primaryDeep)
            }
        }
        if (!canSell) {
            Panel(Modifier.fillMaxWidth()) {
                Text("صلاحيتك للمراجعة فقط — لا يمكنك تسجيل بيع.", fontSize = 13.sp, color = OyoCss.mutedForeground)
            }
        } else {
            if (catalog.isNotEmpty()) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("أصناف المحل (${catalog.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    OutlinedTextField(query, { query = it.take(60) }, Modifier.fillMaxWidth(),
                        label = { Text("ابحث عن صنف") }, singleLine = true)
                    val shown = catalog.filter { query.isBlank() || it.str("name").contains(query.trim(), ignoreCase = true) }.take(40)
                    if (shown.isEmpty()) Text("لا يوجد صنف بهذا الاسم.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    shown.forEach { product ->
                        val id = product.str("id")
                        val price = product.str("price").toLongOrNull() ?: 0L
                        val qty = cart[id] ?: 0
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(product.str("name"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    color = OyoCss.foreground, maxLines = 1)
                                Text(price.rials() + " · متاح " + product.str("stock"), fontSize = 11.5.sp,
                                    color = OyoCss.mutedForeground)
                            }
                            Box(Modifier.size(34.dp).clip(CircleShape).background(OyoCss.secondary).oyoTap(onClick = {
                                if (qty <= 1) cart.remove(id) else cart[id] = qty - 1
                            }), contentAlignment = Alignment.Center) { Glyph("close", OyoCss.foreground, Modifier.size(14.dp)) }
                            Text(qty.toString(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Box(Modifier.size(34.dp).clip(CircleShape).background(OyoCss.primarySoft).oyoTap(onClick = {
                                cart[id] = qty + 1
                            }), contentAlignment = Alignment.Center) { Glyph("plus", OyoCss.primary, Modifier.size(14.dp)) }
                        }
                    }
                }
                Panel(Modifier.fillMaxWidth()) {
                    Text("السلة (${cartLines} صنف)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("الإجمالي: ${cartTotal.rials()}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    BigButton(onClick = {
                        val items = buildJsonArray {
                            catalog.forEach { product ->
                                val id = product.str("id")
                                val qty = cart[id] ?: 0
                                if (qty > 0) add(buildJsonObject {
                                    put("id", id); put("name", product.str("name"))
                                    put("qty", qty.toString()); put("price", (product.str("price").toLongOrNull() ?: 0L).toString())
                                })
                            }
                        }.toString()
                        sendSale(cartTotal, items)
                    }, enabled = !busy && cartTotal > 0L) { Text("إرسال البيع للمالك", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            } else {
                Panel(Modifier.fillMaxWidth()) {
                    Text("بيع سريع", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    OutlinedTextField(amountText, { amountText = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                        Modifier.fillMaxWidth(), label = { Text("مبلغ البيع (ريال)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(note, { note = it.take(120) }, Modifier.fillMaxWidth(),
                        label = { Text("تفاصيل مختصرة (اختياري)") }, singleLine = true)
                    BigButton(onClick = { sendSale(amount, note.trim()) }, enabled = !busy) {
                        Text("إرسال البيع للمالك", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (message.isNotBlank()) Text(message, color = OyoCss.success, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
