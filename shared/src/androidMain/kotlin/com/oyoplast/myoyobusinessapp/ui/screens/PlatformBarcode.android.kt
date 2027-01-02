package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

@Composable
internal actual fun platformAutoScanBarcode(): (((String) -> Unit) -> Unit)? {
    val holder = remember { mutableStateOf<((String) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val value = result.contents?.trim().orEmpty()
        val callback = holder.value
        holder.value = null
        if (value.isNotEmpty()) callback?.invoke(value)
    }
    return remember(launcher) {
        { callback: (String) -> Unit ->
            holder.value = callback
            runCatching {
                launcher.launch(ScanOptions().apply {
                    setPrompt("وجّه الكاميرا نحو باركود المنتج")
                    setBeepEnabled(false)
                    setOrientationLocked(false)
                })
            }.onFailure { holder.value = null }
        }
    }
}
