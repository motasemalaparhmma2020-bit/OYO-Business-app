package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.ExchangeException
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

internal data class SupportTicket(val id: String, val subject: String, val status: String, val last: String)
internal data class SupportMessage(val sender: String, val body: String)

/** تبويب «الدعم» داخل التطبيق: محادثات موثقة مع فريق الدعم. */
@Composable
internal fun SupportScreen(call: (suspend (String) -> String)? = null) {
    var view by remember { mutableStateOf("list") }
    var ticketId by remember { mutableStateOf("") }
    var tickets by remember { mutableStateOf<List<SupportTicket>>(emptyList()) }
    var messages by remember { mutableStateOf<List<SupportMessage>>(emptyList()) }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun loadTickets() {
        if (call == null) return
        scope.launch {
            try {
                val arr = api(call, req("supportTickets")) as? JsonArray ?: return@launch
                tickets = arr.map { e ->
                    val o = e as JsonObject
                    SupportTicket(o.str("id"), o.str("subject"), o.str("status"), o.str("last"))
                }
            } catch (_: Exception) {}
        }
    }
    fun loadMessages(id: String) {
        if (call == null) return
        scope.launch {
            try {
                val arr = api(call, req("supportMessages") { put("id", id) }) as? JsonArray ?: return@launch
                messages = arr.map { e ->
                    val o = e as JsonObject
                    SupportMessage(o.str("sender"), o.str("body"))
                }
            } catch (_: Exception) {}
        }
    }
    LaunchedEffect(Unit) { loadTickets() }

    when (view) {
        "chat" -> ChatView(ticketId, subject, messages, body, onBody = { body = it }, busy = busy, error = error,
            onBack = { view = "list"; messages = emptyList() }, onSend = {
                if (call == null || body.isBlank()) return@ChatView
                scope.launch {
                    busy = true; error = ""
                    try {
                        api(call, req("supportSend") { put("id", ticketId); put("body", body) })
                        body = ""
                        loadMessages(ticketId)
                    } catch (e: ExchangeException) { error = e.message ?: "تعذر الإرسال" }
                    catch (_: Exception) { error = "لا يوجد اتصال الآن" }
                    finally { busy = false }
                }
            })
        else -> TicketList(tickets, subject, onSubject = { subject = it }, body, onBody = { body = it },
            busy = busy, error = error, onOpen = { t -> ticketId = t.id; subject = t.subject; view = "chat"; loadMessages(t.id) },
            onNew = {
                if (call == null || subject.isBlank() || body.isBlank()) return@TicketList
                scope.launch {
                    busy = true; error = ""
                    try {
                        val res = api(call, req("supportOpen") { put("subject", subject); put("body", body) }) as JsonObject
                        ticketId = res.str("id"); view = "chat"; loadMessages(ticketId); loadTickets()
                    } catch (e: ExchangeException) { error = e.message ?: "تعذر الإنشاء" }
                    catch (_: Exception) { error = "لا يوجد اتصال الآن" }
                    finally { busy = false }
                }
            })
    }
}

@Composable
private fun TicketList(tickets: List<SupportTicket>, subject: String, onSubject: (String) -> Unit,
                       body: String, onBody: (String) -> Unit, busy: Boolean, error: String,
                       onOpen: (SupportTicket) -> Unit, onNew: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph("support", OyoCss.primary, Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("الدعم", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("داخل التطبيق فقط — محادثاتك موثقة", fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
                Box(Modifier.size(44.dp).clip(CircleShape).background(OyoCss.primary).oyoTap(onClick = onNew), contentAlignment = Alignment.Center) {
                    Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                }
            }
        }
        item {
            Panel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("محادثة جديدة", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    BasicTextField(subject, onSubject, singleLine = true,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(OyoCss.background)
                            .border(1.5.dp, OyoCss.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                        textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
                        decorationBox = { inner -> if (subject.isEmpty()) Text("الموضوع", fontSize = 14.sp, color = OyoCss.mutedForeground); inner() })
                    BasicTextField(body, onBody, singleLine = false,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(OyoCss.background)
                            .border(1.5.dp, OyoCss.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                        textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
                        decorationBox = { inner -> if (body.isEmpty()) Text("اكتب رسالتك...", fontSize = 14.sp, color = OyoCss.mutedForeground); inner() })
                    if (error.isNotBlank()) Text(error, fontSize = 12.sp, color = OyoCss.destructive)
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (busy) OyoCss.mutedForeground else OyoCss.primary)
                        .oyoTap(onClick = { if (!busy) onNew() }).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(if (busy) "جارٍ الإرسال..." else "بدء محادثة", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                    }
                }
            }
        }
        if (tickets.isEmpty()) item { EmptyState("لا توجد محادثات بعد", "ابدأ محادثة جديدة من الأعلى", "support") }
        items(tickets, key = { it.id }) { t ->
            Panel(Modifier.fillMaxWidth().oyoTap(onClick = { onOpen(t) })) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(t.subject, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                        Text(if (t.status == "closed") "مغلقة" else "مفتوحة", fontSize = 11.sp, color = if (t.status == "closed") OyoCss.mutedForeground else OyoCss.success)
                    }
                    Text(t.last.ifBlank { "—" }, fontSize = 12.5.sp, color = OyoCss.mutedForeground, maxLines = 1)
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ChatView(ticketId: String, subject: String, messages: List<SupportMessage>, body: String,
                     onBody: (String) -> Unit, busy: Boolean, error: String, onBack: () -> Unit, onSend: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(OyoCss.primarySoft).oyoTap(onClick = onBack), contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.primary, Modifier.size(18.dp))
            }
            Text(subject, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages) { m ->
                val me = m.sender == "client"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (me) Arrangement.Start else Arrangement.End) {
                    Box(Modifier.fillMaxWidth(0.75f).clip(RoundedCornerShape(12.dp))
                        .background(if (me) OyoCss.primary else Color(0xFFEEF2F8)).padding(10.dp)) {
                        Text(m.body, fontSize = 13.5.sp, color = if (me) OyoCss.primaryForeground else OyoCss.foreground)
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, fontSize = 12.sp, color = OyoCss.destructive)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(body, onBody, singleLine = true,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(OyoCss.background)
                    .border(1.5.dp, OyoCss.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
                decorationBox = { inner -> if (body.isEmpty()) Text("اكتب رسالتك...", fontSize = 14.sp, color = OyoCss.mutedForeground); inner() })
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (busy) OyoCss.mutedForeground else OyoCss.primary)
                .oyoTap(onClick = { if (!busy) onSend() }).padding(horizontal = 16.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text(if (busy) "..." else "إرسال", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
            }
        }
    }
}
