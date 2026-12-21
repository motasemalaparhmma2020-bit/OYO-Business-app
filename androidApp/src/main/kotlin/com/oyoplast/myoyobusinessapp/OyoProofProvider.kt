package com.oyoplast.myoyobusinessapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.ui.LocalOyoReceiptReader
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.oyoplast.myoyobusinessapp.ui.LocalOyoProofPicker
import com.oyoplast.myoyobusinessapp.ui.LocalOyoProofPreview
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OyoProofProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var callback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val receive = callback
        callback = null
        if (uri != null && receive != null) scope.launch {
            val image = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error("invalid image")
                    try {
                        var bytes = byteArrayOf()
                        for (quality in listOf(90, 75, 60, 45)) {
                            bytes = ByteArrayOutputStream().use { out ->
                                require(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out))
                                out.toByteArray()
                            }
                            if (bytes.size <= 850_000) break
                        }
                        require(bytes.size in 11..850_000)
                        "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                    } finally { bitmap.recycle() }
                }.getOrNull()
            }
            if (image != null) receive(image)
            else Toast.makeText(context, "تعذر قراءة الصورة. اختر صورة أخرى.", Toast.LENGTH_LONG).show()
        }
    }
    CompositionLocalProvider(
        LocalOyoReceiptReader provides { data -> readReceipt(data) },
        LocalOyoProofPicker provides { receive: (String) -> Unit ->
            callback = receive
            picker.launch("image/*")
        },
        LocalOyoProofPreview provides { data ->
            val bitmap = remember(data) {
                runCatching {
                    require(data.startsWith("data:image/jpeg;base64,") && data.length <= 2_800_000)
                    val bytes = Base64.decode(data.substringAfter(','), Base64.NO_WRAP)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                }.getOrNull()
            }
            if (bitmap != null) Image(bitmap, "صورة إثبات المستند", Modifier.fillMaxWidth().heightIn(max = 300.dp))
            else Text("تعذر عرض الصورة")
        }
    ) { content() }
}

/** Only the user-selected receipt is processed, locally. No notification access or automatic posting. */
private suspend fun readReceipt(data: String): String = suspendCancellableCoroutine { continuation ->
    require(data.startsWith("data:image/jpeg;base64,") && data.length <= 1_500_000)
    val bytes = Base64.decode(data.substringAfter(','), Base64.NO_WRAP)
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    if (bitmap == null) { continuation.resume(""); return@suspendCancellableCoroutine }
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(InputImage.fromBitmap(bitmap, 0))
        .addOnCompleteListener { task ->
            try {
                if (continuation.isActive) {
                    if (task.isSuccessful) continuation.resume(task.result.text)
                    else continuation.resumeWithException(IllegalStateException("تعذرت قراءة الإيصال"))
                }
            } finally { recognizer.close(); bitmap.recycle() }
        }
}
