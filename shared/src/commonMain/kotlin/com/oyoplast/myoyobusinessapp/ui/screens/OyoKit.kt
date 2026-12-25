package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

/** OYO-UI-01: the shared building blocks of the unified OYO look (top bar, segmented switch,
 *  labelled field, KPI card, primary button and the report footer). Every new screen uses these. */
@Composable internal fun OyoTopBar(title: String, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onBack() }.padding(6.dp)) {
            Glyph("back", OyoCss.foreground, Modifier.height(22.dp))
        }
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable internal fun OyoSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OyoCss.secondary).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { index, label ->
            val on = index == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                .background(if (on) OyoCss.primary else OyoCss.secondary)
                .clickable { onSelect(index) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) OyoCss.primaryForeground else OyoCss.mutedForeground)
            }
        }
    }
}

@Composable internal fun OyoField(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean = false, hint: String = "") {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label) }, placeholder = { if (hint.isNotBlank()) Text(hint) },
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        shape = RoundedCornerShape(14.dp))
}

@Composable internal fun OyoKpiCard(value: String, caption: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OyoCss.primary).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
        Text(caption, fontSize = 12.5.sp, color = OyoCss.primaryForeground)
    }
}

@Composable internal fun OyoPrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(if (enabled) OyoCss.primary else OyoCss.mutedForeground.copy(alpha = 0.35f))
        .clickable(enabled = enabled) { onClick() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryForeground)
    }
}

@Composable internal fun OyoReportFooter(onShare: () -> Unit, onPrint: () -> Unit, onPdf: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("مشاركة" to onShare, "طباعة" to onPrint, "PDF" to onPdf).forEach { (label, action) ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(OyoCss.secondary)
                .clickable { action() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground, textAlign = TextAlign.Center)
            }
        }
    }
}
