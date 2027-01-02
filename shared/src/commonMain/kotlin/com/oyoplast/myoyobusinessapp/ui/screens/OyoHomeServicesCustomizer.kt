package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius

/**
 * تخصيص «خدماتي» في الرئيسية: تظهر هنا **كل البلاطات** في قائمة واحدة.
 * المفعّلة أولًا بترتيبها (مع أسهم الترتيب) ثم بقية البلاطات لإضافتها.
 */
@Composable
internal fun OyoHomeServicesCustomizer(
    selected: List<String>,
    saveFailed: Boolean,
    onSelectionChanged: (List<String>) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
) {
    val previewShape = RoundedCornerShape(OyoRadius.hero)
    val off = OyoHomeServiceCatalog.filterNot { it.id in selected }
    val all = selected.mapNotNull { id -> OyoHomeServiceCatalog.firstOrNull { it.id == id } } + off
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // معاينة الرئيسية كما ستظهر بترتيب البلاطات المفعّلة
        Column(
            Modifier.fillMaxWidth()
                .clip(previewShape)
                .background(OyoCss.primarySoft.copy(alpha = 0.5f))
                .border(1.dp, OyoCss.primarySoft, previewShape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("معاينة الرئيسية", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Glyph("grid", OyoCss.primary, Modifier.size(20.dp))
            }
            if (selected.isEmpty()) {
                Text(
                    "لم تُفعّل أي بلاطة",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    fontSize = 14.sp,
                    color = OyoCss.mutedForeground,
                    textAlign = TextAlign.Center,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selected.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { id ->
                                val service = OyoHomeServiceCatalog.first { it.id == id }
                                ServiceTile(
                                    service.icon,
                                    service.label,
                                    onClick = {},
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

        SectionTitle(
            "كل البلاطات (${selected.size}/$MaxHomeServices)",
            action = { OyoPill("فعّل ما تريد وارتّب بالأسهم", OyoTone.Info, "info") },
        )
        Panel(Modifier.fillMaxWidth()) {
            all.forEachIndexed { index, service ->
                val on = index < selected.size
                if (index > 0) HorizontalDivider(color = OyoCss.border)
                Row(
                    Modifier.fillMaxWidth().height(58.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Glyph(service.icon, if (on) OyoCss.primaryDeep else OyoCss.mutedForeground, Modifier.size(26.dp))
                    Text(
                        service.label,
                        Modifier.weight(1f),
                        fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) OyoCss.foreground else OyoCss.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (on) {
                        IconButton(onClick = {
                            if (index > 0) onSelectionChanged(selected.toMutableList().apply {
                                add(index - 1, removeAt(index))
                            })
                        }, enabled = index > 0, modifier = Modifier.size(32.dp)) {
                            Glyph("arrowUp", if (index > 0) OyoCss.primary else OyoCss.mutedForeground, Modifier.size(18.dp))
                        }
                        IconButton(onClick = {
                            if (index < selected.lastIndex) onSelectionChanged(selected.toMutableList().apply {
                                add(index + 1, removeAt(index))
                            })
                        }, enabled = index < selected.lastIndex, modifier = Modifier.size(32.dp)) {
                            Glyph("arrowDown", if (index < selected.lastIndex) OyoCss.primary else OyoCss.mutedForeground, Modifier.size(18.dp))
                        }
                    } else {
                        Spacer(Modifier.width(64.dp))
                    }
                    Switch(
                        checked = on,
                        enabled = if (on) selected.size > MinHomeServices else true,
                        onCheckedChange = {
                            if (on) {
                                if (selected.size > MinHomeServices) onSelectionChanged(selected - service.id)
                            } else {
                                onSelectionChanged(selected + service.id)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OyoCss.primaryForeground,
                            checkedTrackColor = OyoCss.primary,
                            uncheckedThumbColor = OyoCss.card,
                            uncheckedTrackColor = OyoCss.muted,
                        ),
                    )
                }
            }
        }

        if (saveFailed) {
            Text(
                "تعذر حفظ التخصيص على هذا الجهاز. تحقق من التخزين ثم أعد المحاولة.",
                color = OyoCss.destructive,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(4.dp))
        BigButton(onSave) { Text("حفظ التخصيص", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Box(
            Modifier.fillMaxWidth().clip(OyoRadius.pillShape)
                .clickable(role = Role.Button, onClick = onReset)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("استعادة الافتراضي", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.primary)
        }
        Spacer(Modifier.height(10.dp))
    }
}
