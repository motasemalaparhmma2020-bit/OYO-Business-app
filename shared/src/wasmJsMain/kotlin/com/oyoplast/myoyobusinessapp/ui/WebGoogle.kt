package com.oyoplast.myoyobusinessapp.ui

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.coroutines.resume

@JsFun("(clientId, nonce, done) => { const f = globalThis.oyoGoogleSignIn; if (typeof f !== 'function') { done(''); return; } f(clientId, nonce, done); }")
private external fun jsGoogleSignIn(clientId: String, nonce: String, done: (String) -> Unit)

@JsFun("(fn, a, b, done) => { const f = globalThis[fn]; if (typeof f !== 'function') { done(''); return; } f(a, b, done); }")
private external fun jsCall2(fn: String, a: String, b: String, done: (String) -> Unit)

@JsFun("(fn, a, b, c, done) => { const f = globalThis[fn]; if (typeof f !== 'function') { done(''); return; } f(a, b, c, done); }")
private external fun jsCall3(fn: String, a: String, b: String, c: String, done: (String) -> Unit)

@JsFun("(fn, a, done) => { const f = globalThis[fn]; if (typeof f !== 'function') { done(''); return; } f(a, done); }")
private external fun jsCall1(fn: String, a: String, done: (String) -> Unit)

@JsFun("(key, installation, done) => { const f = globalThis.oyoWebPushSubscribe; if (typeof f !== 'function') { done(''); return; } f(key, done); }")
private external fun jsWebPushSubscribe(key: String, done: (String) -> Unit)

@JsFun("() => { try { let v = globalThis.localStorage.getItem('oyo.push.installation'); if (!v) { v = crypto.randomUUID(); globalThis.localStorage.setItem('oyo.push.installation', v); } return v; } catch (e) { return ''; } }")
private external fun jsPushInstallation(): String

@JsFun("(key) => { try { return globalThis.localStorage.getItem(key) || '' } catch (e) { return '' } }")
private external fun webStoreGet(key: String): String

@JsFun("() => { try { return globalThis.oyoSiteOrigin ? globalThis.oyoSiteOrigin() : '' } catch (e) { return '' } }")
private external fun jsSiteOrigin(): String

@JsFun("(key, value) => { try { globalThis.localStorage.setItem(key, value); return true } catch (e) { return false } }")
private external fun webStoreSet(key: String, value: String): Boolean

@JsFun("(key) => { try { globalThis.localStorage.removeItem(key); return true } catch (e) { return false } }")
private external fun webStoreRemove(key: String): Boolean

private suspend fun js2(fn: String, a: String, b: String): String = suspendCancellableCoroutine { cont ->
    var finished = false
    jsCall2(fn, a, b) { value ->
        if (!finished) { finished = true; if (cont.isActive) cont.resume(value) }
    }
}

private suspend fun js3(fn: String, a: String, b: String, c: String): String = suspendCancellableCoroutine { cont ->
    var finished = false
    jsCall3(fn, a, b, c) { value ->
        if (!finished) { finished = true; if (cont.isActive) cont.resume(value) }
    }
}

private suspend fun js1(fn: String, a: String): String = suspendCancellableCoroutine { cont ->
    var finished = false
    jsCall1(fn, a) { value ->
        if (!finished) { finished = true; if (cont.isActive) cont.resume(value) }
    }
}

private class WebDriveConfig(val clientId: () -> String)

/** Google rejects the popup for reasons the page cannot observe. Name the reason, and for the
 *  OAuth origin allow-list state the exact origin the owner has to add in Google Cloud Console. */
private fun driveAuthorizeFailure(code: String): String {
    val hint = googleOriginHint(runCatching { jsSiteOrigin() }.getOrNull().orEmpty())
    return when (code) {
        "2" -> "الخادم لم يرسل معرّف تطبيق Google (GOOGLE_CLIENT_ID). اضبطه في إعدادات عامل الربط ثم أعد النشر."
        "3" -> "تعذر تحميل خدمة دخول Google. تحقق من الإنترنت أو من مانع الإعلانات ثم حاول مجددًا."
        "4" -> "انتهت مهلة انتظار نافذة موافقة Google قبل إكمال الربط." + hint
        else -> "لم تُمنح موافقة Google على Drive." + hint
    }
}

