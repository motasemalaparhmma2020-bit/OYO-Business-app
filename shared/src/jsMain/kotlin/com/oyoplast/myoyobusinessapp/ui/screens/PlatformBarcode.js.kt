package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private fun jsAutoScanBarcode(done: (String) -> Unit) {
    js("var f = globalThis.oyoScanBarcode; if (typeof f !== 'function') { done(''); return; } f(done);")
}

@Composable
internal actual fun platformAutoScanBarcode(): (((String) -> Unit) -> Unit)? = remember {
    { callback: (String) -> Unit ->
        jsAutoScanBarcode { value ->
            if (value.isNotBlank() && value != "!unsupported") callback(value.trim())
        }
    }
}
