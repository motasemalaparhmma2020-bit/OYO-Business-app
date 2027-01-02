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

internal data class ServiceGroup(val id: String, val label: String, val icon: String, val serviceIds: List<String>)

// Directory routes are separate from home customization to preserve existing preferences.
internal val OyoDirectoryServices = listOf(
    OyoHomeService("pos", "نقطة البيع", "calculator", 1),
    OyoHomeService("sales", "المبيعات", "chart", 11),
    OyoHomeService("returns", "المرتجعات", "return", 8),
    OyoHomeService("inventory", "المخزون", "boxes", 2),
    OyoHomeService("items", "الأصناف", "box", 26),
    OyoHomeService("count", "الجرد", "clipboard", 27),
    OyoHomeService("barcode", "الباركود", "scan", 28),
    OyoHomeService("suppliers", "الموردون", "truck", 29),
    OyoHomeService("purchase", "المشتريات", "cart", 3),
    OyoHomeService("debts", "الديون", "receipt", 30),
    OyoHomeService("collection", "التحصيل", "hand", 13),
    OyoHomeService("cash", "الصندوق", "safe", 7),
    OyoHomeService("banks", "البنوك والمحافظ", "bank", 31),
    OyoHomeService("expenses", "المصروفات", "wallet", 32),
    OyoHomeService("journal", "القيود", "edit", 9),
    OyoHomeService("customers", "العملاء", "people", 33),
    OyoHomeService("employees", "الموظفون", "person", 41),
    OyoHomeService("branches", "الفروع", "building", 25),
    OyoHomeService("reports", "التقارير", "report", 5),
    OyoHomeService("backup", "النسخ الاحتياطي", "backup", 34),
    OyoHomeService("settings", "الإعدادات", "gear", 24),
    // Advanced accounting modules — each tile is enabled when its screen and posting rules land.
    OyoHomeService("accounts", "دليل الحسابات", "clipboard", 36),
    OyoHomeService("vat", "الضريبة", "receipt", 37),
    OyoHomeService("aging", "أعمار الديون", "clock", 38),
    OyoHomeService("cashflow", "التدفقات النقدية", "coins", 39),
    OyoHomeService("analytics", "التقارير التحليلية", "chart", 40),
    OyoHomeService("payroll", "الرواتب", "people", 41),
    OyoHomeService("assets", "الأصول الثابتة", "building", 42),
    OyoHomeService("reconcile", "التسوية البنكية", "bank", 43),
    OyoHomeService("quotes", "عروض الأسعار وأوامر الشراء", "clipboard", 44),
    OyoHomeService("vouchers", "سند قبض وصرف", "receipt", 45),
    OyoHomeService("subscription", "الاشتراك", "spark", 47),
    OyoHomeService("support", "الدعم", "support", 48),
)

internal val serviceGroups = listOf(
    ServiceGroup("selling", "البيع", "store", listOf("pos", "sales", "returns")),
    ServiceGroup("stock", "المخزون", "box", listOf("inventory", "items", "count", "barcode", "suppliers", "purchase")),
    ServiceGroup("finance", "المالية", "coins", listOf("debts", "collection", "cash", "banks", "expenses", "journal")),
    ServiceGroup("admin", "الإدارة", "people", listOf("customers", "employees", "branches", "reports", "backup", "settings", "subscription", "support")),
    ServiceGroup("accounting", "المحاسبة والرقابة", "safe", listOf("accounts", "vat", "aging", "cashflow", "analytics", "payroll", "assets", "reconcile", "quotes", "vouchers", "notices")),
)

@Composable
internal fun OyoServicesDirectory(open: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    // Every tab starts collapsed; tapping a tab reveals only its related tiles.
    var collapsed by remember { mutableStateOf(serviceGroups.map { it.id }.toSet()) }
    val normalizedQuery = query.trim()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Reference search bar (services.tsx:79-87): h-12 rounded-2xl bg-card px-4 shadow-card.
        Row(
            Modifier.fillMaxWidth().height(56.dp).oyoCard(OyoRadius.cardShape).padding(horizontal = 16.dp),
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
                OyoDirectoryServices.firstOrNull { it.id == id }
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
                    .background(OyoCss.card, groupShape)
                    .clip(groupShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            collapsed = if (group.id in collapsed) collapsed - group.id else collapsed + group.id
                        }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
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
                                    Column(
                                        Modifier.weight(1f).oyoCard(RoundedCornerShape(22.dp))
                                            .clickable(enabled = service.tab >= 0, role = Role.Button) { open(service.tab) }
                                            .height(92.dp).padding(horizontal = 3.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                                    ) {
                                        Glyph(service.icon, OyoCss.primaryDeep, Modifier.size(27.dp))
                                        Text(service.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                            color = OyoCss.foreground, maxLines = 2,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                        if (service.tab < 0) Text("قريبًا", fontSize = 10.sp, color = OyoCss.mutedForeground)
                                    }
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
