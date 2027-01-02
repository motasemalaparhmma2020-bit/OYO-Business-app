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
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable
internal fun CurrencyManagement(catalog:CurrencyCatalog, accounts:List<CurrencyAccountLink>, writable:Boolean,
    add:suspend (CurrencyDefinition)->Boolean, changeRate:suspend (String,Long)->Boolean,
    cashBook:CurrencyCashBook, business:Boolean, canPost:Boolean,
    post:suspend (String,String,CurrencyCashKind,Long,String)->Boolean, initialTab:Int=0, onBase:(()->Unit)?=null) {
    var tab by remember { mutableStateOf(initialTab) }
    var cashCode by remember { mutableStateOf<String?>(null) }
    var newCurrency by remember { mutableStateOf(false) }
    var editRate by remember { mutableStateOf<String?>(null) }
    var historyCode by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val titles=listOf("العملات","أسعار الصرف","الحسابات")
    cashCode?.let { code ->
        CurrencyCashDetails(catalog,cashBook,code,business,canPost,post) { cashCode=null }
        return
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            titles.forEachIndexed { i,title ->
                Surface(onClick={tab=i;message=""},modifier=Modifier.weight(1f).heightIn(min=44.dp).testTag("fx-tab-$i"),
                    color=if(tab==i)OyoCss.primary else OyoCss.background,shape=RoundedCornerShape(10.dp)) {
                    Box(Modifier.padding(horizontal=3.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
                        Text(title,color=if(tab==i)Color.White else OyoCss.foreground,fontSize=13.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
        }
    }
    if(!writable) Text("إدارة العملات للمالك، ويتطلب الحفظ دفترًا محليًا.",color=OyoCss.mutedForeground,fontSize=13.sp)
    when(tab) {
        0 -> {
            catalog.currencies.forEach { c ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Glyph("coins",OyoCss.primary,Modifier.size(27.dp))
                        Column(Modifier.weight(1f)) {
                            Heading(c.name)
                            Text(c.code+" · "+c.symbol,color=OyoCss.mutedForeground,fontSize=13.sp)
                        }
                        Text("${accounts.count{it.code==c.code}} حساب",color=OyoCss.primary,fontWeight=FontWeight.Bold)
                    }
                    HorizontalDivider(color=OyoCss.border)
                    Text("الوحدة الفرعية: "+c.fraction.ifBlank{"دون وحدة فرعية"},color=OyoCss.foreground,fontSize=14.sp)
                    Text("عدد الوحدات: "+c.minorPerMajor,color=OyoCss.mutedForeground,fontSize=13.sp)
                }
            }
            Button({newCurrency=true},Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("fx-add"),enabled=writable&&!busy) {
                Text("＋ إضافة عملة جديدة")
            }
        }
        1 -> {
            Text("سعر الوحدة الواحدة مقابل الريال اليمني",color=OyoCss.mutedForeground,fontSize=14.sp)
            catalog.currencies.forEach { c ->
                val rate=catalog.rate(c.code)
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        Column(Modifier.weight(1f)) {
                            Heading(c.name)
                            Text(c.code,color=OyoCss.mutedForeground,fontSize=13.sp)
                        }
                        if(rate!=null)Text(formatFx(rate.scaled,4)+" ر.ي",color=OyoCss.primary,fontWeight=FontWeight.Bold,fontSize=18.sp)
                        else Text("غير محدد",color=OyoCss.mutedForeground)
                    }
                    if(c.code=="YER") Text("العملة المرجعية — سعر ثابت",color=OyoCss.mutedForeground,fontSize=13.sp)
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
            Text("القيم الابتدائية 140 و535 حسب إعداد المشروع. يمكن تحديثها يدويًا. يحتفظ التطبيق بالسعر السابق في السجل.",color=OyoCss.mutedForeground,fontSize=13.sp)
        }
        else -> {
            Text("الحسابات المالية المرتبطة فعليًا بكل عملة",color=OyoCss.mutedForeground,fontSize=14.sp)
            catalog.currencies.forEach { c ->
                val linked=accounts.filter{it.code==c.code}
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Heading(c.name)
                        Spacer(Modifier.weight(1f))
                        Text("${linked.size} حساب",color=OyoCss.primary,fontWeight=FontWeight.Bold)
                    }
                    if(linked.isEmpty()) Text("لم تُربط حسابات مالية بهذه العملة بعد.",color=OyoCss.mutedForeground,fontSize=13.sp)
                    linked.forEach { account ->
                        HorizontalDivider(color=OyoCss.border)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text(account.name,Modifier.weight(1f),color=OyoCss.foreground)
                            Text(account.balance,color=OyoCss.primary,fontWeight=FontWeight.Bold)
                        }
                        if(account.cashCode!=null) {
                            OutlinedButton({cashCode=account.cashCode},Modifier.fillMaxWidth().testTag("fx-cash-"+account.cashCode)) {Text("فتح الحساب")}
                        }
                    }
                    if(onBase!=null && linked.any{it.cashCode==null}) {
                        TextButton(onBase,Modifier.fillMaxWidth()) {Text(if(business)"إدارة الصناديق" else "إدارة المحافظ")}
                    }
                }
            }
            Text("الأرصدة منفصلة حسب العملة. افتح الحساب لتسجيل الحركات وعرض كشفه.",color=OyoCss.mutedForeground,fontSize=13.sp)
        }
    }
    if(message.isNotBlank()) Text(message,color=OyoCss.foreground,fontSize=14.sp,modifier=Modifier.testTag("fx-message"))
    if(newCurrency) {
        var code by remember{mutableStateOf("")};var name by remember{mutableStateOf("")}
        var symbol by remember{mutableStateOf("")};var fraction by remember{mutableStateOf("")}
        var units by remember{mutableStateOf(100)};var tried by remember{mutableStateOf(false)}
        val def=CurrencyDefinition(code.trim().uppercase(),name.trim(),symbol.trim(),fraction.trim(),units)
        val valid=def.valid()&&catalog.currencies.none{it.code==def.code}
        AlertDialog(containerColor=Color.White,titleContentColor=OyoCss.foreground,textContentColor=OyoCss.foreground,onDismissRequest={if(!busy)newCurrency=false},title={Text("إضافة عملة جديدة")},text={
            Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name,{name=it.take(60)},label={Text("اسم العملة")},singleLine=true,enabled=!busy)
                OutlinedTextField(code,{code=it.uppercase().take(8)},label={Text("كود العملة (مثال EUR)")},singleLine=true,enabled=!busy)
                OutlinedTextField(symbol,{symbol=it.take(10)},label={Text("رمز العملة")},singleLine=true,enabled=!busy)
                OutlinedTextField(fraction,{fraction=it.take(24)},label={Text("الوحدة الفرعية")},singleLine=true,enabled=!busy)
                Text("عدد الوحدات الفرعية لكل وحدة")
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf(1,10,100,1000).forEach{u->FilterChip(selected=units==u,onClick={units=u},label={Text(u.toString())},enabled=!busy,colors=FilterChipDefaults.filterChipColors(selectedContainerColor=OyoCss.primary,selectedLabelColor=Color.White))}
                }
                if(tried&&!valid)Text("راجع الاسم والكود والرمز والوحدة. لا يمكن تكرار الكود.",color=OyoCss.foreground,fontSize=13.sp)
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
        AlertDialog(containerColor=Color.White,titleContentColor=OyoCss.foreground,textContentColor=OyoCss.foreground,onDismissRequest={if(!busy)editRate=null},title={Text("سعر "+currency.name)},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("1 "+currency.code+" يساوي كم ريالًا يمنيًا؟")
                OutlinedTextField(input,{input=it.take(16)},label={Text("السعر بالريال اليمني")},singleLine=true,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.testTag("fx-rate-input"))
                Text("يحفظ السعر الجديد دون تعديل سجل الأسعار السابقة.",color=OyoCss.mutedForeground,fontSize=13.sp)
                if(tried&&parsed==null)Text("أدخل سعرًا موجبًا بحد أقصى أربع منازل عشرية.",color=OyoCss.foreground)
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
        AlertDialog(containerColor=Color.White,titleContentColor=OyoCss.foreground,textContentColor=OyoCss.foreground,onDismissRequest={historyCode=null},title={Text("سجل أسعار "+code)},text={
            Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())) {
                catalog.history.filter{it.code==code}.asReversed().forEach{r->
                    Row(Modifier.fillMaxWidth().padding(vertical=10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(if(r.changedAt==0L)"السعر الابتدائي" else personalDate(r.changedAt),color=OyoCss.foreground)
                            Text("تحديث "+r.revision,color=OyoCss.mutedForeground,fontSize=12.sp)
                        }
                        Text(formatFx(r.scaled,4)+" ر.ي",fontWeight=FontWeight.Bold,color=OyoCss.primary)
                    }
                    HorizontalDivider(color=OyoCss.border)
                }
            }
        },confirmButton={TextButton({historyCode=null}){Text("إغلاق")}})
    }
}

