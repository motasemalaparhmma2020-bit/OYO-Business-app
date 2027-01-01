package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.ui.theme.*

// Opt-in primitives for non-home forms; the existing app header and navigation are unchanged.
@Composable
internal fun OyoFormHeader(title: String, onBack: () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OyoSpace.md)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack)
            .semantics { contentDescription = "رجوع" }, contentAlignment = Alignment.Center) {
            Glyph("back", OyoCss.foreground, Modifier.size(20.dp).graphicsLayer { scaleX = if (rtl) -1f else 1f })
        }
        Text(title, fontSize = OyoType.screenTitle, fontWeight = FontWeight.Bold,
            color = OyoCss.foreground, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun OyoFormField(label: String, value: String, onChange: (String) -> Unit, decimal: Boolean = false) {
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = OyoType.body)
    OutlinedTextField(
        value = value, onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(OyoRadius.lg),
        textStyle = if (decimal) style.copy(textDirection = TextDirection.Ltr) else style,
        keyboardOptions = if (decimal) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
    )
}

@Composable
internal fun OyoPickerField(label: String, value: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(OyoRadius.lg)
    Column(verticalArrangement = Arrangement.spacedBy(OyoSpace.xs)) {
        Text(label, fontSize = OyoType.caption, color = OyoCss.mutedForeground, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(OyoCss.card)
            .border(1.dp, OyoCss.border, shape).oyoTap(onClick)
            .semantics { contentDescription = "$label: $value" }
            .padding(horizontal = OyoSpace.md, vertical = OyoSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OyoSpace.sm)) {
            Text(value, Modifier.weight(1f), fontSize = OyoType.body, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) OyoCss.foreground else OyoCss.mutedForeground,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Glyph("chevronDown", OyoCss.mutedForeground, Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun <T> OyoPickerSheet(title: String, options: List<Pair<T, String>>, value: T,
    onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    OyoSheet(onDismiss, title) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            SheetOptions(options, value, onSelect)
        }
    }
}
