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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.ui.LocalGoogleDriveBackup
import com.oyoplast.myoyobusinessapp.ui.LocalExchangeNavigation
import com.oyoplast.myoyobusinessapp.ui.OyoFinancialAlerts
import com.oyoplast.myoyobusinessapp.ui.LocalOyoInbox
import com.oyoplast.myoyobusinessapp.ui.OyoDocumentActions
import com.oyoplast.myoyobusinessapp.ui.OyoAssistantChat
import com.oyoplast.myoyobusinessapp.ui.personalDriveBook
import kotlin.math.abs
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

private val tabs=listOf("الرئيسية","الميزانية","الديون","حسابي","الخدمات","التقارير")
private val tabIcons=listOf("home","pie","coins","person","grid","chart")
private val categories=listOf("الطعام","المواصلات","الفواتير","التسوق","الصحة","التعليم","أخرى")
internal val LocalPersonalSyncStatus = staticCompositionLocalOf { "المزامنة غير مفعّلة" }
private val LocalPersonalBook = staticCompositionLocalOf<PersonalRepository> { error("Missing personal book") }
@Composable private fun money(n:Long) = LocalPersonalBook.current.money(n)
private fun normalized(s:String)=s.trim().map{it.digitToIntOrNull()?.digitToChar()?:it}.joinToString("")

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

