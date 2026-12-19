package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.Ink
import com.oyoplast.myoyobusinessapp.ui.theme.Muted
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimaryDeep
import com.oyoplast.myoyobusinessapp.ui.theme.OyoDanger

@Composable
internal fun OyoHomeServicesCustomizer(
    selected: List<String>,
    saveFailed: Boolean,
    onSelectionChanged: (List<String>) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
) {
    val available = OyoHomeServiceCatalog.filterNot { it.id in selected }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Panel(Modifier.fillMaxWidth()) {
            Text("معاينة الرئيسية", fontWeight = FontWeight.Bold, color = Ink)
            if (selected.isEmpty()) {
                Text("لم تُفعّل أي خدمة", modifier = Modifier.fillMaxWidth(), color = Muted, textAlign = TextAlign.Center)
            } else {
                selected.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { id ->
                            val service = OyoHomeServiceCatalog.first { it.id == id }
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Glyph(service.icon, OyoPrimaryDeep, Modifier.size(24.dp))
                                Text(
                                    service.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        SectionTitle("الخدمات المفعلة (${selected.size}/$MaxHomeServices)")
        Panel(Modifier.fillMaxWidth()) {
            selected.forEachIndexed { index, id ->
                val service = OyoHomeServiceCatalog.first { it.id == id }
                if (index > 0) HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Glyph(service.icon, OyoPrimaryDeep, Modifier.size(24.dp))
                    Text(
                        service.label,
                        Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = {
                        if (index > 0) onSelectionChanged(selected.toMutableList().apply {
                            add(index - 1, removeAt(index))
                        })
                    }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                        Glyph("arrowUp", if (index > 0) OyoPrimary else Muted, Modifier.size(19.dp))
                    }
                    IconButton(onClick = {
                        if (index < selected.lastIndex) onSelectionChanged(selected.toMutableList().apply {
                            add(index + 1, removeAt(index))
                        })
                    }, enabled = index < selected.lastIndex, modifier = Modifier.size(36.dp)) {
                        Glyph("arrowDown", if (index < selected.lastIndex) OyoPrimary else Muted, Modifier.size(19.dp))
                    }
                    Checkbox(
                        checked = true,
                        enabled = selected.size > MinHomeServices,
                        onCheckedChange = {
                            if (selected.size > MinHomeServices) onSelectionChanged(selected - id)
                        },
                    )
                }
            }
        }

        if (available.isNotEmpty()) {
            SectionTitle("خدمات إضافية (${available.size})")
            Panel(Modifier.fillMaxWidth()) {
                available.forEachIndexed { index, service ->
                    if (index > 0) HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Glyph(service.icon, OyoPrimaryDeep, Modifier.size(24.dp))
                        Text(service.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink)
                        Checkbox(
                            checked = false,
                            enabled = selected.size < MaxHomeServices,
                            onCheckedChange = {
                                if (selected.size < MaxHomeServices) onSelectionChanged(selected + service.id)
                            },
                        )
                    }
                }
            }
        }

        if (saveFailed) {
            Text("تعذر حفظ التخصيص على هذا الجهاز. تحقق من التخزين ثم أعد المحاولة.", color = OyoDanger, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(onSave, Modifier.weight(1f)) { Text("حفظ التخصيص") }
            BigButton(onReset, Modifier.weight(1f), variant = OyoButtonVariant.Outline) {
                Text("استعادة الافتراضي")
            }
        }
        Spacer(Modifier.size(4.dp))
    }
}
