package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.math.roundToInt

private data class HubTileSpec(
    val key: String,
    val title: String,
    val icon: String,
    val tab: Int? = null,
    val groupKey: String? = null,
)

private val hubTiles: List<HubTileSpec> = listOf(
    HubTileSpec("wallets", "الصناديق", "wallet", groupKey = "wallets"),
    HubTileSpec("customers", "العملاء", "people", groupKey = "customers"),
    HubTileSpec("suppliers", "الموردون", "truck", groupKey = "suppliers"),
    HubTileSpec("sales", "المبيعات", "chart", groupKey = "sales"),
    HubTileSpec("purchases", "المشتريات", "cart", groupKey = "purchases"),
    HubTileSpec("expenses", "المصروفات", "wallet", groupKey = "expenses"),
    HubTileSpec("revenue", "الإيرادات", "trend", groupKey = "revenue"),
    HubTileSpec("assets", "الأصول", "bank", groupKey = "assets"),
    HubTileSpec("liabilities", "الالتزامات", "hand", groupKey = "liabilities"),
    HubTileSpec("equity", "حقوق الملكية", "pie", groupKey = "equity"),
    HubTileSpec("inventory", "البضاعة", "box", groupKey = "inventory"),
    HubTileSpec("chart", "الدليل المحاسبي", "clipboard", tab = 36),
)

/** حاوية «الحسابات»: بلاطات بيضاء شبيهة بالمرجع، قابلة للسحب وإعادة الترتيب، وفتح الحساب بنقرة. */
@Composable
internal fun AccountsHubScreen(repository: BusinessRepository, open: (Int) -> Unit) {
    var activeGroupKey by remember { mutableStateOf<String?>(null) }
    var activeContact by remember { mutableStateOf<Contact?>(null) }
    var activeAccountId by remember { mutableStateOf<String?>(null) }

    val group = activeGroupKey?.let { AccountGroups.group(it) }
    if (group != null) {
        AccountGroupScreen(group, repository, onBack = { activeGroupKey = null }) { row ->
            if (row.contact != null) activeContact = row.contact else activeAccountId = row.code
        }
        return
    }
    val contact = activeContact
    if (contact != null) {
        ContactAccountScreen(repository, contact, onBack = { activeContact = null }, onVoucher = { open(13) })
        return
    }
    val accountId = activeAccountId
    if (accountId != null) {
        val accountName = repository.accountingEngine.getAccounts().firstOrNull { it.id == accountId }?.name ?: accountId
        AccountStatementScreen(accountId, accountName, groupTitle = "الحسابات", repository = repository,
            onBack = { activeAccountId = null })
        return
    }

    val books = LocalDeviceBooks.current
    val defaultKeys = hubTiles.map { it.key }
    var order by remember {
        mutableStateOf(
            run {
                val saved = books?.setting("accounts.tiles.order").orEmpty()
                    .split(',').map { it.trim() }.filter { it.isNotBlank() && it in defaultKeys }
                saved + defaultKeys.filter { it !in saved }
            }
        )
    }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var gridWidth by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val gapPx = with(density) { 10.dp.toPx() }
    val cellH = with(density) { 104.dp.toPx() }
    val cellW = if (gridWidth > 0f) (gridWidth - 2 * gapPx) / 3f else 1f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val canDrag = query.isBlank() && filter == 0

    fun drop(key: String) {
        val from = order.indexOf(key)
        if (from >= 0 && cellW > 0f && gridWidth > 0f) {
            val col = from % 3
            val row = from / 3
            val dx = if (rtl) -dragOffset.x else dragOffset.x
            val dcol = (dx / (cellW + gapPx)).roundToInt()
            val drow = (dragOffset.y / (cellH + gapPx)).roundToInt()
            val tcol = (col + dcol).coerceIn(0, 2)
            val trow = (row + drow).coerceAtLeast(0)
            var to = trow * 3 + tcol
            if (to > order.size - 1) to = order.size - 1
            if (to != from) {
                val list = order.toMutableList()
                list.removeAt(from)
                list.add(to.coerceAtMost(list.size), key)
                order = list
                books?.saveSetting("accounts.tiles.order", order.joinToString(","))
            }
        }
        dragging = null
        dragOffset = Offset.Zero
    }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.weight(1f),
                placeholder = { Text("ابحث عن بلاطة أو حساب...", fontSize = 13.sp) },
                leadingIcon = { Glyph("search", OyoCss.mutedForeground, Modifier.size(18.dp)) }, singleLine = true)
            FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text("الكل", fontSize = 11.sp) })
            FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text("تشغيلي", fontSize = 11.sp) })
            FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text("محاسبي", fontSize = 11.sp) })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (filter != 2) {
                SectionTitle("العمليات اليومية")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubTile("العملاء والموردون", "people", Modifier.weight(1f)) { open(4) }
                    HubTile("الأصناف والمخزون", "boxes", Modifier.weight(1f)) { open(2) }
                }
            }
            if (filter != 1) {
                SectionTitle("الحسابات")
                val visible = order.mapNotNull { key -> hubTiles.firstOrNull { it.key == key } }
                    .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
                Column(Modifier.fillMaxWidth().onSizeChanged { size ->
                    gridWidth = size.width.toFloat()
                }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    visible.chunked(3).forEach { rowTiles ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowTiles.forEach { tile ->
                                val isDragging = dragging == tile.key
                                Box(Modifier.weight(1f).height(104.dp)
                                    .zIndex(if (isDragging) 2f else 0f)
                                    .graphicsLayer {
                                        translationX = if (isDragging) dragOffset.x else 0f
                                        translationY = if (isDragging) dragOffset.y else 0f
                                        scaleX = if (isDragging) 1.04f else 1f
                                        scaleY = if (isDragging) 1.04f else 1f
                                    }
                                    .pointerInput(tile.key, order, canDrag) {
                                        if (!canDrag) return@pointerInput
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { dragging = tile.key; dragOffset = Offset.Zero },
                                            onDrag = { change, amount -> change.consume(); dragOffset += amount },
                                            onDragEnd = { drop(tile.key) },
                                            onDragCancel = { dragging = null; dragOffset = Offset.Zero },
                                        )
                                    }) {
                                    HubTile(tile.title, tile.icon, Modifier.fillMaxSize()) {
                                        if (tile.tab != null) open(tile.tab) else activeGroupKey = tile.groupKey
                                    }
                                }
                            }
                            repeat(3 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HubTile(title: String, icon: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.shadow(2.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
        .background(OyoCss.card).oyoTap(onClick).padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Glyph(icon, OyoCss.primary, Modifier.size(30.dp))
        Text(title, fontSize = 13.sp, color = OyoCss.foreground, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
