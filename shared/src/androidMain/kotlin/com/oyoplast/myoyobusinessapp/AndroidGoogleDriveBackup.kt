package com.oyoplast.myoyobusinessapp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.oyoplast.myoyobusinessapp.ui.DriveBook
import com.oyoplast.myoyobusinessapp.ui.GoogleDriveBackup
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resumeWithException

/** No OAuth token or recovery password is stored in plaintext, logged, or sent to OYO servers. */
class AndroidGoogleDriveBackup(private val context: Context) : GoogleDriveBackup {
    private val prefs = context.getSharedPreferences("oyo.drive.backup.v1", Context.MODE_PRIVATE)
    private val work = Mutex()
    private val status = mutableStateMapOf<String, String>()
    private val linked = mutableStateMapOf<String, Boolean>()
    private val driveScope = "https://www.googleapis.com/auth/drive.file"
    private data class Link(val owner: String, val password: String, val hash: String = "")
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey("oyo.drive.recovery.v1", null) as? SecretKey
            ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder("oyo.drive.recovery.v1",
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
    }
    private fun read(kind: String): Link? {
        val raw = prefs.getString(kind, null) ?: return null
        val bytes = Base64.decode(raw, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        cipher.updateAAD(kind.encodeToByteArray())
        val json = JSONObject(cipher.doFinal(bytes.copyOfRange(12, bytes.size)).decodeToString())
        return Link(json.getString("owner"), json.getString("password"), json.optString("hash"))
    }
    private fun write(kind: String, link: Link) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(kind.encodeToByteArray())
        val bytes = cipher.iv + cipher.doFinal(JSONObject().put("owner", link.owner)
            .put("password", link.password).put("hash", link.hash).toString().encodeToByteArray())
        check(prefs.edit().putString(kind, Base64.encodeToString(bytes, Base64.NO_WRAP)).commit())
    }
    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(driveScope))).build()
    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { if (c.isActive) c.resumeWith(Result.success(it)) }
        addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }
    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
    private suspend fun http(token: String, url: String, method: String = "GET",
                             contentType: String? = null, body: ByteArray? = null): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects = false
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.useCaches = false
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", requireNotNull(contentType))
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            check(c.responseCode in 200..299) { "Drive request rejected" }
            c.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(output.size() + n <= 18_000_000)
                    output.write(buffer, 0, n)
                }
                output.toByteArray().decodeToString()
            }
        } finally { c.disconnect() }
    }
    private suspend fun owner(token: String): String =
        JSONObject(http(token, "https://www.googleapis.com/drive/v3/about?fields=user%28permissionId%29"))
            .getJSONObject("user").getString("permissionId").also { require(it.isNotBlank()) }

    private suspend fun upload(book: DriveBook, token: String, link: Link) {
        if (!book.canUpload()) { status[book.kind] = "لا توجد بيانات جاهزة للنسخ."; return }
        check(owner(token) == link.owner)
        val source = book.snapshot()
        val hash = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(source.encodeToByteArray()), Base64.NO_WRAP)
        if (hash == link.hash) { status[book.kind] = "النسخة الاحتياطية محدثة."; return }
        val sealed = requireNotNull(book.seal(source, link.password))
        require(sealed.isNotEmpty() && sealed.length <= 17_000_000 && sealed != source)
        val boundary = "oyo-" + UUID.randomUUID()
        val meta = JSONObject().put("name", "OYO-${book.kind}-${System.currentTimeMillis()}.oyobak")
            .put("mimeType", "application/octet-stream")
            .put("appProperties", JSONObject().put("oyoBook", book.kind))
        val body = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
            "--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n$sealed\r\n--$boundary--\r\n").encodeToByteArray()
        val result = JSONObject(http(token, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
            "POST", "multipart/related; boundary=$boundary", body))
        check(result.getString("id").isNotBlank())
        if (read(book.kind) == link) write(book.kind, link.copy(hash = hash))
        status[book.kind] = "تم حفظ نسخة مشفرة في Google Drive."
    }
    private suspend fun restore(book: DriveBook, token: String, password: String): Boolean {
        require(book.canRestore())
        val configured = read(book.kind)
        if (configured != null) check(owner(token) == configured.owner)
        val query = "trashed = false and appProperties has { key='oyoBook' and value='${book.kind}' }"
        val params = "q=${encode(query)}&orderBy=createdTime%20desc&pageSize=1&fields=files%28id%29"
        val array = JSONObject(http(token, "https://www.googleapis.com/drive/v3/files?$params")).getJSONArray("files")
        if (array.length() == 0) { status[book.kind] = "لا توجد نسخة لهذا الدفتر في حساب Google."; return false }
        val id = array.getJSONObject(0).getString("id")
        val encrypted = http(token, "https://www.googleapis.com/drive/v3/files/${encode(id)}?alt=media")
        if (!book.canRestore() || !book.restore(encrypted, password)) {
            status[book.kind] = "رفض الاستعادة: تحقق من كلمة الاسترداد والدفتر الفارغ."
            return false
        }
        status[book.kind] = "تمت الاستعادة."
        return true
    }
    @Composable override fun Controls(book: DriveBook) {
        val scope = rememberCoroutineScope()
        var password by remember(book.kind) { mutableStateOf("") }
        var repeated by remember(book.kind) { mutableStateOf("") }
        var busy by remember(book.kind) { mutableStateOf(false) }
        var operation by remember(book.kind) { mutableStateOf("backup") }
        var confirmRestore by remember { mutableStateOf(false) }
        val isLinked = linked[book.kind] ?: (prefs.contains(book.kind))
        fun failure() { busy = false; status[book.kind] = "لم يكتمل ربط Google أو النسخ. تحقق من الإذن والإنترنت." }
        fun finish(result: AuthorizationResult) {
            val token = result.accessToken
            if (token.isNullOrBlank()) { failure(); return }
            scope.launch {
                try {
                    work.withLock {
                        if (operation == "restore") {
                            if (restore(book, token, password)) { password = ""; repeated = "" }
                        } else {
                            val existing = read(book.kind)
                            val id = owner(token)
                            val link = existing ?: Link(id, password.also { require(it.length >= 12) })
                            check(id == link.owner) { "Google account changed" }
                            write(book.kind, link)
                            linked[book.kind] = true
                            password = ""; repeated = ""
                            upload(book, token, link)
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { failure() }
                finally { busy = false }
            }
        }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            if (r.resultCode != android.app.Activity.RESULT_OK) failure()
            else runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(r.data) }
                .onSuccess(::finish).onFailure { failure() }
        }
        fun begin(mode: String) {
            operation = mode; busy = true
            status[book.kind] = "بانتظار موافقة Google..."
            Identity.getAuthorizationClient(context).authorize(request())
                .addOnSuccessListener { result ->
                    if (result.hasResolution()) {
                        val pending = result.pendingIntent
                        if (pending == null) failure()
                        else runCatching { launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build()) }.onFailure { failure() }
                    } else finish(result)
                }.addOnFailureListener { failure() }.addOnCanceledListener { failure() }
        }
        Text("Google Drive", style = MaterialTheme.typography.titleMedium)
        Text(if (isLinked) "النسخ التلقائي أثناء تشغيل أويو." else "اربط Google مرة واحدة لحفظ نسخة خاصة بك.")
        if (!isLinked || book.canRestore()) {
            OutlinedTextField(password, { password = it.take(128) }, label = { Text("كلمة استرداد النسخة (مرة واحدة)") },
                modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            if (!isLinked && book.canUpload()) {
                OutlinedTextField(repeated, { repeated = it.take(128) }, label = { Text("تأكيد كلمة الاسترداد") },
                    modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, visualTransformation = PasswordVisualTransformation())
            }
            Text("احتفظ بكلمة الاسترداد خارج الجهاز. ستحتاجها عند تغيير الهاتف.")
        }
        Button(onClick = { begin("backup") }, modifier = Modifier.fillMaxWidth(),
            enabled = !busy && book.canUpload() && (isLinked || password.length >= 12 && password == repeated)) {
            Text(if (isLinked) "نسخ الآن" else "ربط حساب Google")
        }
        OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.fillMaxWidth(),
            enabled = !busy && book.canRestore() && password.length >= 12) { Text("استعادة من Google Drive") }
        if (isLinked) TextButton(onClick = {
            if (prefs.edit().remove(book.kind).commit()) { linked[book.kind] = false; status[book.kind] = "تم إيقاف النسخ على هذا الجهاز." }
        }, enabled = !busy) { Text("إيقاف النسخ التلقائي") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        status[book.kind]?.let { Text(it) }
        if (confirmRestore) AlertDialog(onDismissRequest = { confirmRestore = false },
            title = { Text("استعادة آخر نسخة") }, text = { Text("لن يُستبدل أي دفتر غير فارغ.") },
            confirmButton = { TextButton(onClick = { confirmRestore = false; begin("restore") }) { Text("استعادة") } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("إلغاء") } })
    }
    @Composable override fun Auto(book: DriveBook) {
        LaunchedEffect(book) {
            while (isActive) {
                delay(120_000)
                if (!prefs.contains(book.kind) || !book.canUpload()) continue
                try {
                    work.withLock {
                        val current = read(book.kind) ?: return@withLock
                        val result = Identity.getAuthorizationClient(context).authorize(request()).awaitResult()
                        val token = result.accessToken
                        if (result.hasResolution() || token.isNullOrBlank()) {
                            status[book.kind] = "أعد الموافقة على Google من النسخ الاحتياطي."
                            return@withLock
                        }
                        if (read(book.kind) == current) upload(book, token, current)
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { status[book.kind] = "تعذّر النسخ مؤقتًا. ستتم إعادة المحاولة." }
            }
        }
    }
}
