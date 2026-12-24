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
import androidx.compose.runtime.getValue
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
import kotlinx.serialization.json.JsonObject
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
    val amount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val canSell = role != "observer"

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
                Text("هذا حساب عمل تابع لمحل $ownerName. كل بيع ترسله يصل للمالك باسمك في التطبيق.",
                    fontSize = 12.5.sp, color = OyoCss.primaryDeep)
            }
        }
        if (canSell) {
            Panel(Modifier.fillMaxWidth()) {
                Text("بيع سريع", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                OutlinedTextField(amountText, { amountText = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                    Modifier.fillMaxWidth(), label = { Text("مبلغ البيع (ريال)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(note, { note = it.take(120) }, Modifier.fillMaxWidth(),
                    label = { Text("تفاصيل مختصرة (اختياري)") }, singleLine = true)
                BigButton(onClick = {
                    if (busy) return@BigButton
                    if (amount <= 0L) { error = "أدخل مبلغ البيع."; return@BigButton }
                    busy = true; error = ""; message = ""
                    scope.launch {
                        try {
                            api(call, req("staffSale") {
                                put("owner", ownerId); put("amount", amount.toString()); put("items", note.trim())
                            })
                            message = "تم إرسال البيع بمبلغ ${amount.rials()} إلى $ownerName."
                            amountText = ""; note = ""
                        } catch (e: CancellationException) { throw e }
                        catch (e: ExchangeException) { error = e.message.orEmpty().ifBlank { "تعذر إرسال البيع." } }
                        catch (_: Exception) { error = "تعذر الاتصال. تحقق من الإنترنت." }
                        finally { busy = false }
                    }
                }, enabled = !busy) { Text("إرسال البيع للمالك", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (message.isNotBlank()) Text(message, color = OyoCss.success, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Panel(Modifier.fillMaxWidth()) {
                Text("صلاحيتك للمراجعة فقط — لا يمكنك تسجيل بيع.", fontSize = 13.sp, color = OyoCss.mutedForeground)
            }
        }
    }
}