/** Google Sign-In and Google Drive on the web (wasm target), mirroring the Android providers. */
@Composable
fun WebGoogleProviders(content: @Composable () -> Unit) {
    var clientId by remember { mutableStateOf("") }
    val call = postingReader()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        runCatching {
            val me = api(call, req("me")) as JsonObject
            clientId = me["driveClient"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }
        runCatching { registerWebPush(call) }
    }
    val drive = remember { WebGoogleDriveBackup(WebDriveConfig { clientId }) }
    CompositionLocalProvider(
        LocalWebPushEnabler provides {
            scope.launch { runCatching { registerWebPush(call) } }
        },
        LocalOyoGoogleIdentity provides { id, nonce ->
            suspendCancellableCoroutine { cont ->
                var finished = false
                jsGoogleSignIn(id, nonce) { token ->
                    if (!finished) { finished = true; if (cont.isActive) cont.resume(token) }
                }
            }
        },
        LocalOyoSiteOrigin provides { runCatching { jsSiteOrigin() }.getOrNull().orEmpty() },
        LocalGoogleDriveBackup provides drive,
    ) { content() }
}

/** Same contract as the Android Drive backup: encrypted export in appDataFolder-like Drive files. */
private class WebGoogleDriveBackup(private val config: WebDriveConfig) : GoogleDriveBackup {
    private val work = Mutex()
    private val status = mutableStateMapOf<String, String>()
    private val linked = mutableStateMapOf<String, Boolean>()
    private val secured = mutableStateMapOf<String, Boolean>()

    private data class Link(val owner: String, val password: String = "", val hash: String = "", val day: Long = 0L)

    private fun key(kind: String) = "oyo.drive.backup.v1.$kind"