@Composable private fun Metric(title:String,value:Long,icon:String,color:Color,modifier:Modifier=Modifier,onClick:(()->Unit)?=null){
    Panel(modifier.heightIn(min=66.dp),onClick){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            if(maxWidth < 104.dp){
                Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Tile(icon,dim=28)
                    Text(title,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=OyoCss.foreground,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    Text(money(value),fontSize=13.sp,fontWeight=FontWeight.Bold,color=color,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Tile(icon,dim=36)
                Column(Modifier.weight(1f)){
                    Text(title,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=OyoCss.foreground)
                    Text(money(value),fontSize=15.sp,fontWeight=FontWeight.Bold,color=color)
                }
            }
        }
    }
}
@Composable private fun Primary(label:String,onClick:()->Unit,modifier:Modifier=Modifier){
    Button(onClick,modifier.heightIn(min=46.dp),shape=RoundedCornerShape(10.dp),colors=ButtonDefaults.buttonColors(containerColor=OyoCss.primary)){Text(label,fontWeight=FontWeight.Bold)}
}
@Composable private fun Secondary(label:String,onClick:()->Unit,modifier:Modifier=Modifier){
    OutlinedButton(onClick,modifier.heightIn(min=44.dp),shape=RoundedCornerShape(9.dp)){Text(label,color=OyoCss.primary,fontWeight=FontWeight.Medium)}
}
@Composable
fun PersonalFinanceScreen(repository:PersonalRepository,services:(@Composable () -> Unit)?=null,onChangeAccount:()->Unit={}){
    CompositionLocalProvider(LocalPersonalBook provides repository) {
        PersonalFinanceContent(repository,services,onChangeAccount)
    }
}

@Composable private fun PersonalFinanceContent(repository:PersonalRepository,services:(@Composable () -> Unit)?,onChangeAccount:()->Unit){
    val exchange = LocalExchangeNavigation.current
    val syncStatus = LocalPersonalSyncStatus.current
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
    var quickAdd by remember{mutableStateOf(false)}
    var assistantOpen by remember{mutableStateOf(false)}
    fun go(t:Int){tab=t;pageStack.clear();form=null}
    fun debtPage(isOwed:Boolean){query="";owed=isOwed;go(2)}
    fun openForm(name:String){transferSource="MAIN";transferTarget="";form=name}
    fun openTransfer(source:String="MAIN",target:String=""){transferSource=source;transferTarget=target;form="transfer"}
    val totals=repository.totals
    val alerts=repository.alerts()
    val monthlyIncome=repository.monthAmount(month,PersonalKind.INCOME)
    val monthlyExpense=repository.monthAmount(month,PersonalKind.EXPENSE)
    val displayedDebts=repository.debts.filter{it.owed==owed && (it.name.contains(query,true)||it.phone.contains(query))}
    val activeDebts=displayedDebts.filter{repository.debtBalance(it.id)>0}
    Box(Modifier.fillMaxSize().background(OyoCss.background),contentAlignment=Alignment.TopCenter){
        Column(Modifier.widthIn(max=480.dp).fillMaxWidth().fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing)){
            OyoHeader("أويو للأفراد",page ?: listOf("ملخصي المالي","الميزانية الشهرية","الديون والأقساط","حسابي","الخدمات","التقارير")[tab],
                (alerts.isNotEmpty() || (LocalOyoInbox.current?.unreadCount ?: 0)>0),"personal-notifications",onSupport={assistantOpen=true},logoSubtitle="Personal"){showPage("الإشعارات")}
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(screenScroll).padding(horizontal=12.dp).testTag("personal-screen-"+tab),
                verticalArrangement=Arrangement.spacedBy(10.dp)){
                if (page==null && tab==0 && exchange!=null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Button(onClick={exchange("send")},modifier=Modifier.weight(1f)){Text("إرسال سند أو فاتورة")}
                    OutlinedButton(onClick={showPage("الإشعارات")},modifier=Modifier.weight(1f)){Text("الإشعارات")}
                }
                if(!repository.durable) Text("معاينة فقط: الحفظ الدائم غير متاح.",color=OyoCss.destructive,fontSize=12.sp)
                if(page!=null){
                    Row(verticalAlignment=Alignment.CenterVertically){Heading(page.orEmpty());Spacer(Modifier.weight(1f));TextButton({backPage()}){Text("رجوع")}}
                    when(page){
                        "ربط الحساب والمزامنة"->{ services?.invoke() }
                        "الإشعارات"->Panel(Modifier.fillMaxWidth()){
                            if(exchange!=null) OyoFinancialAlerts()
                            if(alerts.isEmpty())Text("لا توجد تنبيهات محلية حالياً.") else alerts.forEach{Text(it,color=OyoCss.destructive);HorizontalDivider()}
                        }
                        "آخر الحركات","التقارير المالية","مصروفي هذا الشهر"->{
                            if(page=="التقارير المالية"){
                                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){Metric("دخل الشهر",monthlyIncome,"coins",OyoCss.success,Modifier.weight(1f));Metric("مصروف الشهر",monthlyExpense,"cart",OyoCss.destructive,Modifier.weight(1f))}
                                MonthPicker(month){month=it}
                                Metric("صافي الدخل",monthlyIncome-monthlyExpense,"chart",OyoCss.primary,Modifier.fillMaxWidth())
                                Text("رصيد محافظ "+repository.currency.title+": "+money(totals.cash),color=OyoCss.mutedForeground)
                                TextButton({showPage("حسابات العملات")}){Text("كشوف الحسابات بالعملات الأخرى")}
                            }
                            Panel(Modifier.fillMaxWidth()){
                                val visible=repository.entries.asReversed().filter { e ->
                                    page=="آخر الحركات" || (personalDate(e.timestamp).startsWith(month) &&
                                        (page!="مصروفي هذا الشهر" || e.kind==PersonalKind.EXPENSE))
                                }
                                if(page=="مصروفي هذا الشهر") Text(money(monthlyExpense),color=OyoCss.destructive,fontWeight=FontWeight.Bold)
                                if(visible.isEmpty())Text("لا توجد حركات في هذا العرض.",color=OyoCss.mutedForeground)
                                visible.forEach{e->MovementRow(e){entry=e;showPage("تفاصيل العملية")};HorizontalDivider()}
                            }
                        }
                        "تفاصيل العملية"->entry?.let{e->Panel(Modifier.fillMaxWidth()){
                            Text(e.kind.title,fontWeight=FontWeight.Bold);Text(money(e.amount),color=OyoCss.primary,fontSize=20.sp)
                            Text(e.note.ifBlank{"دون بيان"});Text("رقم الحركة: "+e.id);Text(personalDate(e.timestamp));Text("التصنيف: "+e.category)
                            Text("المحفظة: "+(repository.wallets.find{it.id==e.walletId}?.name?:e.walletId))
                        }}
                        "تفاصيل الدين"->debt?.let{d->
                            Panel(Modifier.fillMaxWidth()){
                                Heading(d.name);Text(d.phone.ifBlank{"لا يوجد رقم هاتف"});Text(d.description)
                                Text("الأصلي: "+money(repository.debtOriginal(d.id)))
                                Text("المتبقي: "+money(repository.debtBalance(d.id)),color=OyoCss.primary,fontWeight=FontWeight.Bold)
                                Text("الاستحقاق الأول: "+d.dueDate.ifBlank{"غير محدد"})
                                repository.nextInstallment(d.id)?.let { next -> Text("القسط التالي: "+money(next.amount)+" — "+next.dueDate,color=OyoCss.primary) }
                                if(d.installment>0)Text("القسط: "+money(d.installment))
                                if(repository.debtBalance(d.id)>0)Primary(if(d.owed)"سند صرف" else "سند قبض",{openForm("settle")},Modifier.fillMaxWidth())
                            }
                            Panel(Modifier.fillMaxWidth()){
                                Heading("كشف الحساب")
                                repository.entries.filter{it.debtId==d.id}.asReversed().forEach{e->MovementRow(e){entry=e;showPage("تفاصيل العملية")};HorizontalDivider()}
                                repository.currencyCash.movements.filter{it.settlement?.partyId==d.id}.asReversed().forEach{CurrencyVoucherLine(repository.currencyCatalog,repository.currency.name,it);HorizontalDivider()}
                            }
                        }
                        "البيانات الشخصية"->Panel(Modifier.fillMaxWidth()){
                            MenuRow(repository.profile.name.ifBlank{"إضافة الاسم"},"person",{openForm("profile")},repository.profile.phone)
                            Secondary("تعديل البيانات",{openForm("profile")},Modifier.fillMaxWidth())
                        }
                        "المحافظ والحسابات"->{
                            Panel(Modifier.fillMaxWidth()){Heading("محافظ "+repository.currency.title);Text(money(totals.cash),color=OyoCss.success,fontSize=22.sp)
                                repository.wallets.forEach{w->MenuRow(w.name,"wallet",{openTransfer(source=w.id)},money(repository.walletBalance(w.id)));HorizontalDivider()}}
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Secondary("إضافة محفظة",{openForm("wallet")},Modifier.weight(1f))
                                Primary("تحويل",{openTransfer()},Modifier.weight(1f))
                            }
                            Panel(Modifier.fillMaxWidth()) { MenuRow("حسابات العملات","coins",{showPage("حسابات العملات")})
                                repository.currencyCash.links(repository.currencyCatalog,repository.currency.name).forEach{a->
                                    Text(a.name+" • "+a.balance,color=OyoCss.foreground)
                                }
                            }
                        }
                        "الأهداف والادخار"->{
                            if(repository.goals.isEmpty())Panel(Modifier.fillMaxWidth()){Text("لم تضف أهدافاً بعد.")}
                            repository.goals.forEach{g->Panel(Modifier.fillMaxWidth()){
                                Heading(g.name);val current=repository.walletBalance(g.walletId)
                                Text(money(current)+" من "+money(g.target))
                                LinearProgressIndicator(progress={ (current.toDouble()/g.target).coerceIn(0.0,1.0).toFloat() },modifier=Modifier.fillMaxWidth(),color=OyoCss.primary)
                                Secondary("تحويل إلى الادخار",{openTransfer(target=g.walletId)},Modifier.fillMaxWidth())
                            }}
                            Primary("إضافة هدف",{openForm("goal")},Modifier.fillMaxWidth())
                        }
                        "العملات","حسابات العملات"->CurrencyManagement(repository.currencyCatalog,repository.currencyLinks(),repository.durable&&!repository.saving,
                            {definition->repository.perform {addCurrency(definition)}},
                            {code,rate->repository.perform {updateCurrencyRate(code,rate)}},
                            repository.currencyCash,false,repository.durable&&!repository.saving,
                            {id,code,kind,amount,note->repository.perform {postCurrencyCash(id,code,kind,amount,note)}},
                            initialTab=if(page=="حسابات العملات")2 else 0,onBase={showPage("المحافظ والحسابات")})
                        "النسخ الاحتياطي والاستعادة"->PersonalBackup(repository)
                        "الإعدادات"->Panel(Modifier.fillMaxWidth()){
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("التنبيهات داخل التطبيق",Modifier.weight(1f));Switch(repository.profile.notifications,{ enabled -> scope.launch { settingsError = !repository.perform { saveProfile(profile.name,profile.phone,enabled) } } },enabled=!repository.saving)}
                            if(settingsError)Text("تعذر حفظ الإعدادات.",color=OyoCss.destructive)
                            PersonalNotificationControls()
                            Text("اللغة: العربية");Text("العملة: "+repository.currency.title);Text("الرصيد الافتتاحي: "+money(repository.openingBalance));Text("التخزين: "+if(repository.durable)"محلي" else "مؤقت")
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
                        Panel(Modifier.fillMaxWidth()) {
                            MenuRow("مزامنة الدفتر الشخصي","cloud",{ if(services!=null)showPage("ربط الحساب والمزامنة") else go(3) },syncStatus)
                        }
                        AmountBanner("رصيد الدفتر "+repository.currency.name,money(totals.cash),"wallet",
                            {showPage("المحافظ والحسابات")}) {
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                Column(Modifier.weight(1f)){Text("دخل هذا الشهر",fontSize=11.sp,color=Color.White.copy(alpha=0.9f))
                                    Text(money(repository.monthAmount(repository.month,PersonalKind.INCOME)),fontSize=14.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1)}
                                Column(Modifier.weight(1f)){Text("مصروف هذا الشهر",fontSize=11.sp,color=Color.White.copy(alpha=0.9f))
                                    Text(money(repository.monthAmount(repository.month,PersonalKind.EXPENSE)),fontSize=14.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1)}
                                Column(Modifier.weight(1f)){Text("المتبقي",fontSize=11.sp,color=Color.White.copy(alpha=0.9f))
                                    Text(money(repository.monthAmount(repository.month,PersonalKind.INCOME)-repository.monthAmount(repository.month,PersonalKind.EXPENSE)),fontSize=14.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1)}
                            }
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Metric("مصروفي هذا الشهر",repository.monthAmount(repository.month,PersonalKind.EXPENSE),"cart",OyoCss.destructive,Modifier.weight(1f)){month=repository.month;showPage("مصروفي هذا الشهر")}
                            Metric("دخل هذا الشهر",repository.monthAmount(repository.month,PersonalKind.INCOME),"coins",OyoCss.success,Modifier.weight(1f)){month=repository.month;showPage("التقارير المالية")}
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Metric("ديوني عليّ",totals.owed,"hand",OyoCss.destructive,Modifier.weight(1f)){debtPage(true)}
                            Metric("ديون الناس لي",totals.receivable,"hand",OyoCss.success,Modifier.weight(1f)){debtPage(false)}
                        }
                        Panel(Modifier.fillMaxWidth()) {
                            MenuRow("حسابات العملات","coins",{showPage("حسابات العملات")})
                            repository.currencyCash.links(repository.currencyCatalog,repository.currency.name).forEach{a->
                                Row(Modifier.fillMaxWidth()){Text(a.name,Modifier.weight(1f),color=OyoCss.mutedForeground);Text(a.balance,color=OyoCss.primary,fontWeight=FontWeight.Bold)}
                            }
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Heading("إجراءات سريعة")
                            Spacer(Modifier.weight(1f))
                            TextButton({go(4)}){ Text("جميع الخدمات") }
                        }
                        QuickActions(listOf(
                            OyoAction("إضافة دخل","plus","income"){openForm("income")},
                            OyoAction("إضافة مصروف","cart","expense"){openForm("expense")},
                            OyoAction("سداد دين","coins","paypick"){debtPage(true)},
                            OyoAction("تسجيل سلفة","hand","advance"){owed=true;openForm("advance")}
                        ),"personal")
                        Panel(Modifier.fillMaxWidth()){
                            Row(verticalAlignment=Alignment.CenterVertically){Heading("حركات "+repository.currency.name);Spacer(Modifier.weight(1f));TextButton({showPage("آخر الحركات")}){Text("عرض الكل")}}
                            if(repository.entries.isEmpty())Text("لا توجد حركات مسجلة بعد.",color=OyoCss.mutedForeground)
                            repository.entries.asReversed().take(4).forEachIndexed{i,e->if(i>0)HorizontalDivider();MovementRow(e){entry=e;showPage("تفاصيل العملية")}}
                        }
                    }
                    1->{
                        Panel(Modifier.fillMaxWidth()){
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Tile("calendar",dim=42);Column{Heading("الميزانية الشهرية");Text("تابع خطتك المالية لهذا الشهر",color=OyoCss.mutedForeground,fontSize=13.sp)}}
                        }
                        MonthPicker(month){month=it}
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            Metric("إجمالي الدخل",monthlyIncome,"coins",OyoCss.success,Modifier.weight(1f))
                            Metric("إجمالي المصروف",monthlyExpense,"cart",OyoCss.destructive,Modifier.weight(1f))
                            Metric("المتبقي",monthlyIncome-monthlyExpense,"wallet",OyoCss.primary,Modifier.weight(1f))
                        }
                        Panel(Modifier.fillMaxWidth()){
                            Heading("تفاصيل الميزانية")
                            val lines=repository.budgets.filter{it.month==month}
                            if(lines.isEmpty())Text("لا توجد بنود ميزانية لهذا الشهر.",color=OyoCss.mutedForeground)
                            lines.forEach{b->
                                val used=repository.monthAmount(month,PersonalKind.EXPENSE,b.category)
                                val ratio=used.toDouble()/b.limit
                                Row(Modifier.fillMaxWidth().clickable{category=b.category;openForm("budget")},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                                    Tile(categoryIcon(b.category),dim=32);Text(b.category,Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.Bold)
                                    Column(Modifier.weight(1.8f)){Text(money(used)+" من "+money(b.limit),fontSize=11.sp,color=OyoCss.mutedForeground);Spacer(Modifier.height(5.dp))
                                        LinearProgressIndicator(progress={ratio.coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth().height(7.dp),color=OyoCss.primary,trackColor=OyoCss.primarySoft)}
                                    Text((ratio*100).coerceAtMost(999999.0).toInt().toString()+"%",fontSize=12.sp,color=OyoCss.primary,modifier=Modifier.background(OyoCss.primarySoft,RoundedCornerShape(12.dp)).padding(4.dp))
                                }
                                HorizontalDivider()
                            }
                        }
                        Heading("تنبيه الميزانية")
                        val warning=repository.budgets.filter{it.month==month && repository.monthAmount(month,PersonalKind.EXPENSE,it.category).toDouble()/it.limit>=0.85}
                        if(warning.isEmpty())Panel(Modifier.fillMaxWidth()){Text("لا توجد تنبيهات ميزانية لهذا الشهر.",color=OyoCss.mutedForeground)}
                        warning.forEach{b->Panel(Modifier.fillMaxWidth()){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Glyph("warning",OyoCss.destructive);Text("المتبقي في "+b.category+": "+money(b.limit-repository.monthAmount(month,PersonalKind.EXPENSE,b.category)),color=OyoCss.destructive)}}}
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
                            if(total!=null) Metric("إجمالي الديون",total,"coins",if(owed)OyoCss.destructive else OyoCss.success,Modifier.weight(1f))
                            else Panel(Modifier.weight(1f)){Text("إجمالي الديون");Text("يتجاوز نطاق العرض العددي",color=OyoCss.destructive,fontSize=12.sp)}
                            Metric("القسط القادم",upcoming?.amount?:0,"calendar",OyoCss.destructive,Modifier.weight(1f))
                        }
                        Metric("المتبقي",remaining,"wallet",OyoCss.primary,Modifier.fillMaxWidth())
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OyoChip("ديوني عليّ", owed) { owed=true };OyoChip("ديون الناس لي", !owed) { owed=false }}
                        OutlinedTextField(query,{query=it.take(100)},Modifier.fillMaxWidth(),singleLine=true,label={Text("بحث بالاسم أو الهاتف")})
                        Heading("قائمة ديوني")
                        if(displayedDebts.isEmpty())Panel(Modifier.fillMaxWidth()){Text("لا توجد ديون مسجلة.",color=OyoCss.mutedForeground)}
                        displayedDebts.forEach{d->
                            val left=repository.debtBalance(d.id);val next=repository.nextInstallment(d.id);val late=next!=null&&next.dueDate<repository.today
                            Panel(Modifier.fillMaxWidth()){
                                Row(verticalAlignment=Alignment.CenterVertically){Tile("coins");Column(Modifier.weight(1f)){Text(d.name,fontWeight=FontWeight.Bold);Text(d.description,color=OyoCss.mutedForeground,fontSize=12.sp)}
                                    Text(if(left==0L)"مسدد" else if(late)"متأخر" else "نشط",color=if(late)OyoCss.destructive else OyoCss.success,fontSize=12.sp)}
                                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    Column(Modifier.weight(1f)){Text("المبلغ الأصلي",fontSize=11.sp,color=OyoCss.mutedForeground);Text(money(repository.debtOriginal(d.id)),fontSize=12.sp,fontWeight=FontWeight.Bold)}
                                    Column(Modifier.weight(1f)){Text("المتبقي",fontSize=11.sp,color=OyoCss.mutedForeground);Text(money(left),fontSize=12.sp,color=if(late)OyoCss.destructive else OyoCss.primary)}
                                    Column(Modifier.weight(1.2f)){Text("تاريخ الاستحقاق",fontSize=11.sp,color=OyoCss.mutedForeground);Text(next?.dueDate ?: "—",fontSize=12.sp)}
                                }
                                HorizontalDivider()
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    if(left>0)Secondary(if(owed)"سند صرف" else "سند قبض",{debt=d;openForm("settle")},Modifier.weight(1f))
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
                    4->{
                        if(exchange!=null) OyoDocumentActions(exchange)
                        Panel(Modifier.fillMaxWidth()){
                            MenuRow("الديون والأقساط","coins",{go(2)})
                            HorizontalDivider()
                            MenuRow("الميزانية","pie",{go(1)})
                            HorizontalDivider()
                            MenuRow("إضافة دخل","plus",{openForm("income")})
                            HorizontalDivider()
                            MenuRow("إضافة مصروف","cart",{openForm("expense")})
                            HorizontalDivider()
                            MenuRow("تحويل بين حساباتي","transfer",{openTransfer()})
                            HorizontalDivider()
                            MenuRow("المحافظ والحسابات","wallet",{showPage("المحافظ والحسابات")})
                        }
                    }
                    5->{
                        Panel(Modifier.fillMaxWidth()){
                            MenuRow("التقارير المالية","chart",{showPage("التقارير المالية")})
                            HorizontalDivider()
                            MenuRow("آخر الحركات","receipt",{showPage("آخر الحركات")})
                            HorizontalDivider()
                            MenuRow("الميزانية الشهرية","pie",{go(1)})
                            if(exchange!=null){
                                HorizontalDivider()
                                MenuRow("سجل المستندات المتبادلة","doc",{exchange("history")})
                            }
                        }
                    }
                    3->{
                        Panel(Modifier.fillMaxWidth()){
                            MenuRow(repository.profile.name.ifBlank{"الحساب الشخصي"},"person",{showPage("البيانات الشخصية")},repository.profile.phone)
                            HorizontalDivider(color=OyoCss.border)
                            MenuRow("تبديل الحساب","transfer",onChangeAccount,"الأفراد والأعمال")
                        }
                        Heading("الحساب والحماية")
                        Panel(Modifier.fillMaxWidth()){
                            MenuRow("النسخ الاحتياطي والاستعادة","cloud",{showPage("النسخ الاحتياطي والاستعادة")})
                            if(exchange!=null){HorizontalDivider(color=OyoCss.border);MenuRow("حساب أويو","person",{exchange("account")})}
                            if(services!=null){HorizontalDivider(color=OyoCss.border);MenuRow("ربط الحساب والمزامنة","cloud",{showPage("ربط الحساب والمزامنة")},syncStatus)}
                            HorizontalDivider(color=OyoCss.border)
                            MenuRow("الإشعارات","bell",{showPage("الإشعارات")})
                            HorizontalDivider(color=OyoCss.border)
                            MenuRow("الإعدادات","gear",{showPage("الإعدادات")})
                        }
                         Heading("إدارة الأموال")
                        Panel(Modifier.fillMaxWidth()){
                            val items=listOf("المحافظ والحسابات" to "wallet","العملات" to "coins","الأهداف والادخار" to "target","التقارير المالية" to "chart")
                            items.forEachIndexed{i,(label,icon)->if(i>0)HorizontalDivider(color=OyoCss.border);MenuRow(label,icon,{showPage(label)})}
                        }
                        Panel(Modifier.fillMaxWidth()){
                            MenuRow("مساعد أويو والدعم","info",{assistantOpen=true})
                            HorizontalDivider(color=OyoCss.border)
                            MenuRow("حول أويو","info",{showPage("حول أويو")})
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            OyoNavigation(listOf(0,4,5,3).map { OyoTab(it,tabs[it],tabIcons[it]) },if(tab==1||tab==2)4 else tab,"personal",::go,
                onQuickAdd = { quickAdd = true })
            if (quickAdd) OyoSheet(onDismiss = { quickAdd = false }, title = "إجراء سريع") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if(exchange!=null) OyoDocumentActions { route -> quickAdd=false;exchange(route) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ServiceTile("plus", "إضافة دخل", { quickAdd = false; openForm("income") }, compact = true, modifier = Modifier.weight(1f))
                        ServiceTile("cart", "إضافة مصروف", { quickAdd = false; openForm("expense") }, compact = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ServiceTile("transfer", "تحويل", { quickAdd = false; openTransfer() }, compact = true, modifier = Modifier.weight(1f))
                        ServiceTile("coins", "سداد دين", { quickAdd = false; debtPage(true) }, compact = true, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if(assistantOpen) OyoAssistantChat(null,repository,true){assistantOpen=false}
    form?.let{f->
        val selected=debt
        if(f=="settle"&&selected!=null)PersonalVoucherEditor(repository,selected){form=null}
        else PersonalForm(f,repository,owed,debt,month,category,transferSource,transferTarget,{form=null})
    }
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
        Column(Modifier.weight(1f)){Text(e.note.ifBlank{e.kind.title},fontSize=13.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis);Text(e.kind.title,fontSize=11.sp,color=OyoCss.mutedForeground)}
        Column(horizontalAlignment=Alignment.End){Text((if(neutral)"" else if(incoming(e.kind))"+" else "−")+money(e.amount),fontSize=13.sp,fontWeight=FontWeight.Bold,color=if(neutral)OyoCss.primary else if(incoming(e.kind))OyoCss.success else OyoCss.destructive);Text(personalDate(e.timestamp),fontSize=11.sp,color=OyoCss.mutedForeground)}
    }
}

@Composable private fun PersonalForm(kind:String,repo:PersonalRepository,initialOwed:Boolean,debt:PersonalDebt?,month:String,initialCategory:String,initialSource:String,initialTarget:String,onClose:()->Unit){
    var amount by remember(kind){mutableStateOf(if(kind=="budget")repo.budgets.find{it.month==month&&it.category==initialCategory}?.limit?.let { repo.displayAmount(it,false) }.orEmpty() else "")}
    var name by remember(kind){mutableStateOf(if(kind=="profile")repo.profile.name else if(kind=="budget")initialCategory else "")}
    var phone by remember(kind){mutableStateOf(if(kind=="profile")repo.profile.phone else "")}
    val identityDraft=remember(kind){PersonalProfileDraft(repo.profile)}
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
    val a=repo.parseAmount(amount)
    val scope=rememberCoroutineScope()
    fun save(targetRepo:PersonalRepository):Boolean=with(targetRepo){ when(kind){
        "profile"->if(identityDraft.valid)targetRepo.saveIdentity(identityDraft.identity(),identityDraft.phone) else false
        "wallet"->targetRepo.addWallet(id,name)
        "goal"->a?.let{targetRepo.addGoal(id,name,it)}?:false
        "budget"->a?.let{value->
            val categoryName=name.trim()
            if(!editingBudget&&targetRepo.budgets.any{it.month==month&&it.category==categoryName})false
            else targetRepo.setBudget(month,if(editingBudget)initialCategory else categoryName,value)
        }?:false
        "debt","advance"->a?.let{targetRepo.addDebt(id,name,phone,owed,it,normalized(due),note,if(installment.isBlank())0L else repo.parseAmount(installment)?:-1L,cash,wallet)}?:false
        "settle"->a?.let{if(debt==null)false else targetRepo.settleDebt(id,debt.id,it,wallet,note)}?:false
        "legacy"->a?.let{targetRepo.post(id,if(owed)PersonalKind.REPAY else PersonalKind.RECEIVE,it,note,wallet)}?:false
        "transfer"->a?.let{targetRepo.transfer(id,wallet,target,it,note)}?:false
        else->a?.let{targetRepo.post(id,if(kind=="income")PersonalKind.INCOME else PersonalKind.EXPENSE,it,note,wallet,cat)}?:false
    } }
    AlertDialog(onDismissRequest={if(!repo.saving)onClose()},title={Text(title)},text={
        Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(kind=="profile") {
                if(repo.profile.identity==null && repo.profile.name.isNotBlank()) Text("الاسم الحالي: "+repo.profile.name,color=OyoCss.mutedForeground)
                PersonalDetailsFields(identityDraft,!repo.saving,error)
            }
            if(kind in listOf("debt","advance","wallet","goal","budget"))OutlinedTextField(name,{name=it.take(120);error=false},label={Text(if(kind=="budget")"اسم البند / التصنيف" else "الاسم")},singleLine=true,modifier=Modifier.fillMaxWidth(),readOnly=editingBudget,enabled=!repo.saving)
            if(kind in listOf("debt","advance"))OutlinedTextField(phone,{phone=it.take(40)},label={Text("رقم الهاتف")},singleLine=true)
            if(kind !in listOf("profile","wallet"))OutlinedTextField(amount,{amount=it.take(19);error=false},label={Text("المبلغ ("+repo.currency.symbol+")")},singleLine=true)
            if(kind=="expense"){
                Text("التصنيف")
                (categories+repo.budgets.map{it.category}).distinct().forEach{c->OyoChip(c, cat==c) { cat=c }}
            }
            if(kind=="debt"||kind=="advance"){
                Row{OyoChip("عليّ", owed) { owed=true };Spacer(Modifier.width(5.dp));OyoChip("لي", !owed) { owed=false }}
                Row(verticalAlignment=Alignment.CenterVertically){Text("سلفة نقدية جديدة (لا دين سابق)",Modifier.weight(1f));Switch(cash,{cash=it})}
                OutlinedTextField(due,{due=it.take(10)},label={Text("تاريخ الاستحقاق YYYY-MM-DD")},singleLine=true)
                OutlinedTextField(installment,{installment=it.take(19)},label={Text("مبلغ القسط الشهري — اختياري")},singleLine=true)
            }
            if(kind in listOf("income","expense","settle","legacy","transfer")||((kind=="debt"||kind=="advance")&&cash)){
                Text(if(kind=="transfer")"من محفظة" else "المحفظة")
                repo.wallets.forEach{w->
                    OyoChip(w.name+" · "+money(repo.walletBalance(w.id)), wallet==w.id) {
                        if (repo.saving) return@OyoChip
                        wallet=w.id
                        if(kind=="transfer"&&target==wallet)target=repo.wallets.firstOrNull{it.id!=wallet}?.id.orEmpty()
                        error=false
                    }
                }
            }
            if(kind=="transfer"){Text("إلى محفظة");repo.wallets.filter{it.id!=wallet}.forEach{w->FilterChip(target==w.id,{target=w.id;error=false},label={Text(w.name)},enabled=!repo.saving)};if(repo.wallets.size<2)Text("أضف محفظة أخرى أولاً.",color=OyoCss.destructive)}
            if(kind in listOf("income","expense","debt","advance","settle","legacy","transfer"))OutlinedTextField(note,{note=it.take(240)},label={Text("البيان")})
            if(error)Text(if(kind=="budget"&&!editingBudget&&repo.budgets.any{it.month==month&&it.category==name.trim()})"البند موجود. اختره من قائمة الميزانية لتعديله." else "تعذر الحفظ. تحقق من البيانات والرصيد والاستحقاق أو أعد فتح التطبيق.",color=OyoCss.destructive)
        }
    },confirmButton={TextButton(onClick={scope.launch { if(repo.perform { save(this) })onClose() else error=true }},enabled=!repo.saving&&id.isNotBlank()&&(kind!="transfer"||(wallet!=target&&target.isNotBlank()))&&(kind in listOf("profile","wallet")||(a!=null&&a>0L))){Text("حفظ")}},dismissButton={TextButton(onClick=onClose,enabled=!repo.saving){Text("إلغاء")}})
}

@Composable internal fun PersonalBackup(repo:PersonalRepository){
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
        val drive = LocalGoogleDriveBackup.current
        var manual by remember { mutableStateOf(false) }
        if (drive != null) {
            val driveBook = remember(repo) { personalDriveBook(repo) }
            drive.Controls(driveBook)
            TextButton(onClick={manual = !manual}) { Text(if (manual) "إخفاء النسخ اليدوي" else "خيارات النسخ اليدوي") }
        }
        if (drive == null) Text("Google Drive غير متاح على هذه المنصة. يمكنك حفظ نسخة محلية.", style = MaterialTheme.typography.bodySmall)
        if (drive == null || manual) {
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
    Panel(modifier = modifier) {
        Column(Modifier.padding(16.dp)){Text(label,fontSize=13.sp,color=OyoCss.mutedForeground);Spacer(Modifier.height(6.dp));Text(value,fontSize=18.sp,fontWeight=FontWeight.Bold,color=color)}
    }
}

