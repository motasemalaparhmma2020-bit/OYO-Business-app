package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.engine.costCenterResults
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-COST-03 (B13): register cost centres and show revenue, cost and margin per centre. */
@Composable
internal fun CostCenterPanel(repository: BusinessRepository) {
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val centers = repository.costCenters
    val results = remember(repository.invoices.size, centers.size) {
        runCatching { costCenterResults(repository.invoices, centers) }.getOrNull().orEmpty()
    }

    Panel(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text("مراكز التكلفة", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = OyoCss.foreground)
        Text("الإيراد والتكلفة والهامش لكل مركز من كل مستنداته الموسومة به.",
            fontSize = 12.sp, color = OyoCss.mutedForeground)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(name, { name = it.take(60) }, Modifier.weight(1f), singleLine = true,
                label = { Text("اسم المركز (مثال: قسم التوصيل)") })
            TextButton(enabled = name.isNotBlank(), onClick = {
                message = if (repository.addCostCenter(name)) "تمت إضافة المركز." else "رفض: الاسم فارغ أو مكرر."
                if (message.startsWith("تمت")) name = ""
            }) { Text("إضافة") }
        }
        if (message.isNotBlank()) Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        if (results.isEmpty()) Text("لا توجد مراكز بعد.", fontSize = 12.5.sp, color = OyoCss.mutedForeground,
            modifier = Modifier.padding(top = 6.dp))
        results.forEach { r ->
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(r.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    Text("الهامش: " + r.margin.rials(), fontSize = 13.sp, color = OyoCss.foreground)
                }
                Text("إيراد: ${r.revenue.rials()}   ·   تكلفة: ${r.cost.rials()}",
                    fontSize = 12.sp, color = OyoCss.mutedForeground)
            }
        }
    }
}
