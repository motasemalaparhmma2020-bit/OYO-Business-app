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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** حاوية «الحسابات»: بحث + بلاطات تشغيلية + شبكة المجموعات المحاسبية + قوائم سريعة. */
@Composable
internal fun AccountsHubScreen(repository: BusinessRepository, open: (Int) -> Unit) {
    var activeGroup by remember { mutableStateOf<AccountGroup?>(null) }
    val current = activeGroup
    if (current != null) {
        AccountGroupScreen(current, repository) { activeGroup = null }
        return
    }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 الكل، 1 تشغيلي، 2 محاسبي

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
                SectionTitle("المجموعات المحاسبية")
                val filtered = AccountGroups.groups.filter {
                    query.isBlank() || it.title.contains(query.trim(), ignoreCase = true)
                }
                filtered.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { g -> HubTile(g.title, g.icon, Modifier.weight(1f)) { activeGroup = g } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                SectionTitle("قوائم سريعة")
                val shortcuts = listOf(
                    Triple("الصناديق", "wallet", 7),
                    Triple("المبيعات", "chart", 11),
                    Triple("المشتريات", "cart", 12),
                    Triple("المردودات", "return", 8),
                    Triple("الدليل المحاسبي", "clipboard", 36),
                )
                shortcuts.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (t, i, id) -> HubTile(t, i, Modifier.weight(1f)) { open(id) } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HubTile(title: String, icon: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(OyoCss.card).oyoTap(onClick)
        .padding(vertical = 16.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(OyoCss.primarySoft),
            contentAlignment = Alignment.Center) { Glyph(icon, OyoCss.primary, Modifier.size(22.dp)) }
        Text(title, fontSize = 12.sp, color = OyoCss.foreground, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
