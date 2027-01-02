package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun ProductMediaEditor(
    imageRefs: List<String>,
    onImageRefsChanged: (List<String>) -> Unit,
    onBarcodeScanned: (String) -> Unit
)

@Composable
internal expect fun ProductImagePreview(imageRef: String?, modifier: Modifier = Modifier)

@Composable
internal expect fun ProductBarcodeScanner(compact: Boolean = false, onBarcodeScanned: (String) -> Unit)