    private fun read(kind: String): Link? {
        val raw = runCatching { webStoreGet(key(kind)) }.getOrNull().orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val obj = Json.parseToJsonElement(raw) as JsonObject
            Link(
                owner = obj["owner"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                password = obj["password"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                hash = obj["hash"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                day = obj["day"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
            )
        }.getOrNull()
    }

    private fun write(kind: String, link: Link): Boolean = runCatching {
        webStoreSet(key(kind), buildString {
            append("{\"owner\":\""); append(escape(link.owner))
            append("\",\"password\":\""); append(escape(link.password))
            append("\",\"hash\":\""); append(escape(link.hash))
            append("\",\"day\":\""); append(link.day.toString()); append("\"}")
        })
    }.getOrDefault(false)

    private fun escape(value: String): String = buildString {
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private suspend fun clientId(): String = config.clientId()

    private suspend fun sha(text: String): String = js1("oyoDriveHash", text)

    private suspend fun upload(book: DriveBook, link: Link) {
        if (link.password.length < 12) { status[book.kind] = "أكمل حماية النسخ أولًا."; return }
        if (!book.canUpload()) { status[book.kind] = "مرتبط بجوجل. سيبدأ النسخ عند توفر بيانات."; return }
        val source = book.snapshot()
        val hash = sha(source)
        val today = driveDayKey(Clock.System.now().toEpochMilliseconds())
        if (hash.isNotEmpty() && hash == link.hash) {
            if (link.day != today && read(book.kind) == link) write(book.kind, link.copy(day = today))
            status[book.kind] = "النسخة الاحتياطية محدثة."; return
        }
        val sealed = book.seal(source, link.password)
        if (sealed.isNullOrEmpty() || sealed == source) { status[book.kind] = "تعذر تشفير النسخة."; return }
        val ok = js3("oyoDriveUpload", clientId(), book.kind, sealed)
        if (ok != "1") { status[book.kind] = "تعذر رفع النسخة إلى Google Drive."; return }
        if (read(book.kind) == link && hash.isNotEmpty()) write(book.kind, link.copy(hash = hash, day = today))
        status[book.kind] = "تم حفظ نسخة مشفرة في Google Drive."
    }

    @Composable override fun Controls(book: DriveBook, restoreOnly: Boolean) {
        val scope = rememberCoroutineScope()
        var password by remember(book.kind) { mutableStateOf("") }
        var repeated by remember(book.kind) { mutableStateOf("") }
        var busy by remember(book.kind) { mutableStateOf(false) }
        var dialog by remember(book.kind) { mutableStateOf("") }
        var confirmDisconnect by remember(book.kind) { mutableStateOf(false) }
        var revision by remember(book.kind) { mutableStateOf(0) }
        val saved = remember(book.kind, revision) { read(book.kind) }
        val isLinked = linked[book.kind] ?: (saved != null)
        val isSecured = secured[book.kind] ?: ((saved?.password?.length ?: 0) >= 12)
        val actions = DriveBackupActions(book.canManage(), isLinked, isSecured, book.canUpload(),
            book.canRestore(), busy, restoreOnly, false)

        fun failure(message: String = "تعذر الاتصال بجوجل. تحقق من الإنترنت ثم حاول مجددًا.") {
            busy = false; status[book.kind] = message
        }

        fun authorize(mode: String, onToken: suspend () -> Unit) {
            scope.launch {
                try {
                    val id = clientId()
                    if (id.isBlank()) { failure(driveAuthorizeFailure("2")); return@launch }
                    val status = js2("oyoDriveAuthorize", id, mode)
                    if (status != "1") { failure(driveAuthorizeFailure(status)); return@launch }
                    work.withLock {
                        check(book.canManage())
                        onToken()
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { failure() }
                finally { busy = false; revision++ }
            }
        }

        fun begin(mode: String, onToken: suspend () -> Unit) {
            if (!book.canManage() || busy) return
            busy = true
            status[book.kind] = "بانتظار موافقة Google..."
            authorize("ui", onToken)
        }

        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (restoreOnly) "استعادة من Google Drive" else "حساب Google Drive",
                    style = MaterialTheme.typography.titleLarge)
                Text(when {
                    isLinked && isSecured -> "Google مرتبط • النسخ تلقائي أثناء تشغيل أويو"
                    isLinked -> "Google مرتبط • حماية النسخ غير مكتملة"
                    else -> "اربط حسابك لحفظ بياناتك واستعادتها."
                }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!book.canManage()) Text("هذا الحساب لا يملك صلاحية إدارة النسخ.")
                else {
                    if (!isLinked && !restoreOnly) {
                        Button(onClick = {
                            begin("link") {
                                val owner = js1("oyoDriveOwner", clientId())
                                if (owner.isBlank()) { status[book.kind] = "تعذر قراءة حساب Google."; return@begin }
                                val existing = read(book.kind)
                                if (existing != null && existing.owner != owner) {
                                    status[book.kind] = "اختر حساب Google المرتبط سابقًا بهذا الدفتر."; return@begin
                                }
                                if (existing == null) write(book.kind, Link(owner))
                                linked[book.kind] = true
                                secured[book.kind] = (existing?.password?.length ?: 0) >= 12
                                status[book.kind] = "تم ربط Google. أكمل حماية النسخ لحفظ بياناتك."
                            }
                        }, modifier = Modifier.fillMaxWidth(), enabled = actions.canLink) { Text("ربط حساب Google") }
                    }
                    if (!restoreOnly && isLinked && !isSecured) {
                        Button(onClick = { password = ""; repeated = ""; dialog = "protect" },
                            modifier = Modifier.fillMaxWidth(), enabled = actions.canProtect) { Text("حماية النسخ الاحتياطية") }
                        Text("اضبط كلمة استرداد مرة واحدة. لا تُطلب عند كل نسخة.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!restoreOnly && isLinked && isSecured) {
                        Button(onClick = {
                            begin("backup") {
                                val link = read(book.kind)
                                if (link == null) { status[book.kind] = "أعد ربط Google من هذا الجهاز."; return@begin }
                                upload(book, link)
                            }
                        }, modifier = Modifier.fillMaxWidth(), enabled = actions.canBackup) { Text("نسخ الآن") }
                        if (!book.canUpload()) Text("سيبدأ النسخ عند توفر بيانات.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (book.canRestore()) {
                        OutlinedButton(onClick = { password = ""; repeated = ""; dialog = "restore" },
                            modifier = Modifier.fillMaxWidth(), enabled = actions.canRestore) { Text("استعادة نسخة من Google Drive") }
                    } else if (!restoreOnly) {
                        Text("الاستعادة متاحة لدفتر فارغ، لحماية بياناتك الحالية.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!restoreOnly && isLinked) TextButton(onClick = { confirmDisconnect = true }, enabled = !busy) {
                        Text("إلغاء الربط على هذا الجهاز")
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                status[book.kind]?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }

        if (dialog.isNotEmpty()) {
            val restoreMode = dialog == "restore"
            AlertDialog(onDismissRequest = { if (!busy) { dialog = ""; password = ""; repeated = "" } },
                title = { Text(if (restoreMode) "استعادة النسخة" else "حماية النسخة") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (restoreMode) "أدخل كلمة استرداد النسخة السابقة. لن يُستبدل دفتر غير فارغ."
                            else "اختر كلمة استرداد من 12 حرفًا على الأقل، واحفظها خارج الجهاز لاستعادة بياناتك عند تغييره.")
                        OutlinedTextField(password, { password = it.take(128) }, label = { Text("كلمة الاسترداد") },
                            modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                            visualTransformation = PasswordVisualTransformation())
                        if (!restoreMode) OutlinedTextField(repeated, { repeated = it.take(128) },
                            label = { Text("تأكيد كلمة الاسترداد") }, modifier = Modifier.fillMaxWidth(),
                            enabled = !busy, singleLine = true, visualTransformation = PasswordVisualTransformation())
                        if (password.length < 12) Text("12 حرفًا على الأقل", style = MaterialTheme.typography.bodySmall)
                        else if (!restoreMode && password != repeated) Text("يجب أن تتطابق الكلمتان.")
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        status[book.kind]?.let { if (restoreMode) Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                },
                confirmButton = {
                    TextButton(enabled = !busy && book.canManage() && password.length >= 12 &&
                        (if (restoreMode) book.canRestore() else password == repeated), onClick = {
                        if (restoreMode) {
                            begin("restore") {
                                val encrypted = js2("oyoDriveLatest", clientId(), book.kind)
                                if (encrypted.isBlank()) { status[book.kind] = "لا توجد نسخة لهذا الدفتر في حساب Google."; return@begin }
                                if (!book.canRestore() || !book.restore(encrypted, password)) {
                                    status[book.kind] = "رفض الاستعادة: تحقق من كلمة الاسترداد والدفتر الفارغ."; return@begin
                                }
                                val existing = read(book.kind)
                                write(book.kind, Link(existing?.owner.orEmpty(), password))
                                linked[book.kind] = true; secured[book.kind] = true
                                password = ""; repeated = ""; dialog = ""
                                status[book.kind] = "تمت الاستعادة."
                            }
                        } else {
                            busy = true
                            scope.launch {
                                try {
                                    work.withLock {
                                        check(book.canManage())
                                        val existing = read(book.kind)
                                        if (existing == null || existing.password.isNotEmpty()) {
                                            failure("تعذر حفظ إعداد الحماية. حاول مجددًا."); return@withLock
                                        }
                                        write(book.kind, existing.copy(password = password))
                                        secured[book.kind] = true
                                        status[book.kind] = "تمت حماية النسخ. اضغط نسخ الآن أو انتظر النسخ التلقائي."
                                        password = ""; repeated = ""; dialog = ""
                                    }
                                } catch (e: CancellationException) { throw e }
                                catch (_: Exception) { failure("تعذر حفظ إعداد الحماية. حاول مجددًا.") }
                                finally { busy = false; revision++ }
                            }
                        }
                    }) { Text(if (restoreMode) "استعادة من Google" else "حفظ الحماية") }
                },
                dismissButton = { TextButton(onClick = { dialog = ""; password = ""; repeated = "" }, enabled = !busy) { Text("إلغاء") } })
        }
        if (confirmDisconnect) AlertDialog(onDismissRequest = { confirmDisconnect = false },
            title = { Text("إلغاء الربط؟") },
            text = { Text("ستتوقف النسخ على هذا الجهاز. لن تُحذف بياناتك أو النسخ الموجودة في Google Drive.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDisconnect = false
                    if (book.canManage() && webStoreRemove(key(book.kind))) {
                        linked[book.kind] = false; secured[book.kind] = false
                        status[book.kind] = "تم إلغاء الربط على هذا الجهاز."
                        revision++
                    }
                }) { Text("إلغاء الربط") }
            },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("رجوع") } })
    }

    @Composable override fun Auto(book: DriveBook) {
        LaunchedEffect(book) {
            while (isActive) {
                val link = read(book.kind)
                if (link == null || link.password.length < 12 || !book.canUpload() || !book.canManage()) {
                    delay(60_000); continue
                }
                // Upload as soon as the data changes (and at least once a day), silently.
                val changed = runCatching { sha(book.snapshot()) }.getOrNull().orEmpty().let { it.isNotEmpty() && it != link.hash }
                if (changed || link.day != driveDayKey(Clock.System.now().toEpochMilliseconds())) {
                    try {
                        work.withLock { upload(book, link) }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status[book.kind] = "تعذّر النسخ مؤقتًا. ستتم إعادة المحاولة." }
                }
                delay(60_000)
            }
        }
    }
}

/** Registers this browser for real Web Push (VAPID) using the server public key. */
private suspend fun registerWebPush(call: suspend (String) -> String): Boolean {
    val installation = jsPushInstallation()
    if (installation.isBlank()) return false
    val key = runCatching {
        val res = api(call, req("pushKey")) as JsonObject
        res["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
    }.getOrNull().orEmpty()
    if (key.isBlank()) return false
    val registration = suspendCancellableCoroutine { cont ->
        jsWebPushSubscribe(key) { value -> if (cont.isActive) cont.resume(value) }
    }
    if (registration.isBlank()) return false
    runCatching {
        api(call, req("pushRegister") {
            put("registration", registration)
            put("installation", installation)
        })
    }
    return true
}
