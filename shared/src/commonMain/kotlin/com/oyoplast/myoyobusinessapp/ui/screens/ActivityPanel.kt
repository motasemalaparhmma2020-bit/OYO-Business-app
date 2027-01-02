package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.engine.recentActivity
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-AUDIT-03 (B15): the last posted movements, newest first, with who posted them. */
@Composable
internal fun ActivityPanel(repository: BusinessRepository) {
    val lines = remember(repository.revision) {
        runCatching { repository.accountingEngine.recentActivity(25) { repository.actorOf(it) } }.getOrNull().orEmpty()
    }
    Panel(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text("سجل الحركات", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = OyoCss.foreground)
        Text("آخر ٢٥ قيدًا مرحّلًا، الأحدث أولًا، مع الدور الذي رحّلها.",
            fontSize = 12.sp, color = OyoCss.mutedForeground)
        if (lines.isEmpty()) Text("لا توجد قيود بعد.", fontSize = 12.5.sp, color = OyoCss.mutedForeground,
            modifier = Modifier.padding(top = 6.dp))
        lines.forEach { line ->
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(line.description.take(60), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                        color = OyoCss.foreground, modifier = Modifier.weight(1f))
                    Text(line.amount.rials(), fontSize = 12.5.sp, color = OyoCss.foreground)
                }
                Text(personalDate(line.timestamp) + " · " + (if (line.actor.isBlank()) "—" else line.actor) + " · " + line.entryId,
                    fontSize = 11.5.sp, color = OyoCss.mutedForeground)
            }
        }
    }
}
