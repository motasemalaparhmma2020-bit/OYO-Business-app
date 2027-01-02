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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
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
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable
internal fun PersonalSetupScreen(repo: PersonalRepository, back: () -> Unit) {
    val draft=remember { PersonalProfileDraft() }
    var step by remember { mutableStateOf(0) }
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
    Box(Modifier.fillMaxSize().background(OyoCss.background), contentAlignment=Alignment.TopCenter) {
        Column(Modifier.widthIn(max=480.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=14.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                TextButton({ if (restore) restore=false else if(step==1) {step=0;attempted=false} else back() },enabled=enabled,modifier=Modifier.testTag("setup-back")) {
                    Glyph("back",OyoCss.primary,Modifier.size(18.dp).rotate(180f))
                    Text(" رجوع")
                }
                OyoMark(60)
            }
            if (restore) {
                PersonalBackup(repo)
            } else {
                Spacer(Modifier.height(30.dp))
                Text("إعداد حسابك الشخصي",fontWeight=FontWeight.Bold,fontSize=26.sp,color=OyoCss.foreground)
                Text(if(step==0) "أدخل بياناتك الشخصية." else "اختر عملة حسابك ورصيدك الافتتاحي.",color=OyoCss.mutedForeground,fontSize=16.sp)
                Spacer(Modifier.height(24.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if(step==0) PersonalDetailsFields(draft,enabled,attempted)
                        else {
                        Text("عملة الحساب",fontWeight=FontWeight.Bold,color=OyoCss.foreground)
                        Spacer(Modifier.height(7.dp))
                        Box {
                            Surface(onClick={expanded=true},enabled=enabled,modifier=Modifier.fillMaxWidth().testTag("setup-currency"),
                                shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,OyoCss.border),color=Color.White) {
                                Row(Modifier.heightIn(min=54.dp).padding(horizontal=12.dp),
                                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Glyph("coins")
                                    Text(currency.title+" ("+currency.name+")",Modifier.weight(1f),color=OyoCss.foreground)
                                    Glyph("back",OyoCss.foreground,Modifier.size(16.dp).rotate(-90f))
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
                            Glyph("info",OyoCss.primary,Modifier.size(17.dp))
                            Text("اتركه فارغًا للبدء من الصفر. يُسجّل مرة واحدة ولا يُحتسب ضمن دخل الشهر.",
                                color=OyoCss.mutedForeground,fontSize=14.sp,lineHeight=21.sp)
                        }
                        }
                        if(failed) Text("تعذّر الحفظ. تحقق من التخزين وأعد المحاولة. إذا فتحته في نافذة أخرى فأعد فتح التطبيق.",color=OyoCss.foreground)
                    }
                }
                Spacer(Modifier.height(22.dp))
                BigButton(enabled=enabled,modifier=Modifier.testTag("setup-save"),
                    onClick={
                        attempted=true
                        if(step==0) {
                            if(draft.valid) { step=1; attempted=false }
                        } else if(!submitting && draft.valid && value!=null) {
                            submitting=true
                            scope.launch {
                                try { failed = !repo.perform { setup(draft.identity(),draft.phone,currency,value) } }
                                finally { submitting=false }
                            }
                        }
                    }) {
                    Spacer(Modifier.size(19.dp))
                    Text(if(!enabled) "جارٍ الحفظ…" else if(step==0) "متابعة" else "حفظ ومتابعة",Modifier.weight(1f),textAlign=TextAlign.Center,fontSize=17.sp,fontWeight=FontWeight.Bold)
                    Glyph("back",Color.White,Modifier.size(19.dp))
                }
                TextButton({restore=true},Modifier.fillMaxWidth(),enabled=enabled) { Text("استعادة نسخة احتياطية") }
            }
        }
    }
}

@Composable
private fun SetupField(label:String,icon:String,value:String,hint:String,enabled:Boolean,error:String?,
    unit:String?=null,fieldTag:String=icon,showIcon:Boolean=true,change:(String)->Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(label,fontWeight=FontWeight.Bold,color=OyoCss.foreground)
        if(unit!=null) Text("اختياري",fontSize=13.sp,color=OyoCss.mutedForeground)
    }
    Spacer(Modifier.height(7.dp))
    BasicTextField(value,change,modifier=Modifier.fillMaxWidth().testTag("setup-"+fieldTag).onFocusChanged { focused=it.isFocused }
        .semantics { contentDescription=label },
        enabled=enabled,singleLine=true,cursorBrush=SolidColor(OyoCss.primary),
        keyboardOptions=KeyboardOptions(keyboardType=if(unit==null) KeyboardType.Text else KeyboardType.Decimal),
        textStyle=MaterialTheme.typography.bodyLarge.copy(color=OyoCss.foreground,textAlign=TextAlign.Right,
            textDirection=if(unit==null) TextDirection.Content else TextDirection.Ltr),
        decorationBox={inner->
            Row(Modifier.fillMaxWidth().heightIn(min=54.dp).border(1.dp,if(focused||error!=null) OyoCss.primary else OyoCss.border,
                RoundedCornerShape(14.dp)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                if(showIcon) Glyph(icon)
                Box(Modifier.weight(1f)) {
                    if(value.isEmpty()) Text(hint,color=OyoCss.mutedForeground)
                    inner()
                }
                if(unit!=null) Text(unit,fontWeight=FontWeight.Bold,color=OyoCss.primary)
            }
        })
    if(error!=null) Text(error,fontSize=14.sp,color=OyoCss.foreground,fontWeight=FontWeight.Bold)
}

@Stable
internal class PersonalProfileDraft(profile:PersonalProfile=PersonalProfile()) {
    var first by mutableStateOf(profile.identity?.first.orEmpty())
    var second by mutableStateOf(profile.identity?.second.orEmpty())
    var third by mutableStateOf(profile.identity?.third.orEmpty())
    var family by mutableStateOf(profile.identity?.family.orEmpty())
    var phone by mutableStateOf(localYemenPhone(profile.phone).orEmpty())
    var occupation by mutableStateOf(profile.identity?.occupation)
    fun identity()=PersonalIdentity(first.trim(),second.trim(),third.trim(),family.trim(),requireNotNull(occupation))
    val valid get()=occupation!=null && identity().valid() && phone.length==9
}

@Composable
internal fun PersonalDetailsFields(draft:PersonalProfileDraft, enabled:Boolean, attempted:Boolean) {
    var showJobs by remember { mutableStateOf(false) }
    @Composable fun Name(label:String,tag:String,value:String,onChange:(String)->Unit) {
        SetupField(label,"person",value,label,enabled,
            if(attempted && (value.isBlank() || !value.any(Char::isLetter))) "مطلوب" else null,
            fieldTag=tag,showIcon=false) { onChange(it.take(29)) }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Name("الاسم الأول","first",draft.first){draft.first=it} }
        Column(Modifier.weight(1f)) { Name("الاسم الثاني","second",draft.second){draft.second=it} }
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Name("الاسم الثالث","third",draft.third){draft.third=it} }
        Column(Modifier.weight(1f)) { Name("اللقب","family",draft.family){draft.family=it} }
    }
    Spacer(Modifier.height(18.dp))
    YemenPhoneField(draft.phone,enabled,attempted && draft.phone.length!=9) {
        localYemenPhone(it)?.let { value -> draft.phone=if(it.length<=9 && it.all { c -> c.digitToIntOrNull()!=null }) it else value }
    }
    Spacer(Modifier.height(18.dp))
    Text("العمل",fontWeight=FontWeight.Bold,color=OyoCss.foreground)
    Spacer(Modifier.height(7.dp))
    Box {
        Surface(onClick={showJobs=true},enabled=enabled,modifier=Modifier.fillMaxWidth().testTag("setup-occupation"),
            shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,if(attempted && draft.occupation==null)OyoCss.primary else OyoCss.border),color=Color.White) {
            Row(Modifier.heightIn(min=54.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Glyph("person")
                Text(draft.occupation?.title?:"اختر طبيعة عملك",Modifier.weight(1f),color=if(draft.occupation==null)OyoCss.mutedForeground else OyoCss.foreground)
                Glyph("back",OyoCss.foreground,Modifier.size(16.dp).rotate(-90f))
            }
        }
        DropdownMenu(showJobs,{showJobs=false}) {
            PersonalOccupation.entries.forEach { job ->
                DropdownMenuItem(text={Text(job.title)},onClick={draft.occupation=job;showJobs=false})
            }
        }
    }
    if(attempted && draft.occupation==null) Text("اختر العمل للمتابعة.",fontSize=14.sp,color=OyoCss.foreground)
}

