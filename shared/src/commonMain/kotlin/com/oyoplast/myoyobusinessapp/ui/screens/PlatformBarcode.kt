package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable

/**
 * Starts the camera scanner once (used when the barcode tab opens) and returns the
 * scanned code, or null when the platform has no scanner available.
 */
@Composable
internal expect fun platformAutoScanBarcode(): (((String) -> Unit) -> Unit)?
