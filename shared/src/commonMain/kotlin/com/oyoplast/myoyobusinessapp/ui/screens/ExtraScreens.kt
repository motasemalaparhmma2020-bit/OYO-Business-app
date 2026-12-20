package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import kotlin.time.Clock

// ---------------------------------------------------------------------------
// Splash — port of src/routes/splash.tsx
// ---------------------------------------------------------------------------

private val SplashModules = listOf(
    "نقاط البيع" to "cart",
    "المخزون" to "boxes",
    "المحاسبة" to "coins",
    "التقارير" to "report",
    "وكيل AI" to "grid",
)

private val SplashTraits = listOf("سريع", "آمن", "يعمل بدون إنترنت", "متعدد الفروع")

/** Reference splash: brand block, five module tiles, hero mark, progress and traits. */
@Composable
internal fun OyoSplashScreen(onDone: () -> Unit) {
    var progress by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (progress < 100) {
            kotlinx.coroutines.delay(60)
            progress = (progress + 8).coerceAtMost(100)
        }
        kotlinx.coroutines.delay(160)
        onDone()
    }
    Column(Modifier.fillMaxSize().background(OyoCss.background)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("OYO", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
        Text("Business OS", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = OyoCss.foreground)
        Spacer(Modifier.height(20.dp))
        Text("منظومة أويو للأعمال", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        Text("نظام تجاري ومحاسبي متكامل متعدد القطاعات", fontSize = 14.sp,
            color = OyoCss.mutedForeground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SplashModules.forEach { (label, icon) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(OyoCss.card),
                        contentAlignment = Alignment.Center) { Glyph(icon, OyoCss.primary, Modifier.size(24.dp)) }
                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(50)).background(OyoCss.primarySoft))
            Box(Modifier.size(136.dp).clip(RoundedCornerShape(50)).background(OyoCss.card))
            Glyph("store", OyoCss.primary, Modifier.size(72.dp))
        }
        Spacer(Modifier.height(28.dp))
        Text("جاري تجهيز النظام...", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(OyoCss.primarySoft)) {
            Box(Modifier.fillMaxWidth(progress / 100f).height(8.dp).clip(RoundedCornerShape(50))
                .background(OyoCss.primary))
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SplashTraits.forEach { trait ->
                Row(Modifier.clip(RoundedCornerShape(50)).background(OyoCss.card)
                    .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Glyph("check", OyoCss.primary, Modifier.size(14.dp))
                    Text(trait, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Product search — port of src/routes/product-search.tsx
// ---------------------------------------------------------------------------

private enum class SearchSort(val label: String) {
    POPULAR("الأكثر استخدامًا"), PRICE_ASC("السعر: من الأقل"),
    PRICE_DESC("السعر: من الأعلى"), NAME("الاسم")
}

@Composable
internal fun ProductSearchScreen(repository: BusinessRepository, onBack: () -> Unit,
    onSell: (Product) -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SearchSort.POPULAR) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Product?>(null) }
    val favourites = remember { mutableStateListOf<String>() }
    val categories = remember(repository.products) {
        repository.products.map { it.category }.filter { it.isNotBlank() }.distinct()
    }
    val results = repository.products.filter {
        (category.isEmpty() || it.category == category) &&
            (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) ||
                it.barcode.contains(query.trim()))
    }.let { list ->
        when (sort) {
            SearchSort.POPULAR -> list.sortedBy { it.name }
            SearchSort.PRICE_ASC -> list.sortedBy { it.sellPrice }
            SearchSort.PRICE_DESC -> list.sortedByDescending { it.sellPrice }
            SearchSort.NAME -> list.sortedBy { it.name }
        }
    }
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("البحث عن الأصناف", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = OyoCss.foreground)
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f).height(48.dp).oyoCard().padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Glyph("search", OyoCss.primary, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(query, { query = it }, singleLine = true, modifier = Modifier.weight(1f),
                        textStyle = TextStyle(fontSize = 15.sp, color = OyoCss.foreground),
                        decorationBox = { inner ->
                            if (query.isEmpty()) Text("اكتب اسم الصنف", fontSize = 15.sp, color = OyoCss.mutedForeground)
                            inner()
                        })
                }
                Box(Modifier.size(48.dp).oyoCard().clickable(role = Role.Button) { sheet = "scan" },
                    contentAlignment = Alignment.Center) { Glyph("scan", OyoCss.primary, Modifier.size(22.dp)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f).height(44.dp).oyoCard().clickable(role = Role.Button) { sheet = "category" }
                    .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (category.isEmpty()) "كل الفئات" else category, Modifier.weight(1f),
                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = OyoCss.foreground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Glyph("chevronDown", OyoCss.primary, Modifier.size(14.dp))
                }
                Row(Modifier.weight(1f).height(44.dp).oyoCard().clickable(role = Role.Button) { sheet = "sort" }
                    .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("الترتيب: ${sort.label}", Modifier.weight(1f), fontSize = 13.sp,
                        fontWeight = FontWeight.Medium, color = OyoCss.foreground, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Glyph("chevronDown", OyoCss.primary, Modifier.size(14.dp))
                }
            }
            Text(if (query.isBlank()) "كل الأصناف (${results.size})" else "نتائج البحث (${results.size})",
                fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                modifier = Modifier.padding(top = 4.dp))
            if (results.isEmpty()) {
                Panel(Modifier.fillMaxWidth()) { EmptyState("لا يوجد صنف مطابق", "جرّب كلمة أخرى", "box") }
            }
            results.forEach { product ->
                val fav = product.id in favourites
                Row(Modifier.fillMaxWidth().oyoCard().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.weight(1f).clickable(role = Role.Button) { detail = product },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProductImage(product, dim = 56.dp, rounded = 12.dp)
                        Column(Modifier.weight(1f)) {
                            Text(product.name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${product.category} · ${product.unit}", fontSize = 12.sp,
                                color = OyoCss.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(product.sellPrice.rials(), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = OyoCss.foreground)
                            Text("متوفر: ${product.stockQuantity}", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                color = OyoCss.success)
                        }
                    }
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button) {
                            if (fav) favourites.remove(product.id) else favourites.add(product.id)
                        }, contentAlignment = Alignment.Center) {
                        Glyph("spark", if (fav) OyoCss.primary else OyoCss.mutedForeground,
                            Modifier.size(20.dp), filled = fav)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    if (sheet == "category") OyoSheet({ sheet = null }, "الفئة") {
        SheetOptions(listOf("" to "كل الفئات") + categories.map { it to it }, category) { picked ->
            category = picked; sheet = null
        }
    }
    if (sheet == "sort") OyoSheet({ sheet = null }, "الترتيب") {
        SheetOptions(SearchSort.entries.map { it to it.label }, sort) { picked -> sort = picked; sheet = null }
    }
    if (sheet == "scan") OyoSheet({ sheet = null }, "مسح الباركود") {
        Text("مسح الكاميرا غير متاح في نسخة الويب. استخدم مربع البحث أو الباركود في شاشة المخزون.",
            fontSize = 13.sp, color = OyoCss.mutedForeground)
        Spacer(Modifier.height(12.dp))
        BigButton({ sheet = null }, variant = OyoButtonVariant.Outline) { Text("حسنًا") }
    }
    detail?.let { product ->
        OyoSheet({ detail = null }, product.name) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ProductImage(product, dim = 64.dp, rounded = 14.dp)
                Column(Modifier.weight(1f)) {
                    Text("${product.category} · ${product.unit}", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Text("سعر البيع ${product.sellPrice.rials()}", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        color = OyoCss.foreground)
                    Text("المتاح ${product.stockQuantity}", fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
            }
            Spacer(Modifier.height(12.dp))
            BigButton({ detail = null; onSell(product) }) { Text("بيع هذا الصنف في نقطة البيع") }
            Spacer(Modifier.height(8.dp))
            BigButton({ detail = null }, variant = OyoButtonVariant.Outline) { Text("إغلاق") }
        }
    }
}

// ---------------------------------------------------------------------------
// OYO AI support conversations — port of src/routes/support.tsx
// ---------------------------------------------------------------------------

private data class SupportThread(val id: String, val title: String, val at: Long)

@Composable
internal fun SupportScreen(onBack: () -> Unit) {
    val threads = remember { mutableStateListOf<SupportThread>() }
    var openId by remember { mutableStateOf<String?>(null) }
    val messages = remember { mutableStateListOf<String>() }
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (openId == null) "OYO AI" else "محادثة", Modifier.weight(1f), fontSize = 20.sp,
                fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            TextButton({ if (openId == null) onBack() else openId = null }) { Text("رجوع") }
        }
        if (openId == null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("المحادثات محفوظة على هذا الجهاز. اتصال الردود الذكية لم يكتمل بعد.",
                    fontSize = 13.sp, color = OyoCss.mutedForeground)
                BigButton({
                    val index = threads.size + 1
                    threads.add(0, SupportThread("t-$index", "محادثة جديدة $index",
                        Clock.System.now().toEpochMilliseconds()))
                }) { Text("محادثة جديدة", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                if (threads.isEmpty()) {
                    Panel(Modifier.fillMaxWidth()) { EmptyState("لا محادثات بعد", "ابدأ محادثة جديدة", "grid") }
                }
                threads.forEach { thread ->
                    Panel(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        openId = thread.id
                        messages.clear()
                    }) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Tile("grid", OyoCss.primary, 36)
                            Text(thread.title, Modifier.weight(1f), fontSize = 15.sp,
                                fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                            Glyph("back", OyoCss.mutedForeground, Modifier.size(16.dp))
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (messages.isEmpty()) item {
                        Text("اكتب سؤالك عن مبيعاتك أو مخزونك. الردود التلقائية غير متصلة بعد، وستُحفظ رسائلك فقط.",
                            fontSize = 13.sp, color = OyoCss.mutedForeground)
                    }
                    items(messages) { message ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(message, Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp))
                                .background(OyoCss.primary).padding(horizontal = 12.dp, vertical = 8.dp),
                                fontSize = 14.sp, color = Color.White)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), singleLine = true,
                        placeholder = { Text("اكتب رسالة") })
                    Button(onClick = { if (draft.isNotBlank()) { messages.add(draft.trim()); draft = "" } }) {
                        Text("إرسال")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Invoice draft editor — port of src/components/oyo/InvoiceEditor.tsx
// ---------------------------------------------------------------------------

private data class DraftLine(val productId: String, val name: String, val unit: String,
    val quantity: Int, val price: Long)

@Composable
internal fun InvoiceDraftScreen(repository: BusinessRepository, sale: Boolean, onBack: () -> Unit) {
    val title = if (sale) "فاتورة بيع" else "فاتورة شراء"
    val lines = remember { mutableStateListOf<DraftLine>() }
    var party by remember { mutableStateOf(if (sale) "عميل نقدي" else "") }
    var credit by remember { mutableStateOf(false) }
    var discountText by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<String?>(null) }
    val subtotal = lines.sumOf { it.price * it.quantity }
    val discount = (discountText.toLongOrNull() ?: 0L) * 100L
    val applied = minOf(discount, subtotal)
    val net = subtotal - applied
    val blocked = sale && credit && party == "عميل نقدي"
    val canPreview = lines.isNotEmpty() && lines.all { it.price > 0L } && party.isNotBlank() && !blocked
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("واجهة تجريبية · المسودة مؤقتة ولا تُحفظ عند مغادرة الصفحة. لا تؤثر على المخزون أو الحسابات.",
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft)
                    .padding(10.dp), fontSize = 12.sp, color = OyoCss.primaryDeep)
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("بيانات الفاتورة", Modifier.weight(1f), fontSize = 16.sp,
                            fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                        Text("مسودة", Modifier.clip(RoundedCornerShape(50)).background(OyoCss.muted)
                            .padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 11.sp,
                            color = OyoCss.mutedForeground)
                    }
                    if (sale) {
                        Text("العميل", fontSize = 12.sp, color = OyoCss.mutedForeground)
                        Row(Modifier.fillMaxWidth().height(44.dp).oyoCard().clickable(role = Role.Button) { sheet = "party" }
                            .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(party, Modifier.weight(1f), fontSize = 14.sp, color = OyoCss.foreground)
                            Glyph("chevronDown", OyoCss.primary, Modifier.size(14.dp))
                        }
                    } else {
                        OutlinedTextField(party, { party = it }, Modifier.fillMaxWidth(),
                            label = { Text("اسم المورد") }, singleLine = true)
                    }
                    Text("نوع التعامل", fontSize = 12.sp, color = OyoCss.mutedForeground)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "نقدي", true to "آجل").forEach { (isCredit, label) ->
                            val active = credit == isCredit
                            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (active) OyoCss.primarySoft else Color.White)
                                .clickable(role = Role.Button) { credit = isCredit }
                                .padding(1.dp), contentAlignment = Alignment.Center) {
                                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    color = if (active) OyoCss.primaryDeep else OyoCss.mutedForeground)
                            }
                        }
                    }
                    if (blocked) Text("اختر عميلاً مسجلاً للمعاملة الآجلة.", fontSize = 12.sp,
                        color = OyoCss.destructive)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أصناف الفاتورة (${lines.size})", Modifier.weight(1f), fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                TextButton({ sheet = "items" }) { Text("+ إضافة صنف") }
            }
            if (lines.isEmpty()) {
                Panel(Modifier.fillMaxWidth()) { EmptyState("لم تضف أصنافاً بعد", "ابدأ بإضافة صنف", "doc") }
            }
            lines.forEach { line ->
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(line.name, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(line.unit, fontSize = 11.sp, color = OyoCss.mutedForeground)
                            }
                            Box(Modifier.size(34.dp).clickable(role = Role.Button) { lines.remove(line) },
                                contentAlignment = Alignment.Center) {
                                Glyph("trash", OyoCss.destructive, Modifier.size(18.dp))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField((line.price / 100L).toString(),
                                { raw ->
                                    val value = (raw.filter { it.isDigit() }.toLongOrNull() ?: 0L) * 100L
                                    val index = lines.indexOf(line)
                                    if (index >= 0) lines[index] = line.copy(price = value)
                                }, Modifier.weight(1f), singleLine = true,
                                label = { Text(if (sale) "سعر البيع" else "سعر الشراء") })
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                    .background(OyoCss.primarySoft).clickable(role = Role.Button) {
                                        val index = lines.indexOf(line)
                                        if (index >= 0 && line.quantity > 1)
                                            lines[index] = line.copy(quantity = line.quantity - 1)
                                    }, contentAlignment = Alignment.Center) {
                                    Text("−", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary)
                                }
                                Text("${line.quantity}", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    color = OyoCss.foreground)
                                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                    .background(OyoCss.primary).clickable(role = Role.Button) {
                                        val index = lines.indexOf(line)
                                        if (index >= 0) lines[index] = line.copy(quantity = line.quantity + 1)
                                    }, contentAlignment = Alignment.Center) {
                                    Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                        Text("إجمالي الصنف ${(line.price * line.quantity).rials()}", fontSize = 12.sp,
                            color = OyoCss.mutedForeground)
                    }
                }
            }
            if (!sale) Text("أدخل أسعار الشراء بنفسك؛ لا نستخدم أسعار البيع كتكلِفة شراء.",
                fontSize = 12.sp, color = OyoCss.mutedForeground)
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("الإجمالي الفرعي", Modifier.weight(1f), fontSize = 14.sp, color = OyoCss.foreground)
                        Text(subtotal.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            color = OyoCss.foreground)
                    }
                    OutlinedTextField(discountText, { discountText = it.filter { c -> c.isDigit() } },
                        Modifier.fillMaxWidth(), singleLine = true, label = { Text("خصم الفاتورة (ريال)") })
                    Row(Modifier.fillMaxWidth()) {
                        Text("الخصم المطبق", Modifier.weight(1f), fontSize = 14.sp, color = OyoCss.foreground)
                        Text("-${applied.rials()}", fontSize = 14.sp, color = OyoCss.destructive)
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft)
                        .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("صافي الفاتورة", Modifier.weight(1f), fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                        Text(net.rials(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                    Text("بدون ضريبة · هذه المعاينة لا تسجل دفعاً أو ديناً", fontSize = 11.sp,
                        color = OyoCss.mutedForeground)
                }
            }
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth().heightIn(min = 80.dp),
                label = { Text("ملاحظات على الفاتورة (اختياري)") })
            Spacer(Modifier.height(6.dp))
        }
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            BigButton({ sheet = "preview" }, enabled = canPreview) {
                Text("معاينة الفاتورة", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (sheet == "items") OyoSheet({ sheet = null }, "إضافة صنف للفاتورة") {
        LazyColumn(Modifier.heightIn(max = 380.dp)) {
            items(repository.products, key = { it.id }) { product ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    lines.add(DraftLine(product.id, product.name, product.unit, 1,
                        if (sale) product.sellPrice else 0L))
                    sheet = null
                }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProductImage(product, dim = 44.dp, rounded = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(product.name, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            color = OyoCss.foreground)
                        Text(product.unit, fontSize = 11.sp, color = OyoCss.mutedForeground)
                    }
                    Glyph("plus", OyoCss.primary, Modifier.size(18.dp))
                }
                HorizontalDivider(color = OyoCss.border)
            }
        }
    }
    if (sheet == "party") OyoSheet({ sheet = null }, "اختر العميل") {
        val names = repository.contacts
            .filter { it.type == com.oyoplast.myoyobusinessapp.model.Contact.ContactType.CUSTOMER }
            .map { it.name }
        SheetOptions(listOf("عميل نقدي" to "عميل نقدي") + names.map { it to it }, party) { picked ->
            party = picked; sheet = null
        }
    }
    if (sheet == "preview") OyoSheet({ sheet = null }, "معاينة $title") {
        Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Text("أويو للأعمال", Modifier.fillMaxWidth(), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = OyoCss.foreground, textAlign = TextAlign.Center)
            Text("مسودة $title · ${if (credit) "آجل" else "نقدي"}", Modifier.fillMaxWidth(),
                fontSize = 12.sp, color = OyoCss.mutedForeground, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text("${if (sale) "العميل" else "المورد"}: $party", fontSize = 14.sp, color = OyoCss.foreground)
            Spacer(Modifier.height(8.dp))
            lines.forEach { line ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${line.name} · ${line.quantity} × ${line.price.rials()}", Modifier.weight(1f),
                        fontSize = 13.sp, color = OyoCss.foreground, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text((line.price * line.quantity).rials(), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = OyoCss.foreground)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = OyoCss.border)
            Row(Modifier.fillMaxWidth()) {
                Text("الصافي", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = OyoCss.foreground)
                Text(net.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            }
            if (notes.isNotBlank()) Text(notes, fontSize = 12.sp, color = OyoCss.mutedForeground,
                modifier = Modifier.padding(top = 8.dp))
            Text("لا يوجد حفظ أو ترحيل محاسبي أو تحديث للمخزون في هذه الواجهة.",
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp))
                    .background(OyoCss.muted).padding(10.dp), fontSize = 11.sp, color = OyoCss.mutedForeground)
        }
        Spacer(Modifier.height(10.dp))
        BigButton({ sheet = null }, variant = OyoButtonVariant.Outline) { Text("العودة للتعديل") }
    }
}
