package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/**
 * OYO-UI-02 (Screen 1): Unified receipts & payments list matching the approved design.
 * Search bar + filter chips (الكل / قبض / صرف) + dual summary cards + voucher cards + sticky CTA.
 */
@Composable
internal fun VoucherListScreen(
    repository: BusinessRepository,
    call: (suspend (String) -> String)? = null,
    books: DeviceBooks? = null,
    onBack: (() -> Unit)? = null,
) {
    var creating by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Voucher?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 الكل · 1 قبض · 2 صرف
    if (creating) {
        OyoVoucherFlow(repository, call, books = books) { creating = false }
        return
    }
    val allRows = repository.vouchers.asReversed()
    val totalIn = allRows.filter { it.type == Voucher.VoucherType.RECEIPT }.fold(0L) { s, v -> s + v.amount }
    val totalOut = allRows.filter { it.type == Voucher.VoucherType.PAYMENT }.fold(0L) { s, v -> s + v.amount }
    val rows = allRows.filter { v ->
        val receipt = v.type == Voucher.VoucherType.RECEIPT
        val sameType = when (filter) { 1 -> receipt; 2 -> !receipt; else -> true }
        val q = query.trim()
        sameType && (q.isEmpty() || v.id.contains(q, true) || v.contactName.orEmpty().contains(q, true) || v.notes.contains(q, true))
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(OyoCss.background)) {
            if (onBack != null) {
                OyoTopBar(title = "سندات القبض والصرف", onBack = onBack)
            } else {
                Row(
                    Modifier.fillMaxWidth().background(OyoCss.primary).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("سندات القبض والصرف", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                    OyoPill("${allRows.size} سند", OyoTone.Info)
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OyoSearchField(
                        value = query,
                        onChange = { query = it },
                        placeholder = "اسم الطرف أو رقم السند",
                    )
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("الكل" to 0, "قبض" to 1, "صرف" to 2).forEach { (label, value) ->
                            OyoChip(label = label, active = filter == value) { filter = value }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Panel(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Glyph("arrowUp", OyoCss.success, Modifier.size(16.dp))
                                Text("القبض", fontSize = 13.sp, color = OyoCss.mutedForeground)
                            }
                            Text(totalIn.rials(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Panel(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Glyph("arrowDown", OyoCss.destructive, Modifier.size(16.dp))
                                Text("الصرف", fontSize = 13.sp, color = OyoCss.mutedForeground)
                            }
                            Text(totalOut.rials(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (rows.isEmpty()) {
                    item { EmptyState("لا توجد سندات بعد", "أنشئ أول سند قبض أو صرف من زر «+ سند جديد»", "receipt") }
                }
                items(rows, key = { it.id }) { v -> VoucherRow(v) { detail = v } }
                item { Spacer(Modifier.height(4.dp)) }
            }
            OyoBottomActionBar(
                primaryLabel = "+ سند جديد",
                onPrimary = { creating = true },
            )
        }
    }
    detail?.let { VoucherDetails(it) { detail = null } }
}

@Composable
private fun VoucherRow(v: Voucher, onClick: () -> Unit) {
    val receipt = v.type == Voucher.VoucherType.RECEIPT
    Row(
        Modifier.fillMaxWidth().oyoCard(RoundedCornerShape(14.dp), borderColor = OyoCss.border)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(v.id, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1)
            Text(v.contactName ?: "طرف غير مسجّل", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph("calendar", OyoCss.mutedForeground, Modifier.size(13.dp))
                Text(personalDate(v.timestamp), fontSize = 12.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(v.amount.rials(), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (receipt) OyoCss.success else OyoCss.foreground, maxLines = 1)
            OyoPill(if (receipt) "سند قبض" else "سند صرف", if (receipt) OyoTone.Success else OyoTone.Info)
        }
        Glyph("chevronLeft", OyoCss.mutedForeground, Modifier.size(16.dp))
    }
}

@Composable
private fun VoucherDetails(v: Voucher, close: () -> Unit) {
    val receipt = v.type == Voucher.VoucherType.RECEIPT
    AlertDialog(onDismissRequest = close, title = { Text(if (receipt) "سند قبض" else "سند صرف", fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(v.amount.rials(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (receipt) OyoCss.success else OyoCss.primary)
            HorizontalDivider(color = OyoCss.border)
            OyoInfoRow("رقم السند", v.id, icon = "doc")
            OyoInfoRow("الطرف", v.contactName ?: "غير مسجّل", icon = "person")
            OyoInfoRow("التاريخ", personalDate(v.timestamp), icon = "calendar")
            if (v.notes.isNotBlank()) OyoInfoRow("البيان", v.notes, icon = "list")
            if (v.branchId != "MAIN") OyoInfoRow("الفرع", v.branchId, icon = "building")
            if (v.costCenterId != null) OyoInfoRow("مركز التكلفة", v.costCenterId, icon = "tag")
        }
    }, confirmButton = { TextButton(close) { Text("إغلاق") } })
}
