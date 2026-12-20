package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoElevation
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Reference search bar (services.tsx:79-87): h-12 rounded-2xl bg-card px-4 shadow-card.
        Row(
            Modifier.fillMaxWidth().height(48.dp).oyoCard(OyoRadius.cardShape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph("search", OyoCss.mutedForeground, Modifier.size(20.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "ابحث عن خدمة (مثل: المبيعات، المخزون...)",
                                fontSize = 14.sp,
                                color = OyoCss.mutedForeground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
        }

        val groups = serviceGroups.mapNotNull { group ->
            val services = group.serviceIds.mapNotNull { id ->
                OyoHomeServiceCatalog.firstOrNull { it.id == id }
            }.filter { normalizedQuery.isEmpty() || it.label.contains(normalizedQuery, ignoreCase = true) }
            group.takeIf { services.isNotEmpty() }?.let { it to services }
        }

        if (groups.isEmpty()) EmptyState("لا توجد خدمة بهذا الاسم")

        // Reference group container (services.tsx:97-119): rounded-3xl bg-card/60 p-3 shadow-card.
        groups.forEach { (group, services) ->
            val isClosed = normalizedQuery.isEmpty() && group.id in collapsed
            val groupShape = RoundedCornerShape(OyoRadius.hero)
            Column(
                Modifier.fillMaxWidth()
                    .shadow(OyoElevation.card, groupShape, clip = false)
                    .background(OyoCss.card.copy(alpha = 0.72f), groupShape)
                    .clip(groupShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            collapsed = if (group.id in collapsed) collapsed - group.id else collapsed + group.id
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Glyph(group.icon, OyoCss.primary, Modifier.size(24.dp))
                    Text(
                        group.label,
                        Modifier.weight(1f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = OyoCss.foreground,
                    )
                    Glyph(
                        "chevronDown",
                        OyoCss.primary,
                        Modifier.size(20.dp).rotate(if (isClosed) 90f else 0f),
                    )
                }
                if (!isClosed) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
}
