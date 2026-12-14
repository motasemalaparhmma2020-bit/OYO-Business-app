package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import org.jetbrains.compose.resources.Font
import com.oyoplast.myoyobusinessapp.resources.Res
import com.oyoplast.myoyobusinessapp.resources.ibm_plex_sans_arabic_regular
import com.oyoplast.myoyobusinessapp.resources.ibm_plex_sans_arabic_semibold
import com.oyoplast.myoyobusinessapp.resources.ibm_plex_sans_arabic_bold
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import kotlin.math.abs

private val Blue=Color(0xFF1677FF)
private val Bg=Color(0xFFF5F7FA)
private val Pale=Color(0xFFEAF2FF)
private val Ink=Color(0xFF1F2937)
private val Muted=Color(0xFF646B76)
private val Border=Color(0xFFE1E5EB)
private val Green=Color(0xFF159947)
private val Red=Color(0xFFD81735)
private val Shape=RoundedCornerShape(12.dp)
private val tabs=listOf("الرئيسية","الميزانية","الديون","حسابي")
private val tabIcons=listOf("home","pie","coins","person")
private val categories=listOf("الطعام","المواصلات","الفواتير","التسوق","الصحة","التعليم","أخرى")
private fun money(n:Long):String {
    val raw=n.toString()
    val digits=raw.removePrefix("-").reversed().chunked(3).joinToString(",").reversed()
    return (if(n<0)"−" else "")+digits+" ر.ي"
}
private fun normalized(s:String)=s.trim().map{it.digitToIntOrNull()?.digitToChar()?:it}.joinToString("")
private fun number(s:String)=normalized(s).toLongOrNull()
private fun monthStep(month:String,delta:Int):String {
    val y=month.take(4).toInt();val m=month.takeLast(2).toInt()
    val n=y*12+m-1+delta
    if(n<1900*12||n>=10000*12)return month
    return (n/12).toString()+"-"+(n%12+1).toString().padStart(2,'0')
}
private fun incoming(k:PersonalKind)=k in listOf(PersonalKind.INCOME,PersonalKind.BORROW,PersonalKind.RECEIVE)
private fun movementIcon(k:PersonalKind)=when(k){
    PersonalKind.INCOME->"case";PersonalKind.EXPENSE->"cart";PersonalKind.TRANSFER->"transfer"
    PersonalKind.BORROW,PersonalKind.LEND,PersonalKind.OPEN_OWED,PersonalKind.OPEN_RECEIVABLE->"hand"
    else->"coins"
}
private fun categoryIcon(s:String)=when(s){"الطعام"->"food";"المواصلات"->"car";"الفواتير"->"receipt";"الادخار"->"target";else->"cart"}

