package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.ui.theme.*
import kotlin.time.Clock
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

internal fun Long.rials():String {
    val value=toFormattedMoney()
    val main=value.substringBefore(" ").substringBefore(".").removePrefix("-")
    return value.replaceFirst(main,main.reversed().chunked(3).joinToString(",").reversed())
}

private const val OYO_DAY = 86_400_000L
private const val OYO_OFFSET = 10_800_000L // Yemen time, UTC+3, same convention as personalDate().
private fun dayStart(now: Long): Long = ((now + OYO_OFFSET) / OYO_DAY) * OYO_DAY - OYO_OFFSET
private fun Long.amountText(): String = moneyText(this)

// ---------------------------------------------------------------------------
// Home hero: today's sales, cash, receivables, yesterday comparison and chart
// ---------------------------------------------------------------------------
@Composable
private fun HeroFigure(label: String, icon: String, value: Long?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.oyoTap(onClick).heightIn(min = 44.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Glyph(icon, Color.White, Modifier.size(14.dp))
            Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Text(value?.let { it.amountText() + " ريال" } ?: "غير متاح", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Keeps large amounts inside the hero on 320dp screens instead of clipping digits. */
private fun heroAmountSize(text: String) = when {
    text.length > 14 -> 20.sp
    text.length > 11 -> 24.sp
    text.length > 8 -> 28.sp
    else -> 36.sp
}

@Composable
private fun HeroCard(salesToday: Long?, cash: Long?, receivables: Long?, change: Int?, series: List<Long>,
    onSales: () -> Unit, onCash: () -> Unit, onReceivables: () -> Unit) {
    val white = Color.White
    val salesText = salesToday?.amountText() ?: "غير متاح"
    Column(Modifier.fillMaxWidth()
        .shadow(OyoElevation.fab, OyoRadius.heroShape, clip = false, spotColor = OyoPrimary)
        .background(OyoGradientBrush, OyoRadius.heroShape).clip(OyoRadius.heroShape)
        .padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.oyoTap(onSales),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph("store", white, Modifier.size(18.dp))
                    Text("مبيعات اليوم", fontSize = 13.sp, color = white.copy(alpha = 0.9f))
                }
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
                    Text(salesText, fontSize = heroAmountSize(salesText), lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(4.dp))
                    // Reference (index.tsx:86) renders the unit as "ريال" at text-lg (18px).
                    Text("ريال", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = white,
                        modifier = Modifier.padding(bottom = 4.dp))
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = white.copy(alpha = 0.28f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroFigure("النقد المتاح", "wallet", cash, onCash, Modifier.weight(1f))
                    Box(Modifier.width(1.dp).height(34.dp).background(white.copy(alpha = 0.28f)))
                    HeroFigure("ذمم مدينة", "hand", receivables, onReceivables,
                        Modifier.weight(1f).padding(start = 10.dp))
                }
            }
            Box(Modifier.padding(start = 10.dp).width(1.dp).height(108.dp).background(white.copy(alpha = 0.28f)))
            Column(Modifier.width(102.dp).padding(start = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("مقارنة بالأمس", fontSize = 11.sp, color = white.copy(alpha = 0.9f), textAlign = TextAlign.Center,
                    maxLines = 1)
                Spacer(Modifier.height(5.dp))
                if (change != null) {
                    val up = change >= 0
                    Row(Modifier.clip(OyoRadius.pillShape).background(white.copy(alpha = 0.15f))
                        .border(1.dp, white.copy(alpha = 0.5f), OyoRadius.pillShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Glyph(if (up) "arrowUp" else "arrowDown", white, Modifier.size(11.dp))
                        Text((if (up) "+" else "") + change + "%", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = white, maxLines = 1)
                    }
                } else {
                    Text("لا بيانات كافية للمقارنة", fontSize = 9.sp, lineHeight = 12.sp,
                        color = white.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(8.dp))
                MiniSparkline(series, Modifier.fillMaxWidth().height(52.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Weekly store performance
// ---------------------------------------------------------------------------
@Composable
private fun WeeklyCard(currentWeek: Long?, previousWeek: Long?, designSeed: Boolean, open: () -> Unit) {
    val change = if (currentWeek != null && previousWeek != null && previousWeek > 0)
        (((currentWeek - previousWeek) * 100) / previousWeek).toInt()
    else if (designSeed && currentWeek != null && currentWeek > 0) 12 else null
    Row(Modifier.fillMaxWidth().oyoTap(open).oyoCard().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            // Reference: text-lg (18px) bold title, text-sm muted subtitle (index.tsx:120-123).
            Text("أداء متجرك هذا الأسبوع", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("المبيعات", fontSize = 14.sp, color = OyoCss.mutedForeground, maxLines = 1)
                if (change != null) {
                    Text((if (change >= 0) "↑ " else "↓ ") + (if (change >= 0) change else -change) + "%",
                        fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        color = if (change >= 0) OyoCss.success else OyoCss.destructive, maxLines = 1)
                    Text("مقارنة بالأسبوع الماضي", fontSize = 14.sp, color = OyoCss.mutedForeground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Text("سجّل مبيعاتك لمقارنة الأداء", fontSize = 14.sp, color = OyoCss.mutedForeground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Reference: size-12 rounded-2xl (48px / 22px) on primary-soft, icon size-7 (28px).
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(OyoRadius.card)).background(OyoCss.primarySoft),
            contentAlignment = Alignment.Center) {
            Glyph("trend", OyoCss.primary, Modifier.size(28.dp))
        }
        Glyph("back", OyoCss.mutedForeground, Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------------------
// Smart entry card (opens the central OYO assistant)
// ---------------------------------------------------------------------------
@Composable
private fun SmartEntryCard(open: () -> Unit) {
    Row(Modifier.fillMaxWidth().oyoTap(open)
        .clip(RoundedCornerShape(OyoRadius.card)).background(OyoCss.primarySoft).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Glyph("camera", OyoCss.primary, Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("إدخال ذكي", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Text("صوّر مستنداً أو استورد ملفاً", fontSize = 13.sp, color = OyoCss.mutedForeground)
        }
        Glyph("chevronLeft", OyoCss.primary, Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------------------
// Services grid (every tile opens a real section)
// ---------------------------------------------------------------------------
@Composable
private fun HomeServices(open: (Int) -> Unit, ids: List<String>, onCustomize: (() -> Unit)?) {
    // Reference always shows the "تخصيص" link to /customize (index.tsx:132-137).
    SectionTitle("خدماتي", action = {
        Row(Modifier.clip(OyoRadius.pillShape).oyoTap({ onCustomize?.invoke() ?: open(15) })
            .padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("تخصيص", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primary)
            Glyph("chevronLeft", OyoCss.primary, Modifier.size(16.dp))
        }
    })
    val services = ids.mapNotNull { id -> OyoHomeServiceCatalog.firstOrNull { it.id == id } }
    // Reference grid: grid-cols-3 gap-3 (12px).
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        services.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { service ->
                    ServiceTile(service.icon, service.label, { open(service.tab) }, modifier = Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Recent operations
// ---------------------------------------------------------------------------
@Composable
private fun RecentEntries(entries: List<JournalEntry>, openAll: () -> Unit, openEntry: (JournalEntry) -> Unit) {
    SectionTitle("آخر العمليات", action = {
        Row(Modifier.clip(OyoRadius.pillShape).oyoTap(openAll)
            .padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("عرض الكل", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primary)
            Glyph("chevronLeft", OyoCss.primary, Modifier.size(14.dp))
        }
    })
    Panel(Modifier.fillMaxWidth()) {
        if (entries.isEmpty()) {
            EmptyState("ستظهر العمليات هنا بعد أول حركة", "كل قيد محاسبي يُسجَّل تلقائيًا", "receipt")
        }
        entries.forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(color = OyoCss.border)
            EntryRow(e) { openEntry(e) }
        }
    }
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------
@Composable
internal fun DashboardScreen(repository:BusinessRepository,open:(Int)->Unit,
    homeServiceIds:List<String> = DefaultHomeServiceIds, onCustomizeServices:(()->Unit)? = null,
    onWeeklyPerformance:(()->Unit)? = null, onSmartEntry:(()->Unit)? = null, demoMode:Boolean = false) {
    val invoices=repository.invoices
    fun net(original:Invoice.InvoiceType,reversal:Invoice.InvoiceType,from:Long?=null,to:Long?=null)=runCatching {
        invoices.filter { it.status==Invoice.InvoiceStatus.COMPLETED &&
            (from==null || it.timestamp>=from) && (to==null || it.timestamp<to) }.fold(0L) { sum,i ->
            checkedAdd(sum,when(i.type){original->i.totalAmount;reversal->-i.totalAmount;else->0L})
        }
    }.getOrNull()
    val now=remember { Clock.System.now().toEpochMilliseconds() }
    val todayStart=dayStart(now)
    // Compare the same elapsed slice of yesterday, not a partial day against a full day.
    val elapsed=now-todayStart
    val salesToday=net(Invoice.InvoiceType.SALE,Invoice.InvoiceType.SALE_RETURN,todayStart,todayStart+OYO_DAY)
    val salesYesterday=net(Invoice.InvoiceType.SALE,Invoice.InvoiceType.SALE_RETURN,todayStart-OYO_DAY,todayStart-OYO_DAY+elapsed)
    val change=if(salesToday!=null && salesYesterday!=null && salesYesterday>0)
        (((salesToday-salesYesterday)*100)/salesYesterday).toInt() else null
    val series=(6 downTo 0).map { d ->
        val start=todayStart-d*OYO_DAY
        net(Invoice.InvoiceType.SALE,Invoice.InvoiceType.SALE_RETURN,start,start+OYO_DAY) ?: 0L
    }
    val currentWeek=runCatching { series.fold(0L,::checkedAdd) }.getOrNull()
    val previousWeek=runCatching { (7..13).fold(0L) { acc,d ->
        val start=todayStart-d*OYO_DAY
        checkedAdd(acc,net(Invoice.InvoiceType.SALE,Invoice.InvoiceType.SALE_RETURN,start,start+OYO_DAY) ?: 0L)
    } }.getOrNull()
    // Available cash across the base-currency funds (cash, wallet, bank), not just one account.
    val cash=runCatching {
        BusinessRepository.FundsAccount.entries.fold(0L) { sum,account -> checkedAdd(sum,repository.fundsBalance(account)) }
    }.getOrNull()
    val receivables=runCatching {
        repository.contacts.filter { it.type==Contact.ContactType.CUSTOMER && it.balance>0 }
            .fold(0L) { sum,c -> checkedAdd(sum,c.balance) }
    }.getOrNull()
    val history=repository.accountingEngine.getJournalEntries().asReversed()
    var details by remember { mutableStateOf<JournalEntry?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)){
        HeroCard(salesToday,cash,receivables,change,series,
            onSales={open(11)},onCash={open(7)},onReceivables={open(4)})
        WeeklyCard(currentWeek,previousWeek,demoMode){onWeeklyPerformance?.invoke() ?: open(5)}
        Spacer(Modifier.height(8.dp))
        SmartEntryCard { onSmartEntry?.invoke() ?: open(18) }
        Spacer(Modifier.height(8.dp))
        HomeServices(open, homeServiceIds, onCustomizeServices)
        Spacer(Modifier.height(8.dp))
        RecentEntries(history.take(2),{open(9)}){details=it}
        // Reference footer (index.tsx:174). Only shown with demo data — with real ledgers the
        // claim "الأرقام المعروضة بيانات تجريبية" would be false, so it stays out of that mode.
        if (demoMode) {
            Text("الأرقام المعروضة بيانات تجريبية", fontSize = 12.sp, color = OyoCss.mutedForeground,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
    details?.let { EntryDetails(it){details=null} }
}

@Composable private fun EntryRow(entry:JournalEntry,open:()->Unit){
    val cash=entry.cashMovement()
    val amount=if(cash!=0L)cash else entry.lines.fold(0L){s,line->checkedAdd(s,line.debit)}
    Row(Modifier.fillMaxWidth().testTag("journal-"+entry.id).oyoTap(open)
        .heightIn(min=60.dp).padding(vertical = 4.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(10.dp)){
        // Reference row: bare size-7 (28px) icon in primary-deep, no tinted container (index.tsx:161-162).
        Box(Modifier.size(28.dp),contentAlignment=Alignment.Center){
            Glyph(if(cash==0L)"receipt" else "wallet",OyoCss.primaryDeep,Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f)){
            Text(entry.description.ifBlank { "قيد يومية" },fontSize=14.sp,fontWeight=FontWeight.SemiBold,
                color=OyoCss.foreground,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if(cash==0L)"قيمة القيد" else "صافي النقدية",color=OyoCss.mutedForeground,fontSize=12.sp)
        }
        Column(horizontalAlignment=Alignment.End){
            Text((if(cash>0)"+" else "")+amount.rials(),fontWeight=FontWeight.Bold,fontSize=14.sp,
                color=if(cash>0)OyoCss.success else if(cash<0)OyoCss.destructive else OyoCss.primary,maxLines=1)
            Text(personalDate(entry.timestamp),color=OyoCss.mutedForeground,fontSize=12.sp)
        }
    }
}

@Composable private fun EntryDetails(entry:JournalEntry,close:()->Unit){
    AlertDialog(onDismissRequest=close,title={Text("تفاصيل الحركة")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text(entry.description,fontWeight=FontWeight.Bold)
            Text(entry.id,color=OyoCss.mutedForeground)
            Text(personalDate(entry.timestamp))
            entry.lines.forEach { line ->
                HorizontalDivider(color = OyoCss.border)
                Text(line.accountName)
                Text(if(line.debit!=0L)"مدين  "+line.debit.rials() else "دائن  "+line.credit.rials(),color=OyoCss.primary)
            }
        }
    },confirmButton={TextButton(close){Text("إغلاق")}})
}

internal enum class JournalCategory(val label: String) {
    ALL("الكل"), SALES("مبيعات"), PURCHASES("مشتريات"), RECEIPTS("قبض"), PAYMENTS("صرف"), OTHER("أخرى")
}

internal enum class JournalPeriod(val label: String) {
    ALL("كل الفترات"), TODAY("اليوم"), WEEK("آخر 7 أيام"), MONTH("هذا الشهر")
}

internal enum class JournalDirection(val label: String) {
    ALL("الكل"), INCOMING("وارد"), OUTGOING("صادر")
}

internal fun journalCategory(description: String): JournalCategory = when {
    description.contains("سند قبض") -> JournalCategory.RECEIPTS
    description.contains("سند صرف") -> JournalCategory.PAYMENTS
    description.contains("بيع") || description.contains("مبيعات") -> JournalCategory.SALES
    description.contains("شراء") || description.contains("مشريات") || description.contains("مشتريات") ->
        JournalCategory.PURCHASES
    else -> JournalCategory.OTHER
}

private fun JournalEntry.cashMovement(): Long {
    val funds = BusinessRepository.FundsAccount.entries.map { it.accountId }.toSet()
    return lines.filter { it.accountId in funds }.fold(0L) { total, line ->
        checkedAdd(total, line.debit - line.credit)
    }
}

@Composable internal fun JournalList(repo:BusinessRepository, onNew: (() -> Unit)? = null){
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(JournalCategory.ALL) }
    var period by remember { mutableStateOf(JournalPeriod.ALL) }
    var direction by remember { mutableStateOf(JournalDirection.ALL) }
    var detail by remember { mutableStateOf<JournalEntry?>(null) }
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    val todayStart = dayStart(now)
    val currentMonth = personalDate(now).take(7)
    val rows=repo.accountingEngine.getJournalEntries().asReversed().filter { entry ->
        val search = query.trim()
        val textMatch = search.isEmpty() || entry.id.contains(search,true) ||
            entry.description.contains(search,true) || entry.lines.any { it.accountName.contains(search,true) }
        val categoryMatch = category == JournalCategory.ALL || journalCategory(entry.description) == category
        val periodMatch = when (period) {
            JournalPeriod.ALL -> true
            JournalPeriod.TODAY -> entry.timestamp in todayStart until todayStart + OYO_DAY
            JournalPeriod.WEEK -> entry.timestamp in (todayStart - 6 * OYO_DAY) until todayStart + OYO_DAY
            JournalPeriod.MONTH -> personalDate(entry.timestamp).take(7) == currentMonth
        }
        val cash = entry.cashMovement()
        val directionMatch = when (direction) {
            JournalDirection.ALL -> true
            JournalDirection.INCOMING -> cash > 0
            JournalDirection.OUTGOING -> cash < 0
        }
        textMatch && categoryMatch && periodMatch && directionMatch
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph("chart", OyoCss.primary, Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("آخر العمليات التجارية", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("كل قيد في دفتر اليومية", fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
                if (onNew != null) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(OyoCss.primary).oyoTap(onClick = { onNew() }),
                        contentAlignment = Alignment.Center) {
                        Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(query, { query = it.take(100) }, singleLine = true, shape = OyoRadius.cardShape,
                leadingIcon = { Glyph("search", OyoCss.mutedForeground, Modifier.size(18.dp)) },
                label = { Text("اسم الحساب أو رقم القيد أو البيان") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JournalCategory.entries.forEach { option ->
                        OyoChip(option.label, category == option) { category = option }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JournalPeriod.entries.forEach { option ->
                        OyoChip(option.label, period == option) { period = option }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JournalDirection.entries.forEach { option ->
                        OyoChip(option.label, direction == option) { direction = option }
                    }
                }
                Text("${rows.size} عملية", fontSize = 12.sp, color = OyoCss.mutedForeground)
            }
        }
        if(rows.isEmpty())item { EmptyState("لا توجد حركات مطابقة", icon = "search") }
        items(rows,key={it.id}){e->Panel(Modifier.fillMaxWidth()){EntryRow(e){detail=e}}}
        item { Spacer(Modifier.height(8.dp)) }
    }
    detail?.let { EntryDetails(it){detail=null} }
}
