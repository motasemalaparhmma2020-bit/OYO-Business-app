package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal actual fun ProductMediaEditor(
    imageRefs: List<String>,
    onImageRefsChanged: (List<String>) -> Unit,
    onBarcodeScanned: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("صور المنتج: ${imageRefs.size} من 6", style = MaterialTheme.typography.bodySmall)
        Text("في الويب أضف روابط الصور والباركود يدويًا؛ الكاميرا والاستوديو يعملان داخل تطبيق أندرويد.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal actual fun ProductImagePreview(imageRef: String?, modifier: Modifier) {
    Surface(modifier = modifier, color = Color(0xFFEFF4FA)) {
        Text(if (imageRef.isNullOrBlank()) "بدون صورة" else "صورة المنتج", Modifier.padding(8.dp),
            style = MaterialTheme.typography.labelSmall)
    }
}
