package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** شاشة مجموعة محاسبية عام#<المجموعة>: بحث + صفوف [+ | الاسم | شارة | مبلغ | سهم] + شريط سفلي. */
@Composable
internal fun AccountGroupScreen(
    group: AccountGroup,
    repository: BusinessRepository,
    onBack: () -> Unit,
    onRow: (AccountGroupRow) -> Unit = {},
) {
    val allRows = remember(group.key, repository) { AccountGroups.rows(repository, group) }
    var query by remember { mutableStateOf("") }
    var addRow by remember { mutableStateOf<AccountGroupRow?>(null) }
    var transferRow by remember { mutableStateOf<AccountGroupRow?>(null) }
    var showPayment by remember { mutableStateOf(false) }
    var showLimits by remember { mutableStateOf(false) }
    val rows = allRows.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    if (showPayment) { PaymentScreen(repository) { showPayment = false }; return }
    if (showLimits) { AccountLimitsScreen(group, repository) { showLimits = false }; return }
    val transfer = transferRow
    if (transfer != null) {
        TransferScreen(fromCode = transfer.code, fromName = transfer.name, repository = repository,
            onBack = { transferRow = null })
        return
    }

    val lak = allRows.filter { it.side == AccountSide.LAK }.sumOf { it.balance }
    val alaik = allRows.filter { it.side == AccountSide.ALAIK }.sumOf { it.balance }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text("عام#" + group.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("المجموعة المحاسبية • " + allRows.size + " حساب", fontSize = 12.sp, color = OyoCss.mutedForeground)
            }
            Box(Modifier.size(38.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onClick = { showPayment = true }),
                contentAlignment = Alignment.Center) { Glyph("receipt", OyoCss.primary, Modifier.size(20.dp)) }
            Box(Modifier.size(38.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onClick = { showLimits = true }),
                contentAlignment = Alignment.Center) { Glyph("clipboard", OyoCss.primary, Modifier.size(20.dp)) }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            placeholder = { Text("ابحث في الحسابات...", fontSize = 13.sp) },
            leadingIcon = { Glyph("search", OyoCss.mutedForeground, Modifier.size(18.dp)) }, singleLine = true)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                AccountGroupRowView(row, onClick = { onRow(row) }, onAdd = { addRow = row })
            }
            if (rows.isEmpty()) Text("لا توجد حسابات في هذه المجموعة.", fontSize = 13.sp,
                color = OyoCss.mutedForeground, modifier = Modifier.padding(12.dp))
            Spacer(Modifier.height(8.dp))
        }
        AccountGroupBottomBar(lak, alaik,
            onTransfer = { allRows.firstOrNull { it.contact == null }?.let { transferRow = it } },
            onAdd = { allRows.firstOrNull()?.let { addRow = it } })
    }

    val adding = addRow
    if (adding != null) {
        val code = adding.contact?.let {
            if (group.contactType == com.oyoplast.myoyobusinessapp.model.Contact.ContactType.CUSTOMER)
                com.oyoplast.myoyobusinessapp.engine.AccountingEngine.ACC_CUSTOMERS
            else com.oyoplast.myoyobusinessapp.engine.AccountingEngine.ACC_SUPPLIERS
        } ?: adding.code
        AddEntryDialog(title = adding.name, accountCode = code, repository = repository, onDismiss = { addRow = null })
    }
}

@Composable
private fun AccountGroupRowView(row: AccountGroupRow, onClick: () -> Unit, onAdd: () -> Unit) {
    val color = if (row.side == AccountSide.LAK) OyoCss.success else OyoCss.destructive
    Panel(Modifier.fillMaxWidth().oyoTap(onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).oyoTap(onAdd), contentAlignment = Alignment.Center) {
                Glyph("plus", OyoCss.primary, Modifier.size(24.dp))
            }
            Text(row.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground,
                modifier = Modifier.weight(1f), maxLines = 2, textAlign = TextAlign.Start)
            if (row.count > 0) Box(Modifier.clip(CircleShape).background(OyoCss.primarySoft)
                .padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(row.count.toString(), fontSize = 12.sp, color = OyoCss.primary, fontWeight = FontWeight.Bold)
            }
            Text(row.balance.rials(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Glyph(if (row.side == AccountSide.LAK) "arrowUp" else "arrowDown", color, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AccountGroupBottomBar(lak: Long, alaik: Long, onTransfer: () -> Unit, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(OyoCss.primaryDeep).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("عليك: " + alaik.rials() + "    لك: " + lak.rials(), fontSize = 13.sp,
                color = OyoCss.card, fontWeight = FontWeight.Bold)
            Text("ريال يمني", fontSize = 11.sp, color = OyoCss.primarySoft)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onTransfer),
            contentAlignment = Alignment.Center) { Glyph("transfer", OyoCss.primary, Modifier.size(20.dp)) }
        Box(Modifier.size(44.dp).clip(CircleShape).background(OyoCss.primary).oyoTap(onAdd),
            contentAlignment = Alignment.Center) { Glyph("plus", OyoCss.card, Modifier.size(22.dp)) }
    }
}
