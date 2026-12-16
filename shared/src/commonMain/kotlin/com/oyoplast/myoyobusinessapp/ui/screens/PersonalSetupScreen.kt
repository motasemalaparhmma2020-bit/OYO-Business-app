package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import kotlinx.coroutines.launch

@Composable
internal fun PersonalSetupScreen(repo: PersonalRepository, back: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(PersonalCurrency.YER) }
    var expanded by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val enabled = !submitting && !repo.saving
    val value = if (amount.isBlank()) 0L else parsePersonalMoney(amount)?.takeIf { it <= 99_999_999_999_999L }
    Box(Modifier.fillMaxSize().background(Color(0xFFF5F7FA)), contentAlignment=Alignment.TopCenter) {
        Column(Modifier.widthIn(max=460.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=14.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                TextButton({ if (restore) restore=false else back() },enabled=enabled,modifier=Modifier.testTag("setup-back")) {
                    Glyph("back",Blue,Modifier.size(18.dp).rotate(180f))
                    Text(" رجوع")
                }
                OyoMark(60)
            }
            if (restore) {
                PersonalBackup(repo)
            } else {
                Spacer(Modifier.height(30.dp))
                Text("إعداد حسابك الشخصي",fontWeight=FontWeight.Bold,fontSize=26.sp,color=Ink)
                Text("أدخل اسمك واختر عملة حسابك.",color=Muted,fontSize=16.sp)
                Spacer(Modifier.height(24.dp))
                Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=Color.White,
                    border=BorderStroke(1.dp,Color(0xFFE2E9F2))) {
                    Column(Modifier.padding(17.dp)) {
                        SetupField("الاسم","person",name,"أدخل اسمك",enabled,
                            if(attempted && name.isBlank()) "أدخل اسمك للمتابعة." else null) {
                            if(it.length<=60) name=it
                            failed=false
                        }
                        Spacer(Modifier.height(20.dp))
                        Text("عملة الحساب",fontWeight=FontWeight.Bold,color=Ink)
                        Spacer(Modifier.height(7.dp))
                        Box {
                            Surface(onClick={expanded=true},enabled=enabled,modifier=Modifier.fillMaxWidth().testTag("setup-currency"),
                                shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,Border),color=Color.White) {
                                Row(Modifier.heightIn(min=54.dp).padding(horizontal=12.dp),
                                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Glyph("coins")
                                    Text(currency.title+" ("+currency.name+")",Modifier.weight(1f),color=Ink)
                                    Glyph("back",Ink,Modifier.size(16.dp).rotate(-90f))
                                }
                            }
                            DropdownMenu(expanded,{expanded=false}) {
                                PersonalCurrency.entries.forEach { item ->
                                    DropdownMenuItem(text={Text(item.title+" ("+item.name+")")},
                                        onClick={currency=item;expanded=false;failed=false})
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        SetupField("الرصيد الافتتاحي","wallet",amount,"0",enabled,
                            if(attempted && value==null) "أدخل مبلغًا صحيحًا مثل ١٠٬٠٠٠ أو اترك الحقل فارغًا." else null,
                            currency.symbol) { if(it.length<=20) amount=it;failed=false }
                        Row(Modifier.padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            Glyph("info",Blue,Modifier.size(17.dp))
                            Text("اتركه فارغًا للبدء من الصفر. يُسجّل مرة واحدة ولا يُحتسب ضمن دخل الشهر.",
                                color=Muted,fontSize=14.sp,lineHeight=21.sp)
                        }
                        if(failed) Text("تعذّر الحفظ. تحقق من التخزين وأعد المحاولة. إذا فتحته في نافذة أخرى فأعد فتح التطبيق.",color=Ink)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Button(enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=55.dp).testTag("setup-save"),
                    shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue),
                    onClick={
                        attempted=true
                        if(!submitting && name.isNotBlank() && value!=null) {
                            submitting=true
                            scope.launch {
                                try { failed = !repo.perform { setup(name,currency,value) } }
                                finally { submitting=false }
                            }
                        }
                    }) {
                    Spacer(Modifier.size(19.dp))
                    Text(if(enabled) "حفظ ومتابعة" else "جارٍ الحفظ…",Modifier.weight(1f),textAlign=TextAlign.Center,fontSize=17.sp,fontWeight=FontWeight.Bold)
                    Glyph("back",Color.White,Modifier.size(19.dp))
                }
                TextButton({restore=true},Modifier.fillMaxWidth(),enabled=enabled) { Text("استعادة نسخة احتياطية") }
            }
        }
    }
}

@Composable
private fun SetupField(label:String,icon:String,value:String,hint:String,enabled:Boolean,error:String?,
    unit:String?=null,change:(String)->Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(label,fontWeight=FontWeight.Bold,color=Ink)
        if(unit!=null) Text("اختياري",fontSize=13.sp,color=Muted)
    }
    Spacer(Modifier.height(7.dp))
    BasicTextField(value,change,modifier=Modifier.fillMaxWidth().testTag("setup-"+icon).onFocusChanged { focused=it.isFocused }
        .semantics { contentDescription=label },
        enabled=enabled,singleLine=true,cursorBrush=SolidColor(Blue),
        keyboardOptions=KeyboardOptions(keyboardType=if(unit==null) KeyboardType.Text else KeyboardType.Decimal),
        textStyle=MaterialTheme.typography.bodyLarge.copy(color=Ink,textAlign=TextAlign.Right,
            textDirection=if(unit==null) TextDirection.Content else TextDirection.Ltr),
        decorationBox={inner->
            Row(Modifier.fillMaxWidth().heightIn(min=54.dp).border(1.dp,if(focused||error!=null) Blue else Border,
                RoundedCornerShape(14.dp)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Glyph(icon)
                Box(Modifier.weight(1f)) {
                    if(value.isEmpty()) Text(hint,color=Muted)
                    inner()
                }
                if(unit!=null) Text(unit,fontWeight=FontWeight.Bold,color=Blue)
            }
        })
    if(error!=null) Text(error,fontSize=14.sp,color=Ink,fontWeight=FontWeight.Bold)
}
