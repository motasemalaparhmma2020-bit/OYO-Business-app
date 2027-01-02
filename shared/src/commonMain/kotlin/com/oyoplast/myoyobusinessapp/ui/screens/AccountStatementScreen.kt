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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.ShopLetterhead
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.JournalEntry
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.platformDocShareActions
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

private data class StatementRow(
    val entry: JournalEntry,
    val timestamp: Long,
    val description: String,
    val amount: Long,
    val balance: Long,
)

/** كشف حساب لأي حساب في دليل الحسابات: الحركات مرتبة بالأحدث مع الرصيد التراكمي. */
@Composable
internal fun AccountStatementScreen(
    accountId: String,
    accountName: String,
    groupTitle: String,
    repository: BusinessRepository,
    onBack: () -> Unit,
) {
    val rows = remember(accountId, repository) {
        val out = ArrayList<StatementRow>()
        var running = 0L
        repository.accountingEngine.getJournalEntries().sortedBy { it.timestamp }.forEach { entry ->
            val line = entry.lines.firstOrNull { it.accountId == accountId } ?: return@forEach
            val amount = line.debit - line.credit
            running += amount
            out.add(StatementRow(entry, entry.timestamp, entry.description, amount, running))
        }
        out.reversed()
    }
    val last = rows.firstOrNull()?.balance ?: 0L
    val lak = if (last >= 0) last else 0L
    val alaik = if (last < 0) -last else 0L
    var selected by remember { mutableStateOf<StatementRow?>(null) }
    var editing by remember { mutableStateOf<StatementRow?>(null) }
    val books = LocalDeviceBooks.current
    val letterhead = remember(books) { ShopLetterhead.load(books) }
    val shareActions = platformDocShareActions()

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(accountName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1)
                Text("عام#" + groupTitle + " • كشف الحساب", fontSize = 12.sp, color = OyoCss.mutedForeground)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("التاريخ", fontSize = 11.sp, color = OyoCss.mutedForeground, modifier = Modifier.width(76.dp))
            Text("البيان", fontSize = 11.sp, color = OyoCss.mutedForeground, modifier = Modifier.weight(1f))
            Text("المبلغ", fontSize = 11.sp, color = OyoCss.mutedForeground, modifier = Modifier.width(84.dp))
            Text("الرصيد", fontSize = 11.sp, color = OyoCss.mutedForeground, modifier = Modifier.width(84.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                val positive = row.amount >= 0
                Panel(Modifier.fillMaxWidth().oyoTap(onClick = { selected = row })) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(personalDate(row.timestamp), fontSize = 11.sp, color = OyoCss.mutedForeground,
                            modifier = Modifier.width(76.dp), maxLines = 1)
                        Text(row.description.ifBlank { "قيد" }, fontSize = 12.sp, color = OyoCss.foreground,
                            modifier = Modifier.weight(1f), maxLines = 2)
                        Text(row.amount.rials(), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = if (positive) OyoCss.success else OyoCss.destructive, modifier = Modifier.width(84.dp))
                        Text(row.balance.rials(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = OyoCss.foreground, modifier = Modifier.width(84.dp))
                        Glyph(if (positive) "arrowUp" else "arrowDown",
                            if (positive) OyoCss.success else OyoCss.destructive, Modifier.size(14.dp))
                    }
                }
            }
            if (rows.isEmpty()) {
                Text("لا توجد حركات على هذا الحساب بعد.", fontSize = 13.sp, color = OyoCss.mutedForeground,
                    modifier = Modifier.padding(12.dp))
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(Modifier.fillMaxWidth().background(OyoCss.card).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("عليك: " + alaik.rials() + "    لك: " + lak.rials(), fontSize = 13.sp,
                fontWeight = FontWeight.Bold, color = OyoCss.foreground)
        }
    }
    val picked = selected
    if (picked != null) {
        val lines = picked.entry.lines
        val debitLine = lines.firstOrNull { it.debit > 0 }
        val creditLine = lines.firstOrNull { it.credit > 0 }
        EntryDetailsDialog(title = accountName, amount = picked.amount, timestamp = picked.timestamp,
            description = picked.description, onDismiss = { selected = null },
            currency = picked.entry.currency, originalAmount = picked.entry.originalAmount,
            onPdf = shareActions?.let { actions -> { actions.sharePdf(journalCard(letterhead, picked.entry, accountName)) } },
            onEdit = if (lines.size == 2 && debitLine != null && creditLine != null) ({
                repository.postManualEntry(Clock.System.now().toEpochMilliseconds(),
                    "عكس: " + picked.entry.description, creditLine.accountId, debitLine.accountId, debitLine.debit)
                selected = null
                editing = picked
            }) else null)
    }
    val edit = editing
    if (edit != null) {
        AddEntryDialog(title = accountName, accountCode = accountId, repository = repository,
            onDismiss = { editing = null }, initialAmount = edit.amount.toString(), initialNote = edit.description)
    }
}