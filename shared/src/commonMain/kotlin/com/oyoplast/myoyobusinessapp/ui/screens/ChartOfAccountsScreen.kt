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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.OyoChart
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-CHART-01: read-only view of the accounting tree with rolled-up balances. */
@Composable
internal fun ChartOfAccountsScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val balances = repository.accountingEngine.getAccounts().associate { it.id to it.balance }
    val totals = OyoChart.rollup(balances)
    val rows = OyoChart.ordered()
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) {
                Glyph("back", OyoCss.foreground, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("دليل الحسابات", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("الشجرة المحاسبية وأرصدة الحسابات", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { (node, depth) ->
                val total = totals[node.code] ?: 0L
                Panel(Modifier.fillMaxWidth().padding(start = (depth * 14).dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (node.postable) {
                            Text(node.code, fontSize = 11.sp, color = OyoCss.mutedForeground)
                            Text(node.name, Modifier.weight(1f), fontSize = 14.sp, color = OyoCss.foreground)
                        } else {
                            Text(node.name, Modifier.weight(1f), fontSize = if (depth == 0) 15.sp else 14.sp,
                                fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                        }
                        Text(total.rials(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("المجموعات للعرض والتجميع فقط ولا تُرحّل عليها قيود؛ رصيد المجموعة = مجموع حساباتها الفرعية.",
                fontSize = 11.5.sp, color = OyoCss.mutedForeground)
            Spacer(Modifier.height(16.dp))
        }
    }
}
