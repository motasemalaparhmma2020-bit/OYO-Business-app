package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.model.*

internal fun Long.rials():String {
    val value=toFormattedMoney()
    val main=value.substringBefore(" ").substringBefore(".").removePrefix("-")
    return value.replaceFirst(main,main.reversed().chunked(3).joinToString(",").reversed())
}

@Composable private fun RowScope.Figure(label:String,amount:Long?,open:()->Unit) {
    Column(Modifier.weight(1f).heightIn(min=48.dp).clickable(role=Role.Button,onClick=open)){
        Text(label,fontSize=12.sp,lineHeight=19.sp,color=Color.White)
        Text(amount?.rials() ?: "غير متاح",fontSize=16.sp,lineHeight=22.sp,color=Color.White,fontWeight=FontWeight.Bold)
    }
}

@Composable
internal fun DashboardScreen(repository:BusinessRepository,open:(Int)->Unit) {
    val invoices=repository.invoices
    fun net(original:Invoice.InvoiceType,reversal:Invoice.InvoiceType)=runCatching {
        invoices.filter { it.status==Invoice.InvoiceStatus.COMPLETED }.fold(0L) { sum,i ->
            checkedAdd(sum,when(i.type){original->i.totalAmount;reversal->-i.totalAmount;else->0L})
        }
    }.getOrNull()
    val sales=net(Invoice.InvoiceType.SALE,Invoice.InvoiceType.SALE_RETURN)
    val buys=net(Invoice.InvoiceType.PURCHASE,Invoice.InvoiceType.PURCHASE_RETURN)
    val profit=runCatching { repository.accountingEngine.financialReport().netProfit }.getOrNull()
    val inventory=runCatching { repository.products.fold(0L){s,p->checkedAdd(s,p.inventoryValue)} }.getOrNull()
    val history=repository.accountingEngine.getJournalEntries().asReversed()
    var details by remember { mutableStateOf<JournalEntry?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)){
        AmountBanner("رصيد الصندوق الرئيسي",repository.cashBalance.rials(),"wallet",{open(7)}){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                Figure("صافي المبيعات",sales){open(11)}
                Figure("صافي المشتريات",buys){open(12)}
                Figure("صافي الربح",profit){open(5)}
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            MenuRow("حسابات العملات","coins",{open(16)})
            repository.currencyLinks().filter{it.cashCode!=null}.forEach{a->
                Row(Modifier.fillMaxWidth()){Text(a.name,Modifier.weight(1f),color=Muted);Text(a.balance,color=Blue,fontWeight=FontWeight.Bold)}
            }
        }
        Heading("إجراءات سريعة")
        QuickActions(listOf(
            OyoAction("فاتورة بيع","cart","sale"){open(1)},
            OyoAction("فاتورة شراء","receipt","purchase"){open(3)},
            OyoAction("سند قبض","hand","receive"){open(13)},
            OyoAction("سند صرف","transfer","pay"){open(14)}
        ),"business")
        QuickActions(listOf(
            OyoAction("الأطراف","person","contacts"){open(4)},
            OyoAction("الفواتير","receipt","documents"){open(8)},
            OyoAction("الصناديق","wallet","funds"){open(7)},
            OyoAction("خدمات أويو","spark","services"){open(15)}
        ),"business")
        Panel(Modifier.fillMaxWidth()) {
            MenuRow("قيمة المخزون","box",{open(2)},inventory?.rials() ?: "تعذّر الحساب")
        }
        Panel(Modifier.fillMaxWidth()){
            Row(verticalAlignment=Alignment.CenterVertically){
                Heading("آخر الحركات");Spacer(Modifier.weight(1f))
                TextButton({open(9)}){Text("عرض الكل")}
            }
            if(history.isEmpty())Text("ستظهر القيود هنا بعد تسجيل أول حركة.",color=Muted)
            history.take(4).forEachIndexed { i,e->
                if(i>0)HorizontalDivider()
                EntryRow(e){details=e}
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    details?.let { EntryDetails(it){details=null} }
}

@Composable private fun EntryRow(entry:JournalEntry,open:()->Unit){
    val funds=BusinessRepository.FundsAccount.entries.map { it.accountId }
    val cash=entry.lines.filter { it.accountId in funds }.fold(0L){s,line -> checkedAdd(s,line.debit-line.credit)}
    val amount=if(cash!=0L)cash else entry.lines.fold(0L){s,line->checkedAdd(s,line.debit)}
    Row(Modifier.fillMaxWidth().testTag("journal-"+entry.id).clickable(role=Role.Button,onClick=open)
        .heightIn(min=53.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        Tile(if(cash==0L)"receipt" else "wallet",dim=34)
        Column(Modifier.weight(1f)){
            Text(entry.description.ifBlank { "قيد يومية" },fontSize=14.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if(cash==0L)"قيمة القيد" else "صافي النقدية",color=Muted,fontSize=11.sp)
        }
        Column(horizontalAlignment=Alignment.End){
            Text((if(cash>0)"+" else "")+amount.rials(),fontWeight=FontWeight.Bold,fontSize=13.sp,
                color=if(cash>0)Green else if(cash<0)Red else Blue)
            Text(personalDate(entry.timestamp),color=Muted,fontSize=11.sp)
        }
    }
}

@Composable private fun EntryDetails(entry:JournalEntry,close:()->Unit){
    AlertDialog(onDismissRequest=close,title={Text("تفاصيل الحركة")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text(entry.description,fontWeight=FontWeight.Bold)
            Text(entry.id,color=Muted)
            Text(personalDate(entry.timestamp))
            entry.lines.forEach { line ->
                HorizontalDivider()
                Text(line.accountName)
                Text(if(line.debit!=0L)"مدين  "+line.debit.rials() else "دائن  "+line.credit.rials(),color=Blue)
            }
        }
    },confirmButton={TextButton(close){Text("إغلاق")}})
}

@Composable internal fun JournalList(repo:BusinessRepository){
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<JournalEntry?>(null) }
    val rows=repo.accountingEngine.getJournalEntries().asReversed().filter { entry ->
        entry.id.contains(query,true)||entry.description.contains(query,true)||entry.lines.any { it.accountName.contains(query,true) }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item { OutlinedTextField(query,{query=it.take(100)},singleLine=true,label={Text("اسم الحساب أو رقم القيد أو البيان")},modifier=Modifier.fillMaxWidth()) }
        if(rows.isEmpty())item {Text("لا توجد حركات مطابقة",color=Muted)}
        items(rows,key={it.id}){e->Panel(Modifier.fillMaxWidth()){EntryRow(e){detail=e}}}
    }
    detail?.let { EntryDetails(it){detail=null} }
}
