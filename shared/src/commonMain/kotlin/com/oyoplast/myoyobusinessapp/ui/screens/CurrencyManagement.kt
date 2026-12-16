package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import kotlinx.coroutines.launch

@Composable
internal fun CurrencyManagement(catalog:CurrencyCatalog, accounts:List<CurrencyAccountLink>, writable:Boolean,
    add:suspend (CurrencyDefinition)->Boolean, changeRate:suspend (String,Long)->Boolean) {
    var tab by remember { mutableStateOf(0) }
    var newCurrency by remember { mutableStateOf(false) }
    var editRate by remember { mutableStateOf<String?>(null) }
    var historyCode by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val titles=listOf("العملات","أسعار الصرف","الحسابات")
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            titles.forEachIndexed { i,title ->
                Surface(onClick={tab=i;message=""},modifier=Modifier.weight(1f).heightIn(min=44.dp).testTag("fx-tab-$i"),
                    color=if(tab==i)Blue else Bg,shape=RoundedCornerShape(10.dp)) {
                    Box(Modifier.padding(horizontal=3.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
                        Text(title,color=if(tab==i)Color.White else Ink,fontSize=13.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
        }
    }
    if(!writable) Text("إدارة العملات للمالك، ويتطلب الحفظ دفترًا محليًا.",color=Muted,fontSize=13.sp)
    when(tab) {
        0 -> {
            catalog.currencies.forEach { c ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Glyph("coins",Blue,Modifier.size(27.dp))
                        Column(Modifier.weight(1f)) {
                            Heading(c.name)
                            Text(c.code+" · "+c.symbol,color=Muted,fontSize=13.sp)
                        }
                        Text("${accounts.count{it.code==c.code}} حساب",color=Blue,fontWeight=FontWeight.Bold)
                    }
                    HorizontalDivider(color=Border)
                    Text("الوحدة الفرعية: "+c.fraction.ifBlank{"دون وحدة فرعية"},color=Ink,fontSize=14.sp)
                    Text("عدد الوحدات: "+c.minorPerMajor,color=Muted,fontSize=13.sp)
                }
            }
            Button({newCurrency=true},Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("fx-add"),enabled=writable&&!busy) {
                Text("＋ إضافة عملة جديدة")
            }
        }
        1 -> {
            Text("سعر الوحدة الواحدة مقابل الريال اليمني",color=Muted,fontSize=14.sp)
            catalog.currencies.forEach { c ->
                val rate=catalog.rate(c.code)
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        Column(Modifier.weight(1f)) {
                            Heading(c.name)
                            Text(c.code,color=Muted,fontSize=13.sp)
                        }
                        if(rate!=null)Text(formatFx(rate.scaled,4)+" ر.ي",color=Blue,fontWeight=FontWeight.Bold,fontSize=18.sp)
                        else Text("غير محدد",color=Muted)
                    }
                    if(c.code=="YER") Text("العملة المرجعية — سعر ثابت",color=Muted,fontSize=13.sp)
                    else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({editRate=c.code},Modifier.weight(1f).testTag("fx-edit-"+c.code),enabled=writable&&!busy) {
                            Text(if(rate==null)"إضافة سعر" else "تعديل السعر")
                        }
                        if(rate!=null)OutlinedButton({historyCode=c.code},Modifier.weight(1f)) { Text("سجل الأسعار") }
                    }
                }
            }
            val noRate=catalog.currencies.filter{catalog.rate(it.code)==null}
            if(noRate.isNotEmpty()) Button({editRate=noRate.first().code},Modifier.fillMaxWidth(),enabled=writable&&!busy) {Text("＋ إضافة سعر عملة")}
            if(noRate.isEmpty()) OutlinedButton({newCurrency=true},Modifier.fillMaxWidth(),enabled=writable&&!busy) {Text("＋ إضافة عملة أخرى")}
            Text("القيم الابتدائية 140 و535 حسب إعداد المشروع. يمكن تحديثها يدويًا. يحتفظ التطبيق بالسعر السابق في السجل.",color=Muted,fontSize=13.sp)
        }
        else -> {
            Text("الحسابات المالية المرتبطة فعليًا بكل عملة",color=Muted,fontSize=14.sp)
            catalog.currencies.forEach { c ->
                val linked=accounts.filter{it.code==c.code}
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Heading(c.name)
                        Spacer(Modifier.weight(1f))
                        Text("${linked.size} حساب",color=Blue,fontWeight=FontWeight.Bold)
                    }
                    if(linked.isEmpty()) Text("لم تُربط حسابات مالية بهذه العملة بعد.",color=Muted,fontSize=13.sp)
                    linked.forEach { account ->
                        HorizontalDivider(color=Border)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text(account.name,Modifier.weight(1f),color=Ink)
                            Text(account.balance,color=Blue,fontWeight=FontWeight.Bold)
                        }
                    }
                }
            }
            Text("إنشاء الحسابات الأجنبية وإتاحة تسجيل الحركات بها سيأتي بعد ربط محرك الترحيل.",color=Muted,fontSize=13.sp)
        }
    }
    if(message.isNotBlank()) Text(message,color=Ink,fontSize=14.sp,modifier=Modifier.testTag("fx-message"))
    if(newCurrency) {
        var code by remember{mutableStateOf("")};var name by remember{mutableStateOf("")}
        var symbol by remember{mutableStateOf("")};var fraction by remember{mutableStateOf("")}
        var units by remember{mutableStateOf(100)};var tried by remember{mutableStateOf(false)}
        val def=CurrencyDefinition(code.trim().uppercase(),name.trim(),symbol.trim(),fraction.trim(),units)
        val valid=def.valid()&&catalog.currencies.none{it.code==def.code}
        AlertDialog(containerColor=Color.White,titleContentColor=Ink,textContentColor=Ink,onDismissRequest={if(!busy)newCurrency=false},title={Text("إضافة عملة جديدة")},text={
            Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name,{name=it.take(60)},label={Text("اسم العملة")},singleLine=true,enabled=!busy)
                OutlinedTextField(code,{code=it.uppercase().take(8)},label={Text("كود العملة (مثال EUR)")},singleLine=true,enabled=!busy)
                OutlinedTextField(symbol,{symbol=it.take(10)},label={Text("رمز العملة")},singleLine=true,enabled=!busy)
                OutlinedTextField(fraction,{fraction=it.take(24)},label={Text("الوحدة الفرعية")},singleLine=true,enabled=!busy)
                Text("عدد الوحدات الفرعية لكل وحدة")
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf(1,10,100,1000).forEach{u->FilterChip(selected=units==u,onClick={units=u},label={Text(u.toString())},enabled=!busy,colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Blue,selectedLabelColor=Color.White))}
                }
                if(tried&&!valid)Text("راجع الاسم والكود والرمز والوحدة. لا يمكن تكرار الكود.",color=Ink,fontSize=13.sp)
            }
        },confirmButton={TextButton(enabled=!busy,onClick={
            tried=true
            if(valid){scope.launch{busy=true;try{
                val ok=add(def);message=if(ok)"تم حفظ العملة." else "تعذر الحفظ. أعد المحاولة."
                if(ok)newCurrency=false
            }finally{busy=false}}}
        }){Text("حفظ")}},dismissButton={TextButton({newCurrency=false},enabled=!busy){Text("إلغاء")}})
    }
    editRate?.let { code ->
        val currency=catalog.currencies.first{it.code==code}
        var input by remember(code){mutableStateOf(catalog.rate(code)?.let{formatFx(it.scaled,4)}.orEmpty())}
        var tried by remember(code){mutableStateOf(false)}
        val parsed=parseFxDecimal(input,4)?.takeIf{it in 1..10_000_000_000L}
        AlertDialog(containerColor=Color.White,titleContentColor=Ink,textContentColor=Ink,onDismissRequest={if(!busy)editRate=null},title={Text("سعر "+currency.name)},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("1 "+currency.code+" يساوي كم ريالًا يمنيًا؟")
                OutlinedTextField(input,{input=it.take(16)},label={Text("السعر بالريال اليمني")},singleLine=true,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.testTag("fx-rate-input"))
                Text("يحفظ السعر الجديد دون تعديل سجل الأسعار السابقة.",color=Muted,fontSize=13.sp)
                if(tried&&parsed==null)Text("أدخل سعرًا موجبًا بحد أقصى أربع منازل عشرية.",color=Ink)
            }
        },confirmButton={TextButton(enabled=!busy,onClick={
            tried=true
            parsed?.let{v->scope.launch{busy=true;try{
                val ok=changeRate(code,v);message=if(ok)"تم حفظ سعر الصرف." else "تعذر الحفظ. أعد المحاولة."
                if(ok)editRate=null
            }finally{busy=false}}}
        }){Text("حفظ")}},dismissButton={TextButton({editRate=null},enabled=!busy){Text("إلغاء")}})
    }
    historyCode?.let { code ->
        AlertDialog(containerColor=Color.White,titleContentColor=Ink,textContentColor=Ink,onDismissRequest={historyCode=null},title={Text("سجل أسعار "+code)},text={
            Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())) {
                catalog.history.filter{it.code==code}.asReversed().forEach{r->
                    Row(Modifier.fillMaxWidth().padding(vertical=10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(if(r.changedAt==0L)"السعر الابتدائي" else personalDate(r.changedAt),color=Ink)
                            Text("تحديث "+r.revision,color=Muted,fontSize=12.sp)
                        }
                        Text(formatFx(r.scaled,4)+" ر.ي",fontWeight=FontWeight.Bold,color=Blue)
                    }
                    HorizontalDivider(color=Border)
                }
            }
        },confirmButton={TextButton({historyCode=null}){Text("إغلاق")}})
    }
}
