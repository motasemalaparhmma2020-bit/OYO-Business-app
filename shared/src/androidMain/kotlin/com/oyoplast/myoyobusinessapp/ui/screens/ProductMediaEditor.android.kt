package com.oyoplast.myoyobusinessapp.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File
import java.io.FileOutputStream

private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

private fun mediaDirectory(context: Context): File =
    File(context.filesDir, "product-media").apply { mkdirs() }

private fun newCameraFile(context: Context): File =
    File(mediaDirectory(context), "product-${System.currentTimeMillis()}-${(0..9999).random()}.jpg")

private fun copyImage(context: Context, uri: Uri): String? {
    val file = File(mediaDirectory(context), "product-${System.currentTimeMillis()}-${(0..9999).random()}.img")
    return runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input ->
            FileOutputStream(file).use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= MAX_IMAGE_BYTES)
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

private fun previewBitmap(ref: String): Bitmap? {
    val path = runCatching { Uri.parse(ref).path }.getOrNull() ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

private fun deleteLocalImage(ref: String) {
    runCatching {
        val path = Uri.parse(ref).path ?: return
        val file = File(path)
        if (file.parentFile?.name == "product-media") file.delete()
    }
}

@Composable
internal actual fun ProductMediaEditor(
    imageRefs: List<String>,
    onImageRefsChanged: (List<String>) -> Unit,
    onBarcodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val currentImages by rememberUpdatedState(imageRefs)
    val imageCallback by rememberUpdatedState(onImageRefsChanged)
    val barcodeCallback by rememberUpdatedState(onBarcodeScanned)
    var message by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (saved && file != null) {
            if (file.exists() && file.length() in 1L..MAX_IMAGE_BYTES.toLong()) {
                imageCallback(listOf(file.toURI().toString()) + currentImages.drop(1))
                message = "تم حفظ صورة الكاميرا محليًا."
            } else {
                file.delete()
                message = "تعذر حفظ الصورة."
            }
        } else file?.delete()
    }
    fun launchCamera() {
        val file = newCameraFile(context)
        pendingCameraFile = file
        val uri = FileProvider.getUriForFile(context, context.packageName + ".productmedia", file)
        cameraLauncher.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else message = "يلزم السماح بالكاميرا لالتقاط الصورة."
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ref = copyImage(context, uri)
            if (ref != null) {
                imageCallback(listOf(ref) + currentImages.drop(1))
                message = "تم نسخ الصورة إلى تخزين التطبيق."
            } else message = "تعذر قراءة الصورة أو حجمها أكبر من 12 ميجابايت."
        }
    }
    val barcodeLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val value = result.contents?.trim().orEmpty()
        if (value.isNotEmpty()) {
            barcodeCallback(value)
            message = "تم إدخال الباركود."
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("صور المنتج", fontWeight = FontWeight.Bold)
        Text("صورة رئيسية واحدة — الصور القديمة محفوظة",
            style = MaterialTheme.typography.bodySmall)
        if (imageRefs.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(imageRefs, key = { _, ref -> ref }) { index, ref ->
                    Card {
                        Column(Modifier.width(132.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val bitmap = remember(ref) { previewBitmap(ref) }
                            if (bitmap != null) {
                                Image(bitmap.asImageBitmap(), "صورة المنتج",
                                    Modifier.fillMaxWidth().height(96.dp), contentScale = ContentScale.Crop)
                            } else {
                                Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                                    Text("تعذر عرض الصورة", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(if (index == 0) "الصورة الرئيسية" else "صورة إضافية",
                                style = MaterialTheme.typography.labelSmall)
                            if (index > 0) TextButton(onClick = {
                                imageCallback(listOf(ref) + currentImages.filterNot { it == ref })
                            }) { Text("اجعلها رئيسية") }
                            TextButton(onClick = {
                                // Keep the persisted file until a committed product update can safely reclaim it.
                                imageCallback(currentImages.filterNot { it == ref })
                            }) { Text("حذف") }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                        launchCamera()
                    else cameraPermission.launch(Manifest.permission.CAMERA)
                },
                enabled = true,
                modifier = Modifier.weight(1f)
            ) { Text(if (imageRefs.isEmpty()) "الكاميرا" else "استبدال بالكاميرا") }
            OutlinedButton(
                onClick = { galleryLauncher.launch(arrayOf("image/*")) },
                enabled = true, // Replaces the primary photo, even for older multi-image products.
                modifier = Modifier.weight(1f)
            ) { Text(if (imageRefs.isEmpty()) "الاستوديو" else "استبدال من الاستوديو") }
        }
        Button(onClick = {
            barcodeLauncher.launch(ScanOptions().apply {
                setPrompt("وجّه الكاميرا نحو باركود المنتج")
                setBeepEnabled(false)
                setOrientationLocked(false)
            })
        }, Modifier.fillMaxWidth()) { Text("مسح الباركود بالكاميرا") }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal actual fun ProductBarcodeScanner(compact: Boolean, onBarcodeScanned: (String) -> Unit) {
    val callback by rememberUpdatedState(onBarcodeScanned)
    var message by remember { mutableStateOf<String?>(null) }
    val barcodeLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val value = result.contents?.trim().orEmpty()
        if (value.isNotEmpty()) {
            callback(value)
            message = "تم إدخال الباركود."
        }
    }
    Button(onClick = {
        barcodeLauncher.launch(ScanOptions().apply {
            setPrompt("وجّه الكاميرا نحو باركود المنتج")
            setBeepEnabled(false)
            setOrientationLocked(false)
        })
    }, if (compact) Modifier.size(48.dp) else Modifier.fillMaxWidth()) {
        if (compact) Text("▥") else Text("مسح الباركود بالكاميرا")
    }
    if (!compact) message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
internal actual fun ProductImagePreview(imageRef: String?, modifier: Modifier) {
    val bitmap = remember(imageRef) { imageRef?.let(::previewBitmap) }
    Surface(modifier = modifier, color = androidx.compose.ui.graphics.Color(0xFFEFF4FA)) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), "صورة المنتج", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("بدون صورة", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

