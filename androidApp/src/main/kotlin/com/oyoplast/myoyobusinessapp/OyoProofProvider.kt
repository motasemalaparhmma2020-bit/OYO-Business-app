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
import android.content.Context
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream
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
        LocalOyoReceiptReader provides { data -> readReceipt(context, data) },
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

/** Local Arabic OCR via Tesseract. Only the user-selected receipt is processed; nothing is posted automatically. */
private suspend fun readReceipt(context: Context, data: String): String = withContext(Dispatchers.IO) {
    require(data.startsWith("data:image/jpeg;base64,") && data.length <= 1_500_000)
    val bytes = Base64.decode(data.substringAfter(','), Base64.NO_WRAP)
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: return@withContext ""
    try {
        val tess = TessBaseAPI()
        try {
            val dataPath = tessDataPath(context)
            if (!tess.init(dataPath, "ara")) return@withContext ""
            tess.setImage(bitmap)
            tess.getUTF8Text().orEmpty().trim()
        } finally {
            runCatching { tess.recycle() }
        }
    } finally {
        bitmap.recycle()
    }
}

private fun tessDataPath(context: Context): String {
    val base = File(context.filesDir, "tesseract")
    val tessdata = File(base, "tessdata")
    if (!tessdata.exists()) tessdata.mkdirs()
    val target = File(tessdata, "ara.traineddata")
    if (!target.exists() || target.length() == 0L) {
        context.assets.open("tessdata/ara.traineddata").use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }
    }
    return base.absolutePath
}
