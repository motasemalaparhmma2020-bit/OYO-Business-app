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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** شاشة مجموعة محاسبية عام#<المجموعة>: صفوف (زر + ثم الاسم ثم شارة العدد ثم المبلغ ثم السهم) وشريط عليك/لك. */
@Composable
internal fun AccountGroupScreen(
    group: AccountGroup,
    repository: BusinessRepository,
    onBack: () -> Unit,
    onRow: (AccountGroupRow) -> Unit = {},
) {
    val rows = remember(group.key, repository) { AccountGroups.rows(repository, group) }
    val lak = rows.filter { it.side == AccountSide.LAK }.sumOf { it.balance }
    val alaik = rows.filter { it.side == AccountSide.ALAIK }.sumOf { it.balance }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text("عام#" + group.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("المجموعة المحاسبية • " + rows.size + " حساب", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row -> AccountGroupRowView(row) { onRow(row) } }
            Spacer(Modifier.height(8.dp))
        }
        AccountGroupBottomBar(lak, alaik)
    }
}

@Composable
private fun AccountGroupRowView(row: AccountGroupRow, onClick: () -> Unit) {
    val color = if (row.side == AccountSide.LAK) OyoCss.success else OyoCss.destructive
    Panel(Modifier.fillMaxWidth().oyoTap(onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                Glyph("plus", OyoCss.primary, Modifier.size(24.dp))
            }
            Text(row.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground,
                modifier = Modifier.weight(1f), maxLines = 2, textAlign = TextAlign.Start)
            if (row.count > 0) Box(Modifier.clip(CircleShape).background(OyoCss.primarySoft)
                .padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(row.count.toString(), fontSize = 11.sp, color = OyoCss.primary, fontWeight = FontWeight.Bold)
            }
            Text(row.balance.rials(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Glyph(if (row.side == AccountSide.LAK) "arrowUp" else "arrowDown", color, Modifier.size(16.dp))
        }
    }
}

@Composable
private fun AccountGroupBottomBar(lak: Long, alaik: Long) {
    Row(Modifier.fillMaxWidth().background(OyoCss.card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("عليك: " + alaik.rials() + "    لك: " + lak.rials(), fontSize = 13.sp,
                color = OyoCss.foreground, fontWeight = FontWeight.Bold)
            Text("ريال يمني", fontSize = 11.sp, color = OyoCss.mutedForeground)
        }
        Box(Modifier.size(42.dp).clip(CircleShape).background(OyoCss.primarySoft).oyoTap(onClick = {}),
            contentAlignment = Alignment.Center) { Glyph("transfer", OyoCss.primary, Modifier.size(22.dp)) }
        Box(Modifier.size(46.dp).clip(CircleShape).background(OyoCss.primary).oyoTap(onClick = {}),
            contentAlignment = Alignment.Center) { Glyph("plus", OyoCss.card, Modifier.size(22.dp)) }
    }
}
