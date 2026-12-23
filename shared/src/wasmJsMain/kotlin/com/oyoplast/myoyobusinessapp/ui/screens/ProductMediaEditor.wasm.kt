package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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

@Composable
internal actual fun ProductBarcodeScanner(compact: Boolean, onBarcodeScanned: (String) -> Unit) {
    if (compact) Text("▥", style = MaterialTheme.typography.titleLarge)
    else Text("أدخل رقم الباركود في الحقل؛ مسح الكاميرا متاح داخل تطبيق أندرويد.",
        style = MaterialTheme.typography.bodySmall)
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
