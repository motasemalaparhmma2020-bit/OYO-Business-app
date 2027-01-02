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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.oyoPhone
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Employee entry with the credentials the owner issued (username + password + his own phone).
 * On success returns the desk so the caller opens the POS work account.
 */
@Composable
internal fun StaffLoginScreen(onExit: () -> Unit, onEntered: (JsonObject) -> Unit) {
    val call = postingReader()
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(OyoCss.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onExit), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("دخول موظف نقطة البيع", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("أدخل رقم هاتفك واسم المستخدم وكلمة المرور التي أعطاك إياها المالك.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            OutlinedTextField(phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15); error = "" },
                Modifier.fillMaxWidth(), label = { Text("رقم الهاتف") }, prefix = { Text("+967 ") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            OutlinedTextField(username, { username = it.filter { ch -> ch.isLetterOrDigit() || ch == '.' || ch == '_' }.take(32); error = "" },
                Modifier.fillMaxWidth(), label = { Text("اسم المستخدم") }, singleLine = true)
            OutlinedTextField(password, { password = it.take(64); error = "" }, Modifier.fillMaxWidth(),
                label = { Text("كلمة المرور") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            BigButton(onClick = {
                if (busy) return@BigButton
                val normalized = oyoPhone(phone)
                if (normalized.isEmpty()) { error = "أدخل رقم هاتف صحيحًا (9 أرقام تبدأ بـ 7)."; return@BigButton }
                if (username.isBlank() || password.length < 6) { error = "أدخل اسم المستخدم وكلمة المرور."; return@BigButton }
                busy = true; error = ""
                scope.launch {
                    try {
                        val res = api(call, req("staffLogin") {
                            put("username", username.trim()); put("password", password); put("phone", normalized)
                        }) as JsonObject
                        val owner = res["owner"] as? JsonObject
                        val desk = buildJsonObject {
                            put("ownerId", owner?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty())
                            put("name", owner?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty())
                            put("shop", owner?.get("shop")?.jsonPrimitive?.contentOrNull.orEmpty())
                            put("role", res["role"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        }
                        password = ""
                        onEntered(desk)
                    } catch (e: CancellationException) { throw e }
                    catch (e: ExchangeException) { error = e.message.orEmpty().ifBlank { "بيانات الدخول غير صحيحة." } }
                    catch (_: Exception) { error = "تعذر الاتصال. تحقق من الإنترنت." }
                    finally { busy = false }
                }
            }, enabled = !busy) { Text("دخول إلى نقطة البيع", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("إن لم تملك بيانات دخول، اطلبها من مالك المحل من شاشة «الموظفون والصلاحيات».",
            fontSize = 11.5.sp, color = OyoCss.mutedForeground)
    }
}
