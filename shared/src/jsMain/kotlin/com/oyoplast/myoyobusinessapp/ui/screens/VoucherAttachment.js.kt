package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

private fun pickReceipt(done: (String) -> Unit) {
    js("globalThis.oyoPickReceiptImage(done)")
}

@Composable
internal actual fun rememberVoucherAttachmentPicker(onPicked: (String) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onPicked)
    return remember { { pickReceipt { data -> if (data.isNotBlank()) callback(data) } } }
}
