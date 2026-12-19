package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.Ink
import com.oyoplast.myoyobusinessapp.ui.theme.Muted
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius

private data class ServiceGroup(val id: String, val label: String, val icon: String, val serviceIds: List<String>)

private val serviceGroups = listOf(
    ServiceGroup("selling", "البيع", "store", listOf("pos", "sales", "purchase", "receipt", "payment")),
    ServiceGroup("stock", "المخزون", "boxes", listOf("inventory")),
    ServiceGroup("finance", "المالية", "coins", listOf("funds", "currencies", "journal")),
    ServiceGroup("admin", "الإدارة", "people", listOf("contacts", "reports")),
)

@Composable
internal fun OyoServicesDirectory(open: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    val normalizedQuery = query.trim()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = OyoRadius.buttonShape,
            label = { Text("ابحث عن خدمة") },
            leadingIcon = { Glyph("search", Muted, Modifier.padding(start = 4.dp)) },
        )

        val groups = serviceGroups.mapNotNull { group ->
            val services = group.serviceIds.mapNotNull { id ->
                OyoHomeServiceCatalog.firstOrNull { it.id == id }
            }.filter { normalizedQuery.isEmpty() || it.label.contains(normalizedQuery, ignoreCase = true) }
            group.takeIf { services.isNotEmpty() }?.let { it to services }
        }

        if (groups.isEmpty()) EmptyState("لا توجد خدمة بهذا الاسم")

        groups.forEach { (group, services) ->
            Panel(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            collapsed = if (group.id in collapsed) collapsed - group.id else collapsed + group.id
                        }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(group.icon, Blue, Modifier.size(24.dp))
                    Text(
                        group.label,
                        Modifier.weight(1f).padding(horizontal = 8.dp),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                    )
                    Glyph(if (group.id in collapsed) "chevronLeft" else "chevronDown", Blue, Modifier.size(18.dp))
                }
                if (group.id !in collapsed) {
                    services.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { service ->
                                ServiceTile(
                                    service.icon,
                                    service.label,
                                    { open(service.tab) },
                                    compact = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