/** Small vector glyphs; no screenshots used as interactive UI. */
@Composable private fun Glyph(kind:String,color:Color=Blue,modifier:Modifier=Modifier.size(23.dp),filled:Boolean=false){
    Canvas(modifier){
        val u=size.minDimension/24f;val w=1.65f*u
        fun p(x:Float,y:Float)=Offset(x*u,y*u)
        fun line(x:Float,y:Float,x2:Float,y2:Float)=drawLine(color,p(x,y),p(x2,y2),w,StrokeCap.Round)
        fun rect(x:Float,y:Float,a:Float,b:Float,r:Float=2f)=drawRoundRect(color,p(x,y),Size(a*u,b*u),CornerRadius(r*u),style=Stroke(w))
        fun circle(x:Float,y:Float,r:Float)=drawCircle(color,r*u,p(x,y),style=Stroke(w))
        fun poly(vararg xy:Float,close:Boolean=false){
            val path=Path();path.moveTo(xy[0]*u,xy[1]*u)
            for(i in 2 until xy.size step 2)path.lineTo(xy[i]*u,xy[i+1]*u)
            if(close)path.close()
            if(filled&&close)drawPath(path,color) else drawPath(path,color,style=Stroke(w,cap=StrokeCap.Round))
        }
        when(kind){
            "home"->poly(2f,11f,12f,2f,22f,11f,22f,22f,15f,22f,15f,15f,9f,15f,9f,22f,2f,22f,close=true)
            "person"->{circle(12f,7f,4f);drawArc(color,180f,180f,false,p(3f,13f),Size(18*u,14*u),style=Stroke(w));line(3f,20f,21f,20f)}
            "pie"->{drawArc(color,0f,270f,true,p(2f,2f),Size(20*u,20*u),style=Stroke(w));line(12f,12f,12f,1f);line(12f,12f,23f,12f)}
            "coins"->{for((x,y) in listOf(4f to 10f,13f to 3f)){drawOval(color,p(x,y),Size(9*u,5*u),style=Stroke(w));line(x,y+2,x,y+10);line(x+9,y+2,x+9,y+10);drawArc(color,0f,180f,false,p(x,y+7),Size(9*u,5*u),style=Stroke(w))}}
            "wallet"->{rect(2f,5f,20f,15f,3f);line(4f,5f,16f,2f);rect(15f,10f,7f,5f);drawCircle(color,0.9f*u,p(18f,12.5f))}
            "cart"->{poly(1f,3f,4f,3f,7f,16f,20f,16f,23f,6f,5f,6f);circle(9f,20f,1.5f);circle(19f,20f,1.5f)}
            "plus"->{rect(3f,3f,18f,18f,4f);line(12f,7f,12f,17f);line(7f,12f,17f,12f)}
            "bell"->{poly(4f,18f,7f,14f,7f,8f,9f,5f,15f,5f,17f,8f,17f,14f,20f,18f,close=true);drawArc(color,0f,180f,false,p(9f,18f),Size(6*u,5*u),style=Stroke(w))}
            "calendar"->{rect(3f,4f,18f,18f);line(3f,10f,21f,10f);line(8f,2f,8f,7f);line(16f,2f,16f,7f);for(x in listOf(8f,12f,16f))for(y in listOf(13f,17f))drawCircle(color,u,p(x,y))}
            "case"->{rect(2f,7f,20f,14f);rect(8f,3f,8f,4f);line(2f,13f,22f,13f);rect(10f,11f,4f,4f)}
            "hand"->{rect(8f,2f,12f,7f);poly(1f,14f,5f,12f,10f,15f,14f,15f,16f,12f,22f,12f,18f,18f,9f,21f,1f,18f)}
            "target"->{circle(11f,13f,9f);circle(11f,13f,5f);line(11f,13f,22f,2f);poly(17f,2f,22f,2f,22f,7f)}
            "chart"->{rect(3f,14f,4f,7f);rect(10f,8f,4f,13f);rect(17f,3f,4f,18f)}
            "cloud"->{poly(5f,18f,2f,15f,3f,10f,7f,8f,9f,4f,15f,4f,18f,9f,22f,11f,22f,16f,18f,18f);line(12f,20f,12f,10f);poly(8f,14f,12f,10f,16f,14f)}
            "gear"->{circle(12f,12f,8f);circle(12f,12f,3f);for((x,y) in listOf(12f to 1f,12f to 23f,1f to 12f,23f to 12f))line(12f+(x-12f)*.72f,12f+(y-12f)*.72f,x,y)}
            "edit"->{poly(3f,17f,17f,3f,21f,7f,7f,21f,3f,21f,close=true);line(14f,6f,18f,10f)}
            "food"->{line(5f,2f,5f,11f);line(9f,2f,9f,11f);line(7f,11f,7f,22f);poly(5f,11f,7f,13f,9f,11f);poly(17f,2f,14f,9f,14f,13f,18f,13f,18f,22f)}
            "car"->{rect(2f,9f,20f,10f);poly(5f,9f,8f,3f,16f,3f,19f,9f);line(5f,19f,5f,22f);line(19f,19f,19f,22f)}
            "receipt"->{poly(4f,2f,20f,2f,20f,22f,16f,19f,12f,22f,8f,19f,4f,22f,close=true);line(8f,7f,16f,7f);line(8f,11f,16f,11f);line(8f,15f,16f,15f)}
            "transfer"->{line(3f,7f,21f,7f);poly(16f,2f,21f,7f,16f,12f);line(21f,17f,3f,17f);poly(8f,12f,3f,17f,8f,22f)}
            "back"->poly(15f,4f,7f,12f,15f,20f)
            "warning"->{poly(12f,2f,23f,21f,1f,21f,close=true);line(12f,8f,12f,14f);drawCircle(color,u,p(12f,17f))}
            else->{circle(12f,12f,10f);line(12f,11f,12f,17f);drawCircle(color,u,p(12f,7f))}
        }
    }
}
@Composable private fun Tile(icon:String,color:Color=Blue,dim:Int=36){
    Box(Modifier.size(dim.dp).clip(RoundedCornerShape(10.dp)).background(Pale),contentAlignment=Alignment.Center){Glyph(icon,color,Modifier.size((dim*0.62).dp))}
}
@Composable private fun Panel(modifier:Modifier=Modifier,onClick:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit){
    val m=modifier.clip(Shape).background(Color.White).border(1.dp,Border,Shape)
    Column(if(onClick==null)m.padding(11.dp) else m.clickable(role=Role.Button,onClick=onClick).padding(11.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
}
@Composable private fun Heading(title:String){Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold,color=Ink)}
@Composable private fun Metric(title:String,value:Long,icon:String,color:Color,modifier:Modifier=Modifier,onClick:(()->Unit)?=null){
    Panel(modifier.heightIn(min=66.dp),onClick){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            if(maxWidth < 104.dp){
                Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Tile(icon,dim=28)
                    Text(title,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=Ink,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    Text(money(value),fontSize=13.sp,fontWeight=FontWeight.Bold,color=color,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Tile(icon,dim=36)
                Column(Modifier.weight(1f)){
                    Text(title,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=Ink)
                    Text(money(value),fontSize=15.sp,fontWeight=FontWeight.Bold,color=color)
                }
            }
        }
    }
}
@Composable private fun Primary(label:String,onClick:()->Unit,modifier:Modifier=Modifier){
    Button(onClick,modifier.heightIn(min=46.dp),shape=RoundedCornerShape(10.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)){Text(label,fontWeight=FontWeight.Bold)}
}
@Composable private fun Secondary(label:String,onClick:()->Unit,modifier:Modifier=Modifier){
    OutlinedButton(onClick,modifier.heightIn(min=44.dp),shape=RoundedCornerShape(9.dp)){Text(label,color=Blue,fontWeight=FontWeight.Medium)}
}
@Composable private fun MenuRow(title:String,icon:String,onClick:()->Unit,subtitle:String?=null){
    Row(Modifier.fillMaxWidth().semantics { contentDescription=title }.clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp).padding(vertical=5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Tile(icon,dim=34);Column(Modifier.weight(1f)){Text(title,color=Ink,fontWeight=FontWeight.Medium,fontSize=14.sp)
            subtitle?.let{Text(it,color=Muted,fontSize=12.sp)}}
        Glyph("back",Muted,Modifier.size(16.dp))
    }
}
@Composable private fun Header(title:String,subtitle:String,alerts:Boolean,onAlerts:()->Unit){
    Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
        Column(horizontalAlignment=Alignment.CenterHorizontally){
            Text("OYO",fontSize=26.sp,fontWeight=FontWeight.Black,color=Blue)
            Canvas(Modifier.width(31.dp).height(9.dp)){drawArc(Blue,20f,140f,false,Offset(0f,-size.height),Size(size.width,size.height*2),style=Stroke(4.dp.toPx(),cap=StrokeCap.Round))}
        }
        Box(Modifier.padding(horizontal=10.dp).width(1.dp).height(38.dp).background(Border))
        Column(Modifier.weight(1f)){Text(title,fontSize=19.sp,fontWeight=FontWeight.Bold,color=Ink)
            Text(subtitle,fontSize=12.sp,color=Muted)}
        Box(Modifier.size(40.dp).clip(Shape).background(Color.White).border(1.dp,Border,Shape).testTag("personal-notifications").semantics { contentDescription="فتح الإشعارات" }.clickable(role=Role.Button,onClick=onAlerts),contentAlignment=Alignment.Center){
            Glyph("bell",if(alerts) Blue else Muted)
            if(alerts)Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(7.dp).background(Blue,RoundedCornerShape(50)))
        }
    }
}