@Composable
private fun YemenPhoneField(phone:String,enabled:Boolean,error:Boolean,change:(String)->Unit) {
    var focused by remember { mutableStateOf(false) }
    Text("رقم الهاتف",fontWeight=FontWeight.Bold,color=OyoCss.foreground)
    Spacer(Modifier.height(7.dp))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp).border(1.dp,if(focused||error)OyoCss.primary else OyoCss.border,
            RoundedCornerShape(14.dp)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            Column(Modifier.size(25.dp,17.dp).clip(RoundedCornerShape(2.dp)).border(0.5.dp,OyoCss.border,RoundedCornerShape(2.dp))
                .semantics { contentDescription="اليمن" }) {
                Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFFCE1126)))
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.White))
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black))
            }
            Text("+967",color=OyoCss.foreground,fontSize=16.sp,fontWeight=FontWeight.Medium)
            Box(Modifier.width(1.dp).height(27.dp).background(OyoCss.border))
            BasicTextField(phone,change,modifier=Modifier.weight(1f).testTag("setup-phone").onFocusChanged {focused=it.isFocused}
                .semantics { contentDescription="رقم الهاتف المحلي" },enabled=enabled,singleLine=true,
                cursorBrush=SolidColor(OyoCss.primary),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),
                textStyle=MaterialTheme.typography.bodyLarge.copy(color=OyoCss.foreground,textAlign=TextAlign.Left,textDirection=TextDirection.Ltr),
                decorationBox={inner-> Box { if(phone.isEmpty()) Text("7XXXXXXXX",color=OyoCss.mutedForeground);inner() }})
        }
    }
    if(error) Text("أدخل رقم الهاتف المكون من 9 أرقام.",fontSize=14.sp,color=OyoCss.foreground)
}
