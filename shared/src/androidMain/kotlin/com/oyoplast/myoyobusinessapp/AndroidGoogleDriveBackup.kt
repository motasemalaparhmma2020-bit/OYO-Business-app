package com.oyoplast.myoyobusinessapp

import android.content.Context
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.oyoplast.myoyobusinessapp.ui.DriveBackupActions
import com.oyoplast.myoyobusinessapp.ui.DriveBook
import com.oyoplast.myoyobusinessapp.ui.GoogleDriveBackup
import com.oyoplast.myoyobusinessapp.ui.driveDayKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resumeWithException

/** Google Drive stores the plain ledger export; no recovery password or encryption. */
class AndroidGoogleDriveBackup(private val context: Context) : GoogleDriveBackup {
    private val prefs = context.getSharedPreferences("oyo.drive.backup.v1", Context.MODE_PRIVATE)
    private val work = Mutex()
    private val status = mutableStateMapOf<String, String>()
    private val linked = mutableStateMapOf<String, Boolean>()
    private val driveScope = "https://www.googleapis.com/auth/drive.file"
    private data class Link(val owner: String, val hash: String = "", val day: Long = 0L)

    private fun read(kind: String): Link? {
        val raw = prefs.getString(kind, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            Link(json.getString("owner"), json.optString("hash"), json.optLong("day"))
        }.getOrNull()
    }
    private fun write(kind: String, link: Link) {
        val json = JSONObject().put("owner", link.owner).put("hash", link.hash).put("day", link.day).toString()
        check(prefs.edit().putString(kind, json).commit())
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
        if (!book.canUpload()) { status[book.kind] = "مرتبط بجوجل. سيبدأ النسخ عند توفر بيانات."; return }
        check(owner(token) == link.owner)
        val source = book.snapshot()
        val hash = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(source.encodeToByteArray()), Base64.NO_WRAP)
        val today = driveDayKey(System.currentTimeMillis())
        if (hash == link.hash) {
            if (link.day != today && read(book.kind) == link) write(book.kind, link.copy(day = today))
            status[book.kind] = "النسخة الاحتياطية محدثة."; return
        }
        val data = requireNotNull(book.seal(source))
        require(data.isNotEmpty() && data.length <= 17_000_000)
        val boundary = "oyo-" + UUID.randomUUID()
        val meta = JSONObject().put("name", "OYO-${book.kind}-${System.currentTimeMillis()}.oyobak")
            .put("mimeType", "application/octet-stream")
            .put("appProperties", JSONObject().put("oyoBook", book.kind))
        val body = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
            "--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n$data\r\n--$boundary--\r\n").encodeToByteArray()
        val result = JSONObject(http(token, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
            "POST", "multipart/related; boundary=$boundary", body))
        check(result.getString("id").isNotBlank())
        if (read(book.kind) == link) write(book.kind, link.copy(hash = hash, day = today))
        status[book.kind] = "تم حفظ نسخة في Google Drive."
    }
    private suspend fun restore(book: DriveBook, token: String): Boolean {
        require(book.canRestore())
        val configured = read(book.kind)
        if (configured != null) check(owner(token) == configured.owner)
        val query = "trashed = false and appProperties has { key='oyoBook' and value='${book.kind}' }"
        val params = "q=${encode(query)}&orderBy=createdTime%20desc&pageSize=1&fields=files%28id%29"
        val array = JSONObject(http(token, "https://www.googleapis.com/drive/v3/files?$params")).getJSONArray("files")
        if (array.length() == 0) { status[book.kind] = "لا توجد نسخة لهذا الدفتر في حساب Google."; return false }
        val id = array.getJSONObject(0).getString("id")
        val data = http(token, "https://www.googleapis.com/drive/v3/files/${encode(id)}?alt=media")
        if (!book.canRestore() || !book.restore(data)) {
            status[book.kind] = "رفض الاستعادة: تحقق من الدفتر الفارغ."
            return false
        }
        status[book.kind] = "تمت الاستعادة."
        return true
    }

    @Composable override fun Controls(book: DriveBook, restoreOnly: Boolean) {
        val scope = rememberCoroutineScope()
        var busy by remember(book.kind) { mutableStateOf(false) }
        var operation by remember(book.kind) { mutableStateOf("link") }
        var confirmDisconnect by remember(book.kind) { mutableStateOf(false) }
        val savedLink = remember(book.kind) { read(book.kind) }
        val isLinked = linked[book.kind] ?: (savedLink != null)
        val invalidStoredLink = prefs.contains(book.kind) && !isLinked
        val actions = DriveBackupActions(book.canManage(), isLinked, book.canUpload(),
            book.canRestore(), busy, restoreOnly, invalidStoredLink)
        fun failure(message: String = "تعذر الاتصال بجوجل. تحقق من الإنترنت والحساب المسموح للاختبار ثم حاول مجددًا.") {
            busy = false
            status[book.kind] = message
        }
        fun finish(result: AuthorizationResult) {
            val token = result.accessToken
            if (token.isNullOrBlank()) { failure("لم تمنح Google إذن الوصول إلى Drive."); return }
            scope.launch {
                try {
                    work.withLock {
                        check(book.canManage())
                        val existing = read(book.kind)
                        val id = owner(token)
                        if (existing != null && id != existing.owner) {
                            failure("اختر حساب Google المرتبط سابقًا بهذا الدفتر.")
                            return@withLock
                        }
                        when (operation) {
                            "restore" -> {
                                if (restore(book, token)) {
                                    write(book.kind, Link(id))
                                    linked[book.kind] = true
                                }
                            }
                            "backup" -> {
                                check(existing != null)
                                upload(book, token, existing)
                            }
                            else -> {
                                if (existing == null) write(book.kind, Link(id))
                                linked[book.kind] = true
                                status[book.kind] = "تم ربط Google. سيُنسخ دفترك تلقائيًا."
                            }
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { failure() }
                finally { busy = false }
            }
        }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            if (r.resultCode != android.app.Activity.RESULT_OK) failure("أُلغيت موافقة Google. يمكنك المحاولة مجددًا.")
            else runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(r.data) }
                .onSuccess(::finish).onFailure { failure() }
        }
        fun begin(mode: String) {
            if (!book.canManage() || busy) return
            operation = mode; busy = true
            status[book.kind] = "بانتظار موافقة Google..."
            Identity.getAuthorizationClient(context).authorize(request())
                .addOnSuccessListener { result ->
                    if (result.hasResolution()) {
                        val pending = result.pendingIntent
                        if (pending == null) failure()
                        else runCatching { launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build()) }.onFailure { failure() }
                    } else finish(result)
                }.addOnFailureListener { failure() }.addOnCanceledListener { failure("أُلغيت العملية.") }
        }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (restoreOnly) "استعادة من Google Drive" else "حساب Google Drive",
                    style = MaterialTheme.typography.titleLarge)
                Text(when {
                    invalidStoredLink -> "تعذرت قراءة إعداد الربط المحفوظ على الجهاز."
                    isLinked -> "Google مرتبط • النسخ تلقائي أثناء تشغيل أويو"
                    else -> "اربط حسابك لحفظ بياناتك واستعادتها."
                }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!book.canManage()) Text("هذا الحساب لا يملك صلاحية إدارة النسخ.")
                else {
                    if (!isLinked && !restoreOnly && !invalidStoredLink) {
                        Button(onClick = { begin("link") }, modifier = Modifier.fillMaxWidth(), enabled = actions.canLink) {
                            Text("ربط حساب Google")
                        }
                    }
                    if (!restoreOnly && isLinked && !invalidStoredLink) {
                        Button(onClick = { begin("backup") }, modifier = Modifier.fillMaxWidth(),
                            enabled = actions.canBackup) { Text("نسخ الآن") }
                        if (!book.canUpload()) Text("سيبدأ النسخ عند توفر بيانات.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (book.canRestore() && !invalidStoredLink) {
                        OutlinedButton(onClick = { begin("restore") }, modifier = Modifier.fillMaxWidth(),
                            enabled = actions.canRestore) { Text("استعادة نسخة من Google Drive") }
                    } else if (!restoreOnly) {
                        Text("الاستعادة متاحة لدفتر فارغ، لحماية بياناتك الحالية.", style = MaterialTheme.typography.bodySmall)
                    }
                    if ((!restoreOnly && isLinked) || invalidStoredLink) TextButton(onClick = { confirmDisconnect = true }, enabled = !busy) {
                        Text("إلغاء الربط على هذا الجهاز")
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                status[book.kind]?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        if (confirmDisconnect) AlertDialog(onDismissRequest = { confirmDisconnect = false },
            title = { Text("إلغاء الربط؟") }, text = { Text("ستتوقف النسخ على هذا الجهاز. لن تُحذف بياناتك أو النسخ الموجودة في Google Drive.") },
            confirmButton = { TextButton(onClick = {
                confirmDisconnect = false
                scope.launch {
                    work.withLock {
                        if (book.canManage() && prefs.edit().remove(book.kind).commit()) {
                            linked[book.kind] = false
                            status[book.kind] = "تم إلغاء الربط على هذا الجهاز."
                        }
                    }
                }
            }) { Text("إلغاء الربط") } },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("رجوع") } })
    }
    @Composable override fun Auto(book: DriveBook) {
        LaunchedEffect(book) {
            while (isActive) {
                if (!prefs.contains(book.kind) || !book.canUpload()) { delay(120_000); continue }
                try {
                    work.withLock {
                        val current = read(book.kind) ?: return@withLock
                        if (!book.canManage()) return@withLock
                        if (current.day == driveDayKey(System.currentTimeMillis())) return@withLock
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
                delay(120_000)
            }
        }
    }
}