@Composable
fun PersonalFinanceScreen(repository:PersonalRepository,onChangeAccount:()->Unit={}){
    val family=FontFamily(
        Font(Res.font.ibm_plex_sans_arabic_regular,FontWeight.Normal),
        Font(Res.font.ibm_plex_sans_arabic_semibold,FontWeight.SemiBold),
        Font(Res.font.ibm_plex_sans_arabic_bold,FontWeight.Bold))
    val base=MaterialTheme.typography
    val typography=base.copy(
        displayLarge=base.displayLarge.copy(fontFamily=family),displayMedium=base.displayMedium.copy(fontFamily=family),
        displaySmall=base.displaySmall.copy(fontFamily=family),headlineLarge=base.headlineLarge.copy(fontFamily=family),
        headlineMedium=base.headlineMedium.copy(fontFamily=family),headlineSmall=base.headlineSmall.copy(fontFamily=family),
        titleLarge=base.titleLarge.copy(fontFamily=family),titleMedium=base.titleMedium.copy(fontFamily=family),
        titleSmall=base.titleSmall.copy(fontFamily=family),bodyLarge=base.bodyLarge.copy(fontFamily=family),
        bodyMedium=base.bodyMedium.copy(fontFamily=family),bodySmall=base.bodySmall.copy(fontFamily=family),
        labelLarge=base.labelLarge.copy(fontFamily=family),labelMedium=base.labelMedium.copy(fontFamily=family),
        labelSmall=base.labelSmall.copy(fontFamily=family))
    MaterialTheme(typography=typography){PersonalFinanceContent(repository,onChangeAccount)}
}

