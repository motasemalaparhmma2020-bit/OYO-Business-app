package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/**
 * Voucher list (سند قبض/صرف). One tap on the home tile lands here; the "+" button
 * opens the existing [OyoVoucherFlow] create wizard. Every row is a real voucher from
 * the book (no placeholder). Tapping a row opens its details.
 */
@Composable
internal fun VoucherListScreen(
    repository: BusinessRepository,
    call: (suspend (String) -> String)? = null,
    books: DeviceBooks? = null
) {
    var creating by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Voucher?>(null) }
    if (creating) {
        OyoVoucherFlow(repository, call, books = books) { creating = false }
        return
    }
    val rows = repository.vouchers.asReversed()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph("receipt", OyoCss.primary, Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("سند قبض/صرف", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text(if (rows.isEmpty()) "لا توجد سندات بعد" else "${rows.size} سند", fontSize = 12.sp, color = OyoCss.mutedForeground)
                }
                Box(Modifier.size(44.dp).clip(CircleShape).background(OyoCss.primary).oyoTap(onClick = { creating = true }),
                    contentAlignment = Alignment.Center) {
                    Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        if (rows.isEmpty()) item { EmptyState("لا توجد سندات بعد", "أنشئ أول سند قبض أو صرف من زر +", "receipt") }
        items(rows, key = { it.id }) { v -> VoucherRow(v) { detail = v } }
        item { Spacer(Modifier.height(8.dp)) }
    }
    detail?.let { VoucherDetails(it) { detail = null } }
}

@Composable
private fun VoucherRow(v: Voucher, onClick: () -> Unit) {
    val receipt = v.type == Voucher.VoucherType.RECEIPT
    Panel(Modifier.fillMaxWidth().oyoTap(onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (receipt) OyoCss.primarySoft else OyoCss.destructive.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center) {
                Glyph(if (receipt) "hand" else "transfer", if (receipt) OyoCss.primary else OyoCss.destructive, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(if (receipt) "سند قبض" else "سند صرف", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Text(v.contactName ?: "طرف غير مسجّل", fontSize = 12.5.sp, color = OyoCss.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (v.notes.isNotBlank()) Text(v.notes, fontSize = 11.5.sp, color = OyoCss.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text((if (receipt) "+" else "−") + v.amount.rials(), fontSize = 14.5.sp, fontWeight = FontWeight.Bold,
                    color = if (receipt) OyoCss.success else OyoCss.destructive)
                Text(personalDate(v.timestamp), fontSize = 11.sp, color = OyoCss.mutedForeground)
            }
        }
    }
}

@Composable
private fun VoucherDetails(v: Voucher, close: () -> Unit) {
    val receipt = v.type == Voucher.VoucherType.RECEIPT
    AlertDialog(onDismissRequest = close, title = { Text(if (receipt) "سند قبض" else "سند صرف") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text((if (receipt) "+" else "−") + v.amount.rials(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (receipt) OyoCss.success else OyoCss.destructive)
            Text(v.id, fontSize = 12.sp, color = OyoCss.mutedForeground)
            Text(personalDate(v.timestamp), fontSize = 13.sp, color = OyoCss.foreground)
            HorizontalDivider(color = OyoCss.border)
            Text("الطرف: ${v.contactName ?: "غير مسجّل"}", fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
            if (v.notes.isNotBlank()) Text("ملاحظة: ${v.notes}", fontSize = 13.sp, color = OyoCss.foreground)
            if (v.branchId != "MAIN") Text("الفرع: ${v.branchId}", fontSize = 12.sp, color = OyoCss.mutedForeground)
            if (v.costCenterId != null) Text("مركز التكلفة: ${v.costCenterId}", fontSize = 12.sp, color = OyoCss.mutedForeground)
        }
    }, confirmButton = { TextButton(close) { Text("إغلاق") } })
}
