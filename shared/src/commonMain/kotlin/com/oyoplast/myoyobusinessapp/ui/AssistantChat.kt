package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*

private data class ChatLine(val fromUser: Boolean, val text: String)

/** Chat surface for the five local OYO agents. Works offline; no data leaves the device. */
@Composable
internal fun OyoAssistantChat(business: BusinessRepository, personal: PersonalRepository?,
    individual: Boolean, close: () -> Unit) {
    val context = remember(business, personal) { AssistantContext(business = business, personal = personal) }
    var agent by remember { mutableStateOf(if (individual) AssistantAgent.ADVISOR else AssistantAgent.ACCOUNTANT) }
    val messages = remember { mutableStateListOf<ChatLine>() }
    var suggestions by remember { mutableStateOf(OyoAssistant.suggestions(agent, context)) }
    var input by remember { mutableStateOf("") }
    fun reset(next: AssistantAgent) {
        agent = next
        val greet = OyoAssistant.greet(next, context)
        messages.clear()
        messages.add(ChatLine(false, greet.text))
        suggestions = greet.suggestions
    }
    LaunchedEffect(Unit) { if (messages.isEmpty()) reset(agent) }
    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        messages.add(ChatLine(true, trimmed))
        val reply = OyoAssistant.ask(agent, trimmed, context)
        messages.add(ChatLine(false, reply.text))
        suggestions = reply.suggestions
        input = ""
    }
    AlertDialog(onDismissRequest = close, title = { Text("مساعد أويو") }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 540.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AssistantAgent.entries.forEach { item ->
                    FilterChip(selected = item == agent, onClick = { reset(item) }, label = { Text(item.title, fontSize = 12.sp) })
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(messages) { line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (line.fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium) {
                            Text(line.text, Modifier.padding(horizontal = 10.dp, vertical = 7.dp), fontSize = 13.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                suggestions.take(4).forEach { suggestion ->
                    AssistChip(onClick = { send(suggestion) }, label = { Text(suggestion, fontSize = 11.sp) })
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(input, { input = it.take(300) }, Modifier.weight(1f), singleLine = true,
                    label = { Text("اكتب سؤالك") })
                Button(onClick = { send(input) }, enabled = input.isNotBlank()) { Text("إرسال") }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("إغلاق") } })
}