@Composable private fun CurrencyCashDetails(catalog:CurrencyCatalog,book:CurrencyCashBook,code:String,business:Boolean,
    canPost:Boolean,post:suspend (String,String,CurrencyCashKind,Long,String)->Boolean,back:()->Unit) {
    val definition=catalog.currencies.first{it.code==code}
    val balance=book.balance(code)
    var kind by remember(code){mutableStateOf<CurrencyCashKind?>(null)}
    var busy by remember(code){mutableStateOf(false)}
    var feedback by remember(code){mutableStateOf("")}
    val scope=rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Heading("حساب "+definition.name)
        Spacer(Modifier.weight(1f))
        TextButton(back){Text("رجوع")}
    }
    Surface(color=OyoCss.primary,shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("الرصيد الفعلي • "+code,color=Color.White,fontSize=14.sp)
            Text(catalog.nativeMoney(code,balance.amount),color=Color.White,fontWeight=FontWeight.Bold,fontSize=30.sp)
            if(business)Text("القيمة الدفترية: "+formatFx(balance.carrying,2)+" ر.ي",color=Color.White,fontSize=13.sp)
        }
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("إجمالي الدخل",color=OyoCss.mutedForeground,fontSize=13.sp)
                Text(catalog.nativeMoney(code,balance.income),color=OyoCss.primary,fontWeight=FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text("إجمالي المصروف",color=OyoCss.mutedForeground,fontSize=13.sp)
                Text(catalog.nativeMoney(code,balance.expense),color=OyoCss.foreground,fontWeight=FontWeight.Bold)
            }
        }
        if(book.canOpen(code))OutlinedButton({kind=CurrencyCashKind.OPENING},Modifier.fillMaxWidth().testTag("cash-opening"),enabled=canPost&&!busy) {
            Text("تسجيل رصيد افتتاحي")
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button({kind=CurrencyCashKind.INCOME},Modifier.weight(1f).testTag("cash-income"),enabled=canPost&&!busy){Text("إضافة دخل")}
            OutlinedButton({kind=CurrencyCashKind.EXPENSE},Modifier.weight(1f).testTag("cash-expense"),enabled=canPost&&!busy){Text("إضافة مصروف")}
        }
        if(business)Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton({kind=CurrencyCashKind.CAPITAL},Modifier.weight(1f),enabled=canPost&&!busy){Text("إيداع رأس مال")}
            OutlinedButton({kind=CurrencyCashKind.WITHDRAWAL},Modifier.weight(1f),enabled=canPost&&!busy){Text("مسحوبات المالك")}
        }
    }
    if(feedback.isNotBlank())Text(feedback,color=OyoCss.foreground)
    Panel(Modifier.fillMaxWidth()) {
        Heading("كشف الحساب")
        val moves=book.movements.filter{it.code==code}.asReversed()
        if(moves.isEmpty())Text("لا توجد حركات بعد.",color=OyoCss.mutedForeground)
        moves.forEach { m->
            HorizontalDivider(color=OyoCss.border)
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(m.kind.title,fontWeight=FontWeight.Bold,color=OyoCss.foreground)
                    if(m.note.isNotBlank())Text(m.note,color=OyoCss.mutedForeground,fontSize=13.sp)
                    Text(personalDate(m.at)+" • "+m.id,color=OyoCss.mutedForeground,fontSize=12.sp)
                    Text("سعر الصرف: "+formatFx(m.rate,4)+" ر.ي",color=OyoCss.mutedForeground,fontSize=12.sp)
                    Text("قيمة الحركة: "+formatFx(m.yerValue,2)+" ر.ي",color=OyoCss.mutedForeground,fontSize=12.sp)
                    m.settlement?.let{Text("تسوية دين",color=OyoCss.mutedForeground,fontSize=12.sp)}
                }
                Text((if(m.kind.incoming)"+" else "−")+catalog.nativeMoney(code,m.amount),
                    color=if(m.kind.incoming)OyoCss.primary else OyoCss.foreground,fontWeight=FontWeight.Bold)
            }
        }
    }
    kind?.let { operation ->
        var amount by remember(operation){mutableStateOf("")}
        var note by remember(operation){mutableStateOf("")}
        var attempted by remember(operation){mutableStateOf(false)}
        val parsed=parseFxDecimal(amount,decimalPlaces(definition.minorPerMajor))?.takeIf{it>0}
        val quote=parsed?.let{catalog.quote(it,code,"YER")}
        val valid=quote!=null && (operation.incoming || parsed!!<=balance.amount)
        AlertDialog(containerColor=Color.White,titleContentColor=OyoCss.foreground,textContentColor=OyoCss.foreground,
            onDismissRequest={if(!busy)kind=null},title={Text(operation.title+" • "+code)},text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(amount,{amount=it.take(18)},label={Text("المبلغ ("+definition.symbol+")")},
                        singleLine=true,enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                        modifier=Modifier.testTag("cash-amount"))
                    OutlinedTextField(note,{note=it.take(240)},label={Text("البيان")},enabled=!busy,modifier=Modifier.testTag("cash-note"))
                    quote?.let {
                        Text("سعر الصرف: "+formatFx(it.sourceRate.scaled,4)+" ر.ي",color=OyoCss.mutedForeground,fontSize=13.sp)
                        Text("القيمة بالريال اليمني: "+formatFx(it.targetMinor,2),color=OyoCss.primary,fontWeight=FontWeight.Bold)
                    }
                    if(operation==CurrencyCashKind.OPENING)Text("يسجّل مرة واحدة ولا يعتبر دخلًا.",color=OyoCss.mutedForeground,fontSize=13.sp)
                    if(attempted&&!valid)Text("تحقق من المبلغ والرصيد وسعر الصرف.",color=OyoCss.foreground,fontSize=13.sp)
                }
            },confirmButton={TextButton(enabled=!busy&&canPost,onClick={
                attempted=true
                if(valid)scope.launch {
                    busy=true
                    try {
                        val ok=post(book.nextId(),code,operation,parsed!!,note.trim())
                        feedback=if(ok)"تم حفظ الحركة." else "تعذر الحفظ. راجع البيانات وأعد المحاولة."
                        if(ok)kind=null
                    }finally{busy=false}
                }
            },modifier=Modifier.testTag("cash-confirm")){Text("حفظ")}},dismissButton={TextButton({kind=null},enabled=!busy){Text("إلغاء")}})
    }
}

