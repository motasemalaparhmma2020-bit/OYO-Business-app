package com.oyoplast.myoyobusinessapp.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileOutputStream

private const val MAX_RECEIPT_BYTES = 8 * 1024 * 1024

private fun receiptDirectory(context: Context): File =
    File(context.filesDir, "voucher-media").apply { mkdirs() }

/** Copies the picked receipt photo into the app's own storage; only a local path is kept. */
private fun copyReceipt(context: Context, uri: Uri): String? {
    val file = File(receiptDirectory(context), "receipt-${System.currentTimeMillis()}.img")
    return runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input ->
            FileOutputStream(file).use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= MAX_RECEIPT_BYTES)
                    output.write(buffer, 0, count)
                }
            }
        }
        file.toURI().toString()
    }.getOrElse {
        file.delete()
        null
    }
}

@Composable
internal actual fun rememberVoucherAttachmentPicker(onPicked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val ref = copyReceipt(context, uri)
            if (ref != null) callback(ref)
        }
    }
    return remember(launcher) { { launcher.launch("image/*") } }
}
