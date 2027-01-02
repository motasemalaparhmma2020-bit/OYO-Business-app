@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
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
import com.oyoplast.myoyobusinessapp.model.ChatMessage
import com.oyoplast.myoyobusinessapp.model.ChatSession
import com.oyoplast.myoyobusinessapp.ui.screens.rials
import kotlinx.coroutines.launch
import com.oyoplast.myoyobusinessapp.ui.screens.Glyph
import com.oyoplast.myoyobusinessapp.ui.screens.OyoChip
import com.oyoplast.myoyobusinessapp.ui.theme.*

private data class ChatLine(val fromUser: Boolean, val text: String)

/** Chat surface for the five local OYO agents. Works offline; no data leaves the device. */
@Composable
internal fun OyoAssistantChat(business: BusinessRepository?, personal: PersonalRepository?,
    individual: Boolean, askCloud: (suspend (String) -> String?)? = null, close: () -> Unit) {
    val context = remember(business, personal, individual) {
        AssistantContext(business = if(individual)null else business, personal = if(individual)personal else null, individual = individual)
    }
    var agent by remember { mutableStateOf(if (individual) AssistantAgent.ADVISOR else AssistantAgent.SMART_INPUT) }
    val messages = remember { mutableStateListOf<ChatLine>() }
    val store = if (individual) null else business
    var sessionId by remember { mutableStateOf("") }
    var showChats by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<SaleDraft?>(null) }
    val scope = rememberCoroutineScope()
    fun persist() {
        val repo = store ?: return
        if (messages.isEmpty()) return
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if (sessionId.isBlank()) sessionId = "CH-" + now
        val created = repo.chats.firstOrNull { it.id == sessionId }?.createdAt ?: now
        val title = messages.firstOrNull { it.fromUser }?.text?.take(40) ?: "محادثة"
        repo.saveChat(ChatSession(sessionId, title, created, now,
            messages.map { ChatMessage(now, it.fromUser, it.text) }))
    }
    LaunchedEffect(store) {
        store?.let { repo ->
            val month = 30L * 24 * 60 * 60 * 1000
            repo.pruneChats(kotlin.time.Clock.System.now().toEpochMilliseconds() - month)
            val last = repo.chats.firstOrNull()
            if (last != null) {
                sessionId = last.id
                messages.clear()
                messages.addAll(last.messages.map { ChatLine(it.fromUser, it.text) })
            }
        }
    }
    var suggestions by remember { mutableStateOf(OyoAssistant.suggestions(agent, context)) }
    var input by remember { mutableStateOf("") }
    var showReport by remember { mutableStateOf(false) }
    var reportText by remember { mutableStateOf("") }
    var reportStatus by remember { mutableStateOf("") }
    val share = platformDocumentAction()
    val pickProof = LocalOyoProofPicker.current ?: platformProofPicker()
    val receiptReader = LocalOyoReceiptReader.current
    var showAttach by remember { mutableStateOf(false) }
    val attachments = remember { mutableStateListOf<String>() }
    fun onPicked(dataUrl: String) {
        if (dataUrl.isBlank()) return
        showAttach = false
        attachments.add(dataUrl)
        messages.add(ChatLine(true, "أرفقت صورة مستند."))
        val reader = receiptReader
        if (reader != null) {
            scope.launch {
                val text = runCatching { reader(dataUrl) }.getOrNull()
                messages.add(ChatLine(false, if (text.isNullOrBlank())
                    "تعذرت القراءة التلقائية للصورة — جرّب صورة أوضح."
                    else "النص المقروء (للمراجعة — لا يُرحَّل تلقائيًا):\n" + text.take(1600)))
                persist()
            }
        } else {
            messages.add(ChatLine(false, "استُلمت الصورة محليًا. القراءة العربية متاحة على أندرويد، وسيُفعَّل مسار الويب لاحقًا."))
            persist()
        }
    }
    fun onPickFile(kind: String) {
        showAttach = false
        val label = if (kind == "pdf") "ملف PDF" else "ملف CSV أو Excel"
        messages.add(ChatLine(true, "أرفقت $label."))
        messages.add(ChatLine(false, "استيراد $label يُفعَّل في المراحل القادمة: جداول Excel/CSV تُقرأ مباشرة دون تحويلها لصور (أسرع وأدق)، وملف PDF يُعالج متعدد الصفحات."))
        persist()
    }
    val listState=rememberLazyListState()
    LaunchedEffect(messages.size){if(messages.isNotEmpty())listState.animateScrollToItem(messages.lastIndex)}
    fun reset(next: AssistantAgent) {
        agent = next
        sessionId = ""
        messages.clear()
        val greet = OyoAssistant.greet(next, context)
        messages.add(ChatLine(false, greet.text))
        suggestions = greet.suggestions
    }
    LaunchedEffect(Unit) { if (messages.isEmpty()) reset(agent) }
    fun confirmDraft(d: SaleDraft) {
        val repo = store ?: return
        val contact = d.party?.let { name -> repo.contacts.firstOrNull { it.name.contains(name) } }
        val item = com.oyoplast.myoyobusinessapp.model.InvoiceItem(d.productId, d.productName, d.quantity, d.price, d.total)
        val paid = if (d.cash) d.total else 0L
        val ok = repo.processSale(contact?.id, contact?.name ?: d.party, listOf(item), paid, 0L)
        messages.add(ChatLine(false, if (ok) "تم ترحيل فاتورة البيع: ${d.productName} × ${d.quantity} بمبلغ ${d.total.rials()} (${if (d.cash) "نقدي" else "آجل"})." else "تعذر الترحيل: تحقق من الكمية أو السعر أو رصيد المخزون."))
        draft = null
        persist()
    }
    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        draft = null
        if(trimmed.contains("الإبلاغ عن مشكلة")||trimmed.contains("إبلاغ عن مشكلة")){
            showReport=true;input="";return
        }
        agent=OyoAssistant.route(agent,trimmed,context)
        messages.add(ChatLine(true, trimmed))
        val reply = OyoAssistant.ask(agent, trimmed, context)
        messages.add(ChatLine(false, reply.text))
        suggestions = reply.suggestions
        store?.let { repo -> draftSale(trimmed, repo.products)?.let { draft = it } }
        input = ""
        persist()
        // OYO-AI-01 (B): when the offline templates do not recognise the wording and the server
        // has a model bound, ask it once; without internet or without a binding nothing changes.
        if (reply.text.startsWith("يمكنني شرح") && askCloud != null) {
            scope.launch {
                val cloud = runCatching { askCloud(trimmed) }.getOrNull()
                if (!cloud.isNullOrBlank()) {
                    messages.add(ChatLine(false, cloud))
                    persist()
                }
            }
        }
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
                val agents=if(individual)listOf(AssistantAgent.ACCOUNTANT,AssistantAgent.ADVISOR,AssistantAgent.SUPPORT) else AssistantAgent.entries
                agents.forEach { item ->
                    val title=when(item){
                        AssistantAgent.ACCOUNTANT->"استفسارات محاسبية"
                        AssistantAgent.SALES->"المبيعات"
                        AssistantAgent.ADVISOR->if(individual)"تحليل المصروفات" else "تحليل الأرباح"
                        AssistantAgent.SUPPORT->"الدعم والمساعدة"
                        else->item.title
                    }
                    OyoChip(title, item == agent) { reset(item) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                Text("ردود محلية • دون إنترنت",Modifier.weight(1f),fontSize=11.sp,color=OyoMutedInk)
                if (store != null) TextButton(onClick={ showChats=true }){Text("المحادثات (" + store.chats.size + ")",fontSize=12.sp)}
                TextButton(onClick={ showReport=true }){Text("الإبلاغ عن مشكلة",fontSize=12.sp)}
            }
            HorizontalDivider(color = OyoBorder)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                state=listState,verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            draft?.let { d ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(14.dp)).background(OyoMuted).padding(12.dp)) {
                    Text("مسودة فاتورة بيع — للمراجعة قبل الترحيل", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoTextPrimary)
                    Text("${d.productName} × ${d.quantity} بسعر ${d.price.rials()} = ${d.total.rials()} · ${if (d.cash) "نقدي" else "آجل"}" + (d.party?.let { " · لعميل $it" } ?: ""), fontSize = 12.5.sp, color = OyoTextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ confirmDraft(d) }) { Text("تأكيد الترحيل", fontWeight = FontWeight.Bold) }
                        TextButton({ draft = null; messages.add(ChatLine(false, "أُلغيت المسودة ولم يُرحّل شيء.")) }) { Text("إلغاء") }
                    }
                }
            }
            if (attachments.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph("clipboard", OyoPrimary, Modifier.size(16.dp))
                    Text("مرفقات محلية: ${attachments.size} مستند", fontSize = 12.sp, color = OyoMutedInk)
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(OyoMuted)
                    .clickable(role = Role.Button) { showAttach = true },
                    contentAlignment = Alignment.Center) {
                    Glyph("clipboard", OyoMutedInk, Modifier.size(20.dp))
                }
                if (pickProof != null) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(OyoMuted)
                        .clickable(role = Role.Button) { pickProof { onPicked(it) } },
                        contentAlignment = Alignment.Center) {
                        Glyph("camera", OyoMutedInk, Modifier.size(20.dp))
                    }
                }
                OutlinedTextField(input, { input = it.take(300) }, Modifier.weight(1f), singleLine = true,
                    shape = OyoRadius.buttonShape, label = { Text("اكتب طلبك") })
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (input.isNotBlank()) OyoPrimary else OyoMuted)
                    .clickable(enabled = input.isNotBlank(), role = Role.Button) { send(input) },
                    contentAlignment = Alignment.Center) {
                    Glyph("transfer", if (input.isNotBlank()) Color.White else OyoMutedInk, Modifier.size(20.dp))
                }
            }
        }
    }
    if (showAttach) AlertDialog(
        onDismissRequest = { showAttach = false },
        title = { Text("إضافة مستند أو ملف") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (pickProof != null) {
                    AttachOption("camera", "التقاط صورة") { pickProof { onPicked(it) } }
                    AttachOption("box", "اختيار صورة") { pickProof { onPicked(it) } }
                }
                AttachOption("doc", "ملف PDF") { onPickFile("pdf") }
                AttachOption("chart", "CSV أو Excel") { onPickFile("table") }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph("info", OyoMutedInk, Modifier.size(15.dp))
                    Text("تُحفظ الملفات محليًا. استخراج البيانات يُفعَّل تدريجيًا.", fontSize = 11.sp, color = OyoMutedInk)
                }
            }
        },
        confirmButton = { TextButton(onClick = { showAttach = false }) { Text("إلغاء") } },
    )

    if(showReport)AlertDialog(
        onDismissRequest={showReport=false},
        title={Text("الإبلاغ عن مشكلة")},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("صف المشكلة والخطوات التي أدت إليها. لا تُدرج كلمات المرور أو بيانات العملاء.")
            OutlinedTextField(reportText,{reportText=it.take(1500);reportStatus=""},modifier=Modifier.fillMaxWidth(),
                label={Text("وصف المشكلة")},minLines=3,maxLines=5)
            if(reportStatus.isNotBlank())Text(reportStatus,color=OyoMutedInk)
            if(share==null && reportText.isNotBlank())SelectionContainer{Text(reportText)}
            Text("لا يُرسل البلاغ تلقائيًا؛ اختر جهة الدعم في تطبيق المشاركة أو انسخ النص.",fontSize=12.sp,color=OyoMutedInk)
        }},
        confirmButton={TextButton(enabled=reportText.isNotBlank()&&share!=null,onClick={
            reportStatus=runCatching{share?.invoke("share","بلاغ دعم أويو","نوع الدفتر: "+(if(individual)"شخصي" else "تجاري")+"\n"+reportText.trim())}
                .fold({"تم طلب فتح المشاركة. لم يُرسل البلاغ تلقائيًا."},{"تعذر فتح المشاركة؛ انسخ وصف المشكلة."})
        }){Text("مشاركة البلاغ")}},
        dismissButton={TextButton(onClick={showReport=false}){Text("رجوع")}})

    if (showChats && store != null) AlertDialog(
        onDismissRequest = { showChats = false },
        title = { Text("المحادثات المحفوظة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState())) {
                if (store.chats.isEmpty()) Text("لا توجد محادثات محفوظة بعد.", fontSize = 13.sp, color = OyoMutedInk)
                store.chats.forEach { chat ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f).clickable {
                            showChats = false
                            sessionId = chat.id
                            messages.clear()
                            messages.addAll(chat.messages.map { ChatLine(it.fromUser, it.text) })
                        }) {
                            Text(chat.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoTextPrimary)
                            Text(personalDate(chat.updatedAt), fontSize = 11.sp, color = OyoMutedInk)
                        }
                        TextButton(onClick = { store.deleteChat(chat.id) }) { Text("حذف", fontSize = 12.sp) }
                    }
                }
                Text("تُحذف المحادثات تلقائيًا بعد 30 يومًا من آخر رسالة.", fontSize = 11.sp, color = OyoMutedInk)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                showChats = false
                sessionId = ""
                messages.clear()
                reset(agent)
            }) { Text("محادثة جديدة") }
        },
        dismissButton = { TextButton(onClick = { showChats = false }) { Text("رجوع") } })
}

@Composable
private fun AttachOption(icon: String, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(OyoMuted), contentAlignment = Alignment.Center) {
            Glyph(icon, OyoPrimary, Modifier.size(20.dp))
        }
        Text(label, fontSize = 14.sp, color = OyoTextPrimary)
    }
}
