package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