@Composable private fun PersonalFinanceContent(repository:PersonalRepository,onChangeAccount:()->Unit){
    val scope = rememberCoroutineScope()
    var settingsError by remember { mutableStateOf(false) }
    var tab by remember{mutableStateOf(0)}
    val pageStack=remember{mutableStateListOf<String>()}
    val page=pageStack.lastOrNull()
    val screenScroll=remember(tab,page){ScrollState(0)}
    fun showPage(next:String){if(pageStack.lastOrNull()!=next)pageStack.add(next)}
    fun backPage(){if(pageStack.isNotEmpty())pageStack.removeAt(pageStack.lastIndex)}
    var form by remember{mutableStateOf<String?>(null)}
    var debt by remember{mutableStateOf<PersonalDebt?>(null)}
    var entry by remember{mutableStateOf<PersonalEntry?>(null)}
    var owed by remember{mutableStateOf(true)}
    var query by remember{mutableStateOf("")}
    var month by remember{mutableStateOf(repository.month)}
    var category by remember{mutableStateOf("")}
    var transferSource by remember{mutableStateOf("MAIN")}
    var transferTarget by remember{mutableStateOf("")}
    fun go(t:Int){tab=t;pageStack.clear();form=null}
    fun debtPage(isOwed:Boolean){owed=isOwed;go(2)}
    fun openForm(name:String){transferSource="MAIN";transferTarget="";form=name}
    fun openTransfer(source:String="MAIN",target:String=""){transferSource=source;transferTarget=target;form="transfer"}
    val totals=repository.totals
    val alerts=repository.alerts()
    val monthlyIncome=repository.monthAmount(month,PersonalKind.INCOME)
    val monthlyExpense=repository.monthAmount(month,PersonalKind.EXPENSE)
    val displayedDebts=repository.debts.filter{it.owed==owed && (it.name.contains(query,true)||it.phone.contains(query))}
    val activeDebts=displayedDebts.filter{repository.debtBalance(it.id)>0}
    Box(Modifier.fillMaxSize().background(Bg),contentAlignment=Alignment.TopCenter){
        Column(Modifier.widthIn(max=520.dp).fillMaxWidth().fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing)){
            Header(if(tab==2 && page==null)if(owed)"ديوني عليّ" else "ديون الناس لي" else "أويو للأفراد",
                if(tab==2&&page==null)"إدارة الديون والأقساط" else "ملخصي المالي",alerts.isNotEmpty()){showPage("الإشعارات")}
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(screenScroll).padding(horizontal=12.dp).testTag("personal-screen-"+tab),
                verticalArrangement=Arrangement.spacedBy(10.dp)){
                if(!repository.durable) Text("معاينة فقط: الحفظ الدائم غير متاح.",color=Red,fontSize=12.sp)
                if(page!=null){
                    Row(verticalAlignment=Alignment.CenterVertically){Heading(page.orEmpty());Spacer(Modifier.weight(1f));TextButton({backPage()}){Text("رجوع")}}
                    when(page){
                        "الإشعارات"->Panel(Modifier.fillMaxWidth()){
                            if(alerts.isEmpty())Text("لا توجد تنبيهات حالياً.") else alerts.forEach{Text(it,color=Red);HorizontalDivider()}
                        }
                        "آخر الحركات","التقارير المالية"->{
                            if(page=="التقارير المالية"){
                                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){Metric("دخل الشهر",monthlyIncome,"coins",Green,Modifier.weight(1f));Metric("مصروف الشهر",monthlyExpense,"cart",Red,Modifier.weight(1f))}
                                MonthPicker(month){month=it}
                                Metric("صافي الدخل",monthlyIncome-monthlyExpense,"chart",Blue,Modifier.fillMaxWidth())
                                Text("الرصيد الفعلي لجميع المحافظ: "+money(totals.cash),color=Muted)
                            }
                            Panel(Modifier.fillMaxWidth()){
                                if(repository.entries.isEmpty())Text("لا توجد حركات بعد.")
                                repository.entries.asReversed().forEach{e->MovementRow(e){entry=e;showPage("تفاصيل العملية")};HorizontalDivider()}
                            }
                        }
                        "تفاصيل العملية"->entry?.let{e->Panel(Modifier.fillMaxWidth()){
                            Text(e.kind.title,fontWeight=FontWeight.Bold);Text(money(e.amount),color=Blue,fontSize=20.sp)
                            Text(e.note.ifBlank{"دون بيان"});Text("رقم الحركة: "+e.id);Text(personalDate(e.timestamp));Text("التصنيف: "+e.category)
                            Text("المحفظة: "+(repository.wallets.find{it.id==e.walletId}?.name?:e.walletId))
                        }}
                        "تفاصيل الدين"->debt?.let{d->
                            Panel(Modifier.fillMaxWidth()){
                                Heading(d.name);Text(d.phone.ifBlank{"لا يوجد رقم هاتف"});Text(d.description)
                                Text("الأصلي: "+money(repository.debtOriginal(d.id)))
                                Text("المتبقي: "+money(repository.debtBalance(d.id)),color=Blue,fontWeight=FontWeight.Bold)
                                Text("الاستحقاق الأول: "+d.dueDate.ifBlank{"غير محدد"})
                                repository.nextInstallment(d.id)?.let { next -> Text("القسط التالي: "+money(next.amount)+" — "+next.dueDate,color=Blue) }
                                if(d.installment>0)Text("القسط: "+money(d.installment))
                                if(repository.debtBalance(d.id)>0)Primary(if(d.owed)"سداد" else "تحصيل",{openForm("settle")},Modifier.fillMaxWidth())
                            }
                            Panel(Modifier.fillMaxWidth()){
                                Heading("كشف الحساب")
                                repository.entries.filter{it.debtId==d.id}.asReversed().forEach{e->MovementRow(e){entry=e;showPage("تفاصيل العملية")};HorizontalDivider()}
                            }
                        }
                        "البيانات الشخصية"->Panel(Modifier.fillMaxWidth()){
                            MenuRow(repository.profile.name.ifBlank{"إضافة الاسم"},"person",{openForm("profile")},repository.profile.phone)
                            Secondary("تعديل البيانات",{openForm("profile")},Modifier.fillMaxWidth())
                        }
                        "المحافظ والحسابات"->{
                            Panel(Modifier.fillMaxWidth()){Heading("إجمالي المحافظ");Text(money(totals.cash),color=Green,fontSize=22.sp)
                                repository.wallets.forEach{w->MenuRow(w.name,"wallet",{openTransfer(source=w.id)},money(repository.walletBalance(w.id)));HorizontalDivider()}}
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Secondary("إضافة محفظة",{openForm("wallet")},Modifier.weight(1f))
                                Primary("تحويل",{openTransfer()},Modifier.weight(1f))
                            }
                        }
                        "الأهداف والادخار"->{
                            if(repository.goals.isEmpty())Panel(Modifier.fillMaxWidth()){Text("لم تضف أهدافاً بعد.")}
                            repository.goals.forEach{g->Panel(Modifier.fillMaxWidth()){
                                Heading(g.name);val current=repository.walletBalance(g.walletId)
                                Text(money(current)+" من "+money(g.target))
                                LinearProgressIndicator(progress={ (current.toDouble()/g.target).coerceIn(0.0,1.0).toFloat() },modifier=Modifier.fillMaxWidth(),color=Blue)
                                Secondary("تحويل إلى الادخار",{openTransfer(target=g.walletId)},Modifier.fillMaxWidth())
                            }}
                            Primary("إضافة هدف",{openForm("goal")},Modifier.fillMaxWidth())
                        }
                        "النسخ الاحتياطي والاستعادة"->PersonalBackup(repository)
                        "الإعدادات"->Panel(Modifier.fillMaxWidth()){
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("التنبيهات داخل التطبيق",Modifier.weight(1f));Switch(repository.profile.notifications,{ enabled -> scope.launch { settingsError = !repository.perform { saveProfile(profile.name,profile.phone,enabled) } } },enabled=!repository.saving)}
                            if(settingsError)Text("تعذر حفظ الإعدادات.",color=Red)
                            PersonalNotificationControls()
                            Text("اللغة: العربية");Text("العملة: الريال اليمني");Text("التخزين: "+if(repository.durable)"محلي" else "مؤقت")
                            Secondary("تغيير نوع الحساب",onChangeAccount,Modifier.fillMaxWidth())
                        }
                        "المساعدة والدعم"->Panel(Modifier.fillMaxWidth()){
                            Text("أضف دخلاً أو رصيداً نقدياً أولاً، ثم سجل مصروفاتك. استخدم الديون للسلف أو الديون السابقة دون احتسابها دخلاً. حدد ميزانية لكل بند واحفظ نسخة احتياطية خاصة.")
                            Text("للاستعادة استخدم حساباً شخصياً فارغاً؛ لا تمسح البيانات الحالية.")
                        }
                        "حول أويو"->Panel(Modifier.fillMaxWidth()){Heading("أويو للأفراد");Text("ملخصي المالي");Text("تطبيق إدارة مالية محلي — نسخة تطوير قيد الاختبار.")}
                    }
                } else when(tab){
                    0->{
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Metric("الرصيد الحالي",totals.cash,"wallet",Green,Modifier.weight(1f)){showPage("المحافظ والحسابات")}
                            Metric("مصروفي هذا الشهر",repository.monthAmount(repository.month,PersonalKind.EXPENSE),"cart",Red,Modifier.weight(1f)){month=repository.month;go(2)}
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Metric("ديوني عليّ",totals.owed,"hand",Red,Modifier.weight(1f)){debtPage(true)}
                            Metric("ديون الناس لي",totals.receivable,"hand",Green,Modifier.weight(1f)){debtPage(false)}
                        }
                        Heading("إجراءات سريعة")
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            listOf(Triple("إضافة دخل","plus","income"),Triple("إضافة مصروف","cart","expense"),Triple("سداد دين","coins","paypick"),Triple("تسجيل سلفة","hand","advance")).forEach{(label,icon,action)->
                                Panel(Modifier.weight(1f).testTag("personal-action-"+action).semantics { contentDescription=label },{if(action=="paypick")debtPage(true) else {if(action=="advance")owed=true;openForm(action)}}){
                                    Column(Modifier.fillMaxWidth().heightIn(min=52.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                                        Glyph(icon,Blue,Modifier.size(26.dp));Spacer(Modifier.height(5.dp));Text(label,fontSize=11.sp,color=Ink,maxLines=2)
                                    }
                                }
                            }
                        }
                        Panel(Modifier.fillMaxWidth()){
                            Row(verticalAlignment=Alignment.CenterVertically){Heading("آخر الحركات");Spacer(Modifier.weight(1f));TextButton({showPage("آخر الحركات")}){Text("عرض الكل")}}
                            if(repository.entries.isEmpty())Text("لا توجد حركات مسجلة بعد.",color=Muted)
                            repository.entries.asReversed().take(4).forEachIndexed{i,e->if(i>0)HorizontalDivider();MovementRow(e){entry=e;showPage("تفاصيل العملية")}}
                        }
                    }
                    1->{
                        Panel(Modifier.fillMaxWidth()){
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Tile("calendar",dim=42);Column{Heading("الميزانية الشهرية");Text("تابع خطتك المالية لهذا الشهر",color=Muted,fontSize=13.sp)}}
                        }
                        MonthPicker(month){month=it}
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            Metric("إجمالي الدخل",monthlyIncome,"coins",Green,Modifier.weight(1f))
                            Metric("إجمالي المصروف",monthlyExpense,"cart",Red,Modifier.weight(1f))
                            Metric("المتبقي",monthlyIncome-monthlyExpense,"wallet",Blue,Modifier.weight(1f))
                        }
                        Panel(Modifier.fillMaxWidth()){
                            Heading("تفاصيل الميزانية")
                            val lines=repository.budgets.filter{it.month==month}
                            if(lines.isEmpty())Text("لا توجد بنود ميزانية لهذا الشهر.",color=Muted)
                            lines.forEach{b->
                                val used=repository.monthAmount(month,PersonalKind.EXPENSE,b.category)
                                val ratio=used.toDouble()/b.limit
                                Row(Modifier.fillMaxWidth().clickable{category=b.category;openForm("budget")},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                                    Tile(categoryIcon(b.category),dim=32);Text(b.category,Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.Bold)
                                    Column(Modifier.weight(1.8f)){Text(money(used)+" من "+money(b.limit),fontSize=11.sp,color=Muted);Spacer(Modifier.height(5.dp))
                                        LinearProgressIndicator(progress={ratio.coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth().height(7.dp),color=Blue,trackColor=Pale)}
                                    Text((ratio*100).coerceAtMost(999999.0).toInt().toString()+"%",fontSize=12.sp,color=Blue,modifier=Modifier.background(Pale,RoundedCornerShape(12.dp)).padding(4.dp))
                                }
                                HorizontalDivider()
                            }
                        }
                        Heading("تنبيه الميزانية")
                        val warning=repository.budgets.filter{it.month==month && repository.monthAmount(month,PersonalKind.EXPENSE,it.category).toDouble()/it.limit>=0.85}
                        if(warning.isEmpty())Panel(Modifier.fillMaxWidth()){Text("لا توجد تنبيهات ميزانية لهذا الشهر.",color=Muted)}
                        warning.forEach{b->Panel(Modifier.fillMaxWidth()){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Glyph("warning",Red);Text("المتبقي في "+b.category+": "+money(b.limit-repository.monthAmount(month,PersonalKind.EXPENSE,b.category)),color=Red)}}}
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Primary("تعديل الميزانية",{category=repository.budgets.firstOrNull{it.month==month}?.category.orEmpty();openForm("budget")},Modifier.weight(1f))
                            Secondary("إضافة بند",{category="";openForm("budget")},Modifier.weight(1f))
                        }
                    }
                    2->{
                        val all=repository.debts.filter{it.owed==owed}
                        val total=runCatching { all.fold(0L){sum,d->com.oyoplast.myoyobusinessapp.engine.checkedAdd(sum,repository.debtOriginal(d.id))} }.getOrNull()
                        val remaining=if(owed)totals.owed else totals.receivable
                        val upcoming=all.mapNotNull{repository.nextInstallment(it.id)}.minByOrNull{it.dueDate}
                        Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            if(total!=null) Metric("إجمالي الديون",total,"coins",if(owed)Red else Green,Modifier.weight(1f))
                            else Panel(Modifier.weight(1f)){Text("إجمالي الديون");Text("يتجاوز نطاق العرض العددي",color=Red,fontSize=12.sp)}
                            Metric("القسط القادم",upcoming?.amount?:0,"calendar",Red,Modifier.weight(1f))
                        }
                        Metric("المتبقي",remaining,"wallet",Blue,Modifier.fillMaxWidth())
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(owed,{owed=true},label={Text("ديوني عليّ")});FilterChip(!owed,{owed=false},label={Text("ديون الناس لي")})}
                        OutlinedTextField(query,{query=it.take(100)},Modifier.fillMaxWidth(),singleLine=true,label={Text("بحث بالاسم أو الهاتف")})
                        Heading("قائمة ديوني")
                        if(displayedDebts.isEmpty())Panel(Modifier.fillMaxWidth()){Text("لا توجد ديون مسجلة.",color=Muted)}
                        displayedDebts.forEach{d->
                            val left=repository.debtBalance(d.id);val next=repository.nextInstallment(d.id);val late=next!=null&&next.dueDate<repository.today
                            Panel(Modifier.fillMaxWidth()){
                                Row(verticalAlignment=Alignment.CenterVertically){Tile("coins");Column(Modifier.weight(1f)){Text(d.name,fontWeight=FontWeight.Bold);Text(d.description,color=Muted,fontSize=12.sp)}
                                    Text(if(left==0L)"مسدد" else if(late)"متأخر" else "نشط",color=if(late)Red else Green,fontSize=12.sp)}
                                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    Column(Modifier.weight(1f)){Text("المبلغ الأصلي",fontSize=11.sp,color=Muted);Text(money(repository.debtOriginal(d.id)),fontSize=12.sp,fontWeight=FontWeight.Bold)}
                                    Column(Modifier.weight(1f)){Text("المتبقي",fontSize=11.sp,color=Muted);Text(money(left),fontSize=12.sp,color=if(late)Red else Blue)}
                                    Column(Modifier.weight(1.2f)){Text("تاريخ الاستحقاق",fontSize=11.sp,color=Muted);Text(next?.dueDate ?: "—",fontSize=12.sp)}
                                }
                                HorizontalDivider()
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    if(left>0)Secondary(if(owed)"سداد" else "تحصيل",{debt=d;openForm("settle")},Modifier.weight(1f))
                                    Secondary("تفاصيل",{debt=d;showPage("تفاصيل الدين")},Modifier.weight(1f))
                                }
                            }
                        }
                        if(repository.legacyDebt(owed)>0)Panel(Modifier.fillMaxWidth()){
                            Text("رصيد سابق غير موزع على الأشخاص: "+money(repository.legacyDebt(owed)))
                            Secondary(if(owed)"سداد الرصيد السابق" else "تحصيل الرصيد السابق",{openForm("legacy")},Modifier.fillMaxWidth())
                        }
                        Primary("＋ إضافة دين",{openForm("debt")},Modifier.fillMaxWidth())
                    }
                    3->{
                        Heading("حسابي")
                        Panel(Modifier.fillMaxWidth(),{showPage("البيانات الشخصية")}){MenuRow(repository.profile.name.ifBlank{"الحساب الشخصي"},"person",{showPage("البيانات الشخصية")},"الحساب الشخصي")}
                        Panel(Modifier.fillMaxWidth()){
                            val items=listOf("البيانات الشخصية" to "person","المحافظ والحسابات" to "wallet","الأهداف والادخار" to "target",
                                "التقارير المالية" to "chart","النسخ الاحتياطي والاستعادة" to "cloud","الإشعارات" to "bell",
                                "الإعدادات" to "gear","المساعدة والدعم" to "info","حول أويو" to "info")
                            items.forEachIndexed{i,(label,icon)->if(i>0)HorizontalDivider(color=Border);MenuRow(label,icon,{showPage(label)})}
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Surface(color=Color.White,shape=RoundedCornerShape(topStart=18.dp,topEnd=18.dp),shadowElevation=1.dp){
                Row(Modifier.fillMaxWidth().padding(horizontal=5.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    tabs.forEachIndexed{i,label->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if(tab==i)Pale else Color.Transparent)
                            .testTag("personal-tab-"+i).semantics { contentDescription=label;selected=tab==i }.clickable(role=Role.Tab){go(i)}.heightIn(min=54.dp).padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                            Glyph(tabIcons[i],if(tab==i)Blue else Muted,Modifier.size(23.dp),tab==i&&i==0)
                            Text(label,color=if(tab==i)Blue else Muted,fontSize=12.sp,fontWeight=if(tab==i)FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
    form?.let{f->PersonalForm(f,repository,owed,debt,month,category,transferSource,transferTarget,{form=null})}
}

@Composable private fun MonthPicker(month:String,onChange:(String)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
        TextButton({onChange(monthStep(month,-1))}){Text("السابق")};Text(month,fontWeight=FontWeight.Medium);TextButton({onChange(monthStep(month,1))}){Text("التالي")}
    }
}
@Composable private fun MovementRow(e:PersonalEntry,onClick:()->Unit){
    val neutral=e.kind in listOf(PersonalKind.TRANSFER,PersonalKind.OPEN_OWED,PersonalKind.OPEN_RECEIVABLE)
    Row(Modifier.fillMaxWidth().testTag("personal-movement-"+e.id).clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        Tile(movementIcon(e.kind),dim=34)
        Column(Modifier.weight(1f)){Text(e.note.ifBlank{e.kind.title},fontSize=13.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis);Text(e.kind.title,fontSize=11.sp,color=Muted)}
        Column(horizontalAlignment=Alignment.End){Text((if(neutral)"" else if(incoming(e.kind))"+" else "−")+money(e.amount),fontSize=13.sp,fontWeight=FontWeight.Bold,color=if(neutral)Blue else if(incoming(e.kind))Green else Red);Text(personalDate(e.timestamp),fontSize=11.sp,color=Muted)}
    }
}

@Composable private fun PersonalForm(kind:String,repo:PersonalRepository,initialOwed:Boolean,debt:PersonalDebt?,month:String,initialCategory:String,initialSource:String,initialTarget:String,onClose:()->Unit){
    var amount by remember(kind){mutableStateOf(if(kind=="budget")repo.budgets.find{it.month==month&&it.category==initialCategory}?.limit?.toString().orEmpty() else "")}
    var name by remember(kind){mutableStateOf(if(kind=="profile")repo.profile.name else if(kind=="budget")initialCategory else "")}
    var phone by remember(kind){mutableStateOf(if(kind=="profile")repo.profile.phone else "")}
    var note by remember(kind){mutableStateOf("")}
    var due by remember(kind){mutableStateOf("")}
    var installment by remember(kind){mutableStateOf("")}
    var owed by remember(kind){mutableStateOf(initialOwed)}
    var cash by remember(kind){mutableStateOf(kind=="advance")}
    var wallet by remember(kind){mutableStateOf(if(kind=="transfer")initialSource else "MAIN")}
    var target by remember(kind){mutableStateOf(initialTarget.takeIf{it.isNotEmpty()&&it!=wallet&&repo.wallets.any{w->w.id==it}}
        ?:repo.wallets.firstOrNull{it.id!=wallet}?.id.orEmpty())}
    val editingBudget=kind=="budget"&&initialCategory.isNotBlank()&&repo.budgets.any{it.month==month&&it.category==initialCategory}
    var cat by remember(kind){mutableStateOf("أخرى")}
    var error by remember(kind){mutableStateOf(false)}
    val id=remember(kind){repo.nextId()}
    val title=when(kind){"income"->"إضافة دخل";"expense"->"إضافة مصروف";"debt"->"إضافة دين أو سلفة";"advance"->"تسجيل سلفة";"settle"->if(debt?.owed==true)"سداد دين" else "تحصيل دين";"legacy"->"تسوية الرصيد السابق";"profile"->"البيانات الشخصية";"wallet"->"إضافة محفظة";"transfer"->"تحويل بين المحافظ";"goal"->"إضافة هدف ادخار";else->"بند الميزانية"}
    val a=number(amount)
    val scope=rememberCoroutineScope()
    fun save(targetRepo:PersonalRepository):Boolean=with(targetRepo){ when(kind){
        "profile"->targetRepo.saveProfile(name,phone,targetRepo.profile.notifications)
        "wallet"->targetRepo.addWallet(id,name)
        "goal"->a?.let{targetRepo.addGoal(id,name,it)}?:false
        "budget"->a?.let{value->
            val categoryName=name.trim()
            if(!editingBudget&&targetRepo.budgets.any{it.month==month&&it.category==categoryName})false
            else targetRepo.setBudget(month,if(editingBudget)initialCategory else categoryName,value)
        }?:false
        "debt","advance"->a?.let{targetRepo.addDebt(id,name,phone,owed,it,normalized(due),note,if(installment.isBlank())0L else number(installment)?:-1L,cash,wallet)}?:false
        "settle"->a?.let{if(debt==null)false else targetRepo.settleDebt(id,debt.id,it,wallet,note)}?:false
        "legacy"->a?.let{targetRepo.post(id,if(owed)PersonalKind.REPAY else PersonalKind.RECEIVE,it,note,wallet)}?:false
        "transfer"->a?.let{targetRepo.transfer(id,wallet,target,it,note)}?:false
        else->a?.let{targetRepo.post(id,if(kind=="income")PersonalKind.INCOME else PersonalKind.EXPENSE,it,note,wallet,cat)}?:false
    } }
    AlertDialog(onDismissRequest={if(!repo.saving)onClose()},title={Text(title)},text={
        Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(kind in listOf("debt","advance","profile","wallet","goal","budget"))OutlinedTextField(name,{name=it.take(120);error=false},label={Text(if(kind=="budget")"اسم البند / التصنيف" else "الاسم")},singleLine=true,modifier=Modifier.fillMaxWidth(),readOnly=editingBudget,enabled=!repo.saving)
            if(kind in listOf("profile","debt","advance"))OutlinedTextField(phone,{phone=it.take(40)},label={Text("رقم الهاتف")},singleLine=true)
            if(kind !in listOf("profile","wallet"))OutlinedTextField(amount,{amount=it.take(19);error=false},label={Text("المبلغ بالريال اليمني")},singleLine=true)
            if(kind=="expense"){
                Text("التصنيف")
                (categories+repo.budgets.map{it.category}).distinct().forEach{c->FilterChip(cat==c,{cat=c},label={Text(c)})}
            }
            if(kind=="debt"||kind=="advance"){
                Row{FilterChip(owed,{owed=true},label={Text("عليّ")});Spacer(Modifier.width(5.dp));FilterChip(!owed,{owed=false},label={Text("لي")})}
                Row(verticalAlignment=Alignment.CenterVertically){Text("سلفة نقدية جديدة (لا دين سابق)",Modifier.weight(1f));Switch(cash,{cash=it})}
                OutlinedTextField(due,{due=it.take(10)},label={Text("تاريخ الاستحقاق YYYY-MM-DD")},singleLine=true)
                OutlinedTextField(installment,{installment=it.take(19)},label={Text("مبلغ القسط الشهري — اختياري")},singleLine=true)
            }
            if(kind in listOf("income","expense","settle","legacy","transfer")||((kind=="debt"||kind=="advance")&&cash)){
                Text(if(kind=="transfer")"من محفظة" else "المحفظة")
                repo.wallets.forEach{w->FilterChip(wallet==w.id,{
                    wallet=w.id
                    if(kind=="transfer"&&target==wallet)target=repo.wallets.firstOrNull{it.id!=wallet}?.id.orEmpty()
                    error=false
                },label={Text(w.name+" · "+money(repo.walletBalance(w.id)))},enabled=!repo.saving)}
            }
            if(kind=="transfer"){Text("إلى محفظة");repo.wallets.filter{it.id!=wallet}.forEach{w->FilterChip(target==w.id,{target=w.id;error=false},label={Text(w.name)},enabled=!repo.saving)};if(repo.wallets.size<2)Text("أضف محفظة أخرى أولاً.",color=Red)}
            if(kind in listOf("income","expense","debt","advance","settle","legacy","transfer"))OutlinedTextField(note,{note=it.take(240)},label={Text("البيان")})
            if(error)Text(if(kind=="budget"&&!editingBudget&&repo.budgets.any{it.month==month&&it.category==name.trim()})"البند موجود. اختره من قائمة الميزانية لتعديله." else "تعذر الحفظ. تحقق من البيانات والرصيد والاستحقاق أو أعد فتح التطبيق.",color=Red)
        }
    },confirmButton={TextButton(onClick={scope.launch { if(repo.perform { save(this) })onClose() else error=true }},enabled=!repo.saving&&id.isNotBlank()&&(kind!="transfer"||(wallet!=target&&target.isNotBlank()))&&(kind in listOf("profile","wallet")||(a!=null&&a>0L))){Text("حفظ")}},dismissButton={TextButton(onClick=onClose,enabled=!repo.saving){Text("إلغاء")}})
}

@Composable private fun PersonalBackup(repo:PersonalRepository){
    val scope=rememberCoroutineScope()
    val files=rememberPersonalBackupFiles()
    var password by remember{mutableStateOf("")}
    var repeated by remember{mutableStateOf("")}
    var output by remember{mutableStateOf<String?>(null)}
    var imported by remember{mutableStateOf<String?>(null)}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var confirm by remember{mutableStateOf(false)}
    Panel(Modifier.fillMaxWidth()){
        Text("نسخة مشفرة بكلمة مرور مستقلة. احتفظ بها في مكان آمن. لا يمكن استعادة كلمة المرور المفقودة.")
        OutlinedTextField(password,{password=it.take(128);output=null},label={Text("كلمة المرور (12 محرفاً على الأقل)")},
            singleLine=true,visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(repeated,{repeated=it.take(128);output=null},label={Text("تأكيد كلمة مرور التصدير")},
            singleLine=true,visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth(),enabled=!busy)
        Button(onClick={scope.launch{
            busy=true
            output=encryptPersonalBackup(repo.exportBackup(),password)
            message=if(output!=null)"النسخة المشفرة جاهزة. اضغط حفظ الملف." else "تعذر تشفير النسخة؛ لم تُصدّر بيانات غير مشفرة."
            busy=false
        }},modifier=Modifier.fillMaxWidth(),enabled=!busy&&password.length>=12&&password==repeated){
            Text("تجهيز نسخة مشفرة")
        }
        val encrypted=output
        if(encrypted!=null) Button(onClick={
            files.save(encrypted){ok->message=if(ok)"تم طلب حفظ الملف. تحقق من وجوده في ملفات الجهاز." else "لم يتم حفظ الملف."}
        },modifier=Modifier.fillMaxWidth(),enabled=!busy){Text("حفظ ملف النسخة")}
        HorizontalDivider()
        Text("الاستعادة إلى حساب شخصي فارغ فقط. لا تُستبدل البيانات القائمة.")
        OutlinedButton(onClick={files.pick{value->imported=value;message=if(value==null)"لم يتم اختيار ملف صالح." else "تم اختيار ملف. أدخل كلمة مروره ثم اضغط استعادة."}},
            modifier=Modifier.fillMaxWidth(),enabled=!busy){Text("اختيار ملف النسخة")}
        OutlinedButton(onClick={confirm=true},modifier=Modifier.fillMaxWidth(),
            enabled=!busy&&imported!=null&&password.length>=12){Text("استعادة النسخة")}
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(message)
    }
    if(confirm)AlertDialog(onDismissRequest={if(!busy)confirm=false},title={Text("تأكيد الاستعادة")},
        text={Text("يجب أن تكون البيانات الحالية فارغة. لا يمكن الكتابة فوقها.")},
        confirmButton={TextButton(onClick={scope.launch{
            busy=true
            val decrypted=imported?.let{decryptPersonalBackup(it,password)}
            val restored=decrypted!=null&&repo.perform{restoreEmpty(decrypted)}
            message=if(restored)"تمت الاستعادة." else "رفض الاستعادة: كلمة المرور أو الملف غير صحيح أو الحساب غير فارغ."
            if(restored){imported=null;password="";repeated=""}
            busy=false;confirm=false
        }},enabled=!busy){Text("تأكيد")}},
        dismissButton={TextButton(onClick={confirm=false},enabled=!busy){Text("إلغاء")}})
}

// Used by the existing commercial screens; retained unchanged in behavior.
@Composable
fun MetricCard(label:String,value:String,color:Color,modifier:Modifier=Modifier){
    Card(shape=RoundedCornerShape(12.dp),colors=CardDefaults.cardColors(containerColor=Color.White),modifier=modifier){
        Column(Modifier.padding(16.dp)){Text(label,fontSize=13.sp,color=Color(0xFF6B7280));Spacer(Modifier.height(6.dp));Text(value,fontSize=18.sp,fontWeight=FontWeight.Bold,color=color)}
    }
}
