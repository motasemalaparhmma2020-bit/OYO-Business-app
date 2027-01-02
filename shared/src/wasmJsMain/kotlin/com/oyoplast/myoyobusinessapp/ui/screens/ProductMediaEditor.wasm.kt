package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@JsFun("(done) => globalThis.oyoPickProductImage(done)")
private external fun pickProductImage(done: (String) -> Unit)
@JsFun("(data,done) => globalThis.oyoViewProof(data,done)")
private external fun viewProductImage(data: String, done: (String) -> Unit)

@Composable
internal actual fun ProductMediaEditor(
    imageRefs: List<String>,
    onImageRefsChanged: (List<String>) -> Unit,
    onBarcodeScanned: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("صور المنتج: ${imageRefs.size} من 1", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = {
            pickProductImage { picked ->
                if (picked.isNotBlank()) onImageRefsChanged(listOf(picked))
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text(if (imageRefs.isEmpty()) "اختيار صورة من الجهاز" else "استبدال صورة المنتج")
        }
        ProductBarcodeScanner(onBarcodeScanned = onBarcodeScanned)
    }
}

@JsFun("(done) => { const f = globalThis.oyoScanBarcode; if (typeof f !== 'function') { done(''); return; } f(done); }")
private external fun scanBarcode(done: (String) -> Unit)

@Composable
internal actual fun ProductBarcodeScanner(compact: Boolean, onBarcodeScanned: (String) -> Unit) {
    val callback by rememberUpdatedState(onBarcodeScanned)
    var message by remember { mutableStateOf<String?>(null) }
    fun start() {
        scanBarcode { value ->
            when {
                value == "!unsupported" -> message = "المسح بالكاميرا يحتاج Chrome على أندرويد؛ أدخل الباركود يدويًا."
                value.isNotBlank() -> { message = null; callback(value.trim()) }
            }
        }
    }
    if (compact) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(OyoCss.primarySoft)
            .clickable(role = Role.Button) { start() }, contentAlignment = Alignment.Center) {
            Glyph("scan", OyoCss.primary, Modifier.size(24.dp))
        }
    } else {
        OutlinedButton(onClick = { start() }, modifier = Modifier.fillMaxWidth()) { Text("مسح الباركود بالكاميرا") }
    }
    if (!compact) message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
internal actual fun ProductImagePreview(imageRef: String?, modifier: Modifier) {
    Surface(modifier = modifier, color = Color(0xFFEFF4FA), onClick = {
        if (!imageRef.isNullOrBlank()) viewProductImage(imageRef) {}
    }) {
        Text(if (imageRef.isNullOrBlank()) "بدون صورة" else "اضغط لمعاينة الصورة", Modifier.padding(8.dp),
            style = MaterialTheme.typography.labelSmall)
    }
}
