package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable

@Composable
internal expect fun ProductMediaEditor(
    imageRefs: List<String>,
    onImageRefsChanged: (List<String>) -> Unit,
    onBarcodeScanned: (String) -> Unit
)
