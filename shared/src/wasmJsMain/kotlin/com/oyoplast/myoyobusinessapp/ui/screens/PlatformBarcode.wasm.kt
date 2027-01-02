package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@JsFun("(done) => { const f = globalThis.oyoScanBarcode; if (typeof f !== 'function') { done(''); return; } f(done); }")
private external fun jsAutoScanBarcode(done: (String) -> Unit)

@Composable
internal actual fun platformAutoScanBarcode(): (((String) -> Unit) -> Unit)? = remember {
    { callback: (String) -> Unit ->
        jsAutoScanBarcode { value ->
            if (value.isNotBlank() && value != "!unsupported") callback(value.trim())
        }
    }
}
