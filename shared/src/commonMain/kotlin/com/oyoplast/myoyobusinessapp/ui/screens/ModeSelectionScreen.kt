package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoElevation
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimaryDeep
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.ui.api
import com.oyoplast.myoyobusinessapp.ui.postingReader
import com.oyoplast.myoyobusinessapp.ui.req
import com.oyoplast.myoyobusinessapp.ui.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

@Composable
internal fun AccountFrame(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(OyoCss.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max=480.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=24.dp),
            horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center,
            content=content)
    }
}

@Composable
internal fun ModeSelectionScreen(current: String?, personalName: String, books: DeviceBooks?,
    onDemo: (() -> Unit)? = null,
    onOnboarding: (() -> Unit)? = null,
    onOpenDesk: ((JsonObject) -> Unit)? = null,
    onStaffLogin: (() -> Unit)? = null,
    onOpen: (String) -> Unit) {
    // Work accounts (POS desks) offered to a delegated employee next to his personal account.
    val deskCall = postingReader()
    var desks by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    LaunchedEffect(Unit) {
        desks = runCatching {
            val res = api(deskCall, req("staffDesk")) as JsonObject
            (res["desks"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        }.getOrDefault(emptyList())
    }
    var adding by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var deleting by remember { mutableStateOf<Pair<String, String>?>(null) }
    val entries = remember(books, naming, refresh) { runCatching { books?.names().orEmpty() } }
    val switching = current != null && !adding
    AccountFrame {
        if (current != null) TextButton({ if (adding) adding=false else onOpen(current) },
            Modifier.align(Alignment.Start)) { Text("رجوع") }
        OyoMark(if (switching) 82 else 104)
        Spacer(Modifier.height(18.dp))
        Text(if (switching) "تبديل الحساب" else if (adding) "إضافة حساب" else "اختر حسابك",
            fontSize=26.sp,fontWeight=FontWeight.Bold,color=OyoCss.foreground,textAlign=TextAlign.Center)
        Text(if (switching) "اختر الدفتر الذي تريد فتحه." else if (adding) "اختر نوع الحساب الجديد." else "كيف تريد استخدام أويو؟",
            fontSize=15.sp,color=OyoCss.mutedForeground,textAlign=TextAlign.Center)
        Spacer(Modifier.height(26.dp))
        AccountChoice("personal", if(switching) personalName.ifBlank { "أويو للأفراد" } else "أويو للأفراد",
            if (switching) "حساب شخصي" else if (adding) "فتح الدفتر الشخصي على هذا الجهاز" else "أتابع الدخل والمصروفات والديون",
            "person",switching,current=="personal" && switching) { onOpen("personal") }
        AccountChoice("business","أويو للأعمال",
            if(switching) "المحل الرئيسي" else if(adding) "إضافة محل مستقل على هذا الجهاز" else "أدير مبيعات المحل ومخزونه",
            "store",switching,current=="business" && switching) {
            if(adding) naming=true else onOpen("business")
        }
        if (!switching && !adding && onDemo != null) {
            AccountChoice("demo", "عرض تجريبي", "بيانات جاهزة تطابق التصميم — لا تُحفظ",
                "grid", false, false) { onDemo() }
        }
        if (switching) {
            entries.getOrNull().orEmpty().forEach { row ->
                val id=row.substringBefore(':')
                AccountChoice(id,row.substringAfter(':'),"فرع تجاري مستقل","store",true,id==current) { onOpen(id) }
                if (id.startsWith("shop_")) {
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.End) {
                        TextButton({ deleting = id to row.substringAfter(':') }) {
                            Text("حذف المحل", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                        }
                    }
                }
            }
            if (entries.isFailure) Text("تعذّر تحميل قائمة المحلات الإضافية")
            if (books!=null) BigButton({adding=true},variant=OyoButtonVariant.Outline) {
                Glyph("plus",OyoCss.primary,Modifier.size(18.dp)); Text("إضافة حساب")
            }
        } else if(!adding) {
            Spacer(Modifier.height(14.dp))
            if(desks.isNotEmpty() && onOpenDesk!=null){
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("حسابات العمل (نقطة البيع)", color=OyoCss.foreground, fontSize=15.sp, fontWeight=FontWeight.Bold, modifier=Modifier.fillMaxWidth())
                    desks.forEach { desk ->
                        val shop=desk.str("shop").ifBlank{desk.str("name")}
                        val ownerName=desk.str("name")
                        Row(Modifier.fillMaxWidth().shadow(OyoElevation.card, OyoRadius.cardShape, clip=false)
                            .clip(OyoRadius.cardShape).background(OyoCss.card)
                            .clickable{onOpenDesk(desk)}.padding(horizontal=14.dp, vertical=12.dp),
                            verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(OyoCss.primarySoft), contentAlignment=Alignment.Center) {
                                Glyph("store", OyoCss.primary, Modifier.size(22.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("نقطة البيع — $shop", color=OyoCss.foreground, fontSize=15.sp, fontWeight=FontWeight.Bold, maxLines=1)
                                Text("المالك: $ownerName", color=OyoCss.mutedForeground, fontSize=12.sp, maxLines=1)
                            }
                            Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(18.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Glyph("transfer",OyoCss.primary,Modifier.size(19.dp))
                Text("يمكنك التبديل لاحقًا من «حسابي»",color=OyoCss.mutedForeground,fontSize=14.sp)
            }
            if(onOnboarding!=null)TextButton({onOnboarding()}){Text("إنشاء حساب جديد / شاشات التسجيل",fontWeight=FontWeight.Bold)}
            if(onStaffLogin!=null)TextButton({onStaffLogin()}){Text("دخول موظف نقطة البيع (اسم المستخدم)",fontWeight=FontWeight.Bold)}
        }
    }
    if(naming && books!=null) AlertDialog(onDismissRequest={naming=false},title={Text("إضافة محل محلي")},
        text={Column {
            Text("للمحل صندوق ومخزون مستقلان. يمكنك ربط مزامنته من حسابي بعد إنشائه.")
            OutlinedTextField(name,{name=it.take(48);error=false},singleLine=true,label={Text("اسم المحل")})
            if(error) Text("تحقّق من الاسم وعدم تكراره ومن مساحة التخزين.")
        }},
        confirmButton={TextButton(enabled=name.isNotBlank(),onClick={
            if(naming) runCatching { books.addShop(name) }.onSuccess { naming=false; onOpen(it) }
                .onFailure { error=true }
        }){ Text("إضافة") }},
        dismissButton={TextButton({naming=false}){Text("إلغاء")}})
    deleting?.let { (id, label) ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("حذف " + label) },
            text = { Text("سيُحذف المحل وبياناته المحفوظة على هذا الجهاز نهائيًا، ولا يمكن التراجع. بقية المحلات لا تتأثر.") },
            confirmButton = {
                TextButton(onClick = {
                    val ok = runCatching { books?.removeShop(id) == true }.getOrDefault(false)
                    deleting = null
                    if (ok) { refresh++ } else { error = true }
                }) { Text("حذف نهائي", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("رجوع") } })
    }
}

@Composable
private fun AccountChoice(id:String,title:String,hint:String,icon:String,compact:Boolean,current:Boolean,open:()->Unit){
    val shape = if (current) RoundedCornerShape(18.dp) else OyoRadius.cardShape
    Surface(onClick=open,modifier=Modifier.padding(bottom=14.dp).fillMaxWidth().testTag("choose-"+id)
        .shadow(if (current) 6.dp else OyoElevation.card, shape, clip=false),
        shape=shape,color=Color.White,
        border=if (current) BorderStroke(1.5.dp, OyoCss.primary) else null) {
        Row(Modifier.fillMaxWidth().heightIn(min=if(compact)82.dp else 96.dp).padding(14.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Tile(icon,dim=48)
            Column(Modifier.weight(1f)){
                Text(title,fontSize=17.sp,fontWeight=FontWeight.Bold,color=OyoCss.foreground,maxLines=1,
                    overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(hint,fontSize=13.sp,color=OyoCss.mutedForeground,maxLines=2,
                    overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if(current) Text("الحالي",Modifier.clip(OyoRadius.pillShape).background(OyoCss.primarySoft)
                .padding(horizontal=10.dp,vertical=4.dp),fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=OyoPrimaryDeep)
            else Glyph("back",OyoCss.mutedForeground,Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun AccountFailure(name:String,retry:()->Unit,choose:()->Unit,detail:String="") {
    AccountFrame {
        Box(Modifier.size(88.dp).background(OyoCss.primarySoft,RoundedCornerShape(50)), contentAlignment=Alignment.Center) { Glyph("info",OyoCss.primary,Modifier.size(42.dp).rotate(180f)) }
        Spacer(Modifier.height(24.dp))
        Text("تعذّر فتح «$name»",fontWeight=FontWeight.Bold,fontSize=24.sp,color=OyoCss.foreground,textAlign=TextAlign.Center)
        Text("حاول فتح الدفتر مرة أخرى، أو اختر حسابًا آخر على هذا الجهاز.",
            Modifier.padding(vertical=22.dp),textAlign=TextAlign.Center,color=OyoCss.mutedForeground)
        if (detail.isNotBlank()) Text(detail.take(300), Modifier.padding(bottom = 16.dp), fontSize = 12.sp,
            color = OyoCss.mutedForeground, textAlign = TextAlign.Center)
        BigButton(retry) { Text("إعادة المحاولة", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        BigButton(choose, variant = OyoButtonVariant.Outline) { Text("اختيار حساب آخر", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}
