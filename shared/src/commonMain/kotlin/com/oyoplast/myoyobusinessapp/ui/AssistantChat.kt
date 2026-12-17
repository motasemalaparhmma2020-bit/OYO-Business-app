package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.ui.screens.Glyph
import com.oyoplast.myoyobusinessapp.ui.screens.OyoChip
import com.oyoplast.myoyobusinessapp.ui.theme.*

private data class ChatLine(val fromUser: Boolean, val text: String)

/** Chat surface for the five local OYO agents. Works offline; no data leaves the device. */
@Composable
internal fun OyoAssistantChat(business: BusinessRepository, personal: PersonalRepository?,
    individual: Boolean, close: () -> Unit) {
    val context = remember(business, personal, individual) {
        AssistantContext(business = business, personal = personal, individual = individual)
    }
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

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp, vertical = 20.dp)
            .widthIn(max = 480.dp).clip(RoundedCornerShape(24.dp)).background(Color.White)) {
            // Gradient header matching the app identity
            Row(Modifier.fillMaxWidth().background(OyoGradientBrush).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center) { Glyph("spark", Color.White, Modifier.size(22.dp)) }
                Column(Modifier.weight(1f)) {
                    Text("مساعد أويو", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (individual) "مساعدك المالي الشخصي" else "مساعدك المحاسبي للمتجر",
                        fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f))
                }
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.16f))
                    .clickable(role = Role.Button, onClick = close), contentAlignment = Alignment.Center) {
                    Glyph("close", Color.White, Modifier.size(18.dp))
                }
            }

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistantAgent.entries.forEach { item ->
                    OyoChip(item.title, item == agent) { reset(item) }
                }
            }
            HorizontalDivider(color = OyoBorder)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(messages) { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start) {
                        val shape = if (line.fromUser)
                            RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
                        else RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)
                        Text(line.text, Modifier.widthIn(max = 320.dp).clip(shape)
                            .background(if (line.fromUser) OyoPrimary else OyoMuted)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                            fontSize = 13.sp, lineHeight = 20.sp,
                            color = if (line.fromUser) Color.White else OyoTextPrimary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                suggestions.take(4).forEach { suggestion ->
                    AssistChip(onClick = { send(suggestion) }, label = { Text(suggestion, fontSize = 11.sp, maxLines = 1) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(input, { input = it.take(300) }, Modifier.weight(1f), singleLine = true,
                    shape = OyoRadius.buttonShape, label = { Text("اكتب سؤالك") })
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (input.isNotBlank()) OyoPrimary else OyoMuted)
                    .clickable(enabled = input.isNotBlank(), role = Role.Button) { send(input) },
                    contentAlignment = Alignment.Center) {
                    Glyph("transfer", if (input.isNotBlank()) Color.White else OyoMutedInk, Modifier.size(20.dp))
                }
            }
        }
    }
}
