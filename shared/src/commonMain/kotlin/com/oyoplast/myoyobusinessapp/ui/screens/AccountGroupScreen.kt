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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** شاشة مجموعة محاسبية عام#<المجموعة>: صفوف (سهم + مبلغ + شارة العدد + الاسم + +) وشريط عليك/لك. */
@Composable
internal fun AccountGroupScreen(group: AccountGroup, repository: BusinessRepository, onBack: () -> Unit) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row -> AccountGroupRowView(row) }
            Spacer(Modifier.height(8.dp))
        }
        AccountGroupBottomBar(lak, alaik)
    }
}

@Composable
private fun AccountGroupRowView(row: AccountGroupRow) {
    val color = if (row.side == AccountSide.LAK) OyoCss.success else OyoCss.destructive
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glyph(if (row.side == AccountSide.LAK) "arrowDown" else "arrowUp", color, Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text(row.name, fontSize = 14.sp, color = OyoCss.foreground, maxLines = 1)
                Text(row.code, fontSize = 11.sp, color = OyoCss.mutedForeground)
            }
            Text(row.balance.rials(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
            if (row.count > 0) Box(Modifier.clip(CircleShape).background(OyoCss.primarySoft)
                .padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(row.count.toString(), fontSize = 11.sp, color = OyoCss.primary, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.size(30.dp).clip(CircleShape).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                Glyph("plus", OyoCss.primary, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AccountGroupBottomBar(lak: Long, alaik: Long) {
    Row(Modifier.fillMaxWidth().background(OyoCss.card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("عليك: " + alaik.rials(), fontSize = 13.sp, color = OyoCss.destructive, fontWeight = FontWeight.Bold)
            Text("لك: " + lak.rials(), fontSize = 13.sp, color = OyoCss.success, fontWeight = FontWeight.Bold)
        }
        Text("ريال يمني", fontSize = 11.sp, color = OyoCss.mutedForeground)
        Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.primarySoft).oyoTap(onClick = {}),
            contentAlignment = Alignment.Center) { Glyph("transfer", OyoCss.primary, Modifier.size(20.dp)) }
        Box(Modifier.size(44.dp).clip(CircleShape).background(OyoCss.primary).oyoTap(onClick = {}),
            contentAlignment = Alignment.Center) { Glyph("plus", OyoCss.card, Modifier.size(20.dp)) }
    }
}
