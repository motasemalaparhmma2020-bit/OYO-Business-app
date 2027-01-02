package com.oyoplast.myoyobusinessapp.ui

import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
private fun origin(): String? {
    val context = LocalContext.current
    val info = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
    val url = info.metaData?.getString("oyo.connect.origin") ?: return null
    if (!Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(url)) return null
    return url
}

@Composable
internal actual fun connectLauncher(): (() -> Unit)? {
    val context = LocalContext.current
    val url = origin() ?: return null
    return { context.startActivity(Intent().setClassName(context.packageName, context.packageName + ".ConnectActivity")) }
}

@Composable
internal actual fun postingReader(): suspend (String) -> String {
    val base = origin()
    val app = LocalContext.current.applicationContext
    return { code ->
        withContext(Dispatchers.IO) {
            if(code.startsWith("device|"))return@withContext runCatching { deviceSecret(app,code) }.getOrDefault("error")
            requireNotNull(base)
            if (code.startsWith("api|")) return@withContext connectJson(base, code.substringAfter("|"))
            val feed = code.startsWith("book-feed|")
            val sync = code.contains('|')
            val target = if (feed) "book-feed" else if (sync) "sync" else "redeem"
            val c = URL("$base/connect/$target").openConnection() as HttpsURLConnection
            try {
                c.instanceFollowRedirects = false
                c.requestMethod = "POST"
                c.doOutput = true
                c.useCaches = false
                c.connectTimeout = 8000
                c.readTimeout = 12000
                c.setRequestProperty("Content-Type", "text/plain")
                if (feed) {
                    val cookie = android.webkit.CookieManager.getInstance().getCookie("$base/connect/") ?: return@withContext "expired"
                    c.setRequestProperty("Origin",base)
                    c.setRequestProperty("Cookie",cookie)
                }
                c.outputStream.use { it.write((if(feed) code.substringAfter('|') else code).encodeToByteArray()) }
                if (sync && c.responseCode == 401) return@withContext "expired"
                require(c.responseCode == 200 && c.contentType?.startsWith("text/plain") == true)
                c.inputStream.bufferedReader().use { input ->
                    val data = StringBuilder()
                    val buffer = CharArray(1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        require(data.length + n <= (if(sync) 17000000 else 40000))
                        data.append(buffer, 0, n)
                    }
                    data.toString()
                }
            } finally { c.disconnect() }
        }
    }
}

@Synchronized
internal fun deviceSecret(context: android.content.Context, code: String): String {
    val p=code.split('|',limit=4)
    val slot=p[2]
    require(slot in listOf("owner","personal","business"))
    val prefs=context.getSharedPreferences("oyo.links",android.content.Context.MODE_PRIVATE)
    val stored=prefs.getString(slot,null)
    if(p[1]=="forget" && slot!="owner")return if(prefs.edit().remove(slot).commit())"ok" else "error"
    if(p[1]=="read" && stored==null)return "none"
    val ks=java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val alias="oyo.links.v1"
    val key=ks.getKey(alias,null) as? javax.crypto.SecretKey ?: run {
        require(stored==null)
        val spec=android.security.keystore.KeyGenParameterSpec.Builder(alias,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build()
        javax.crypto.KeyGenerator.getInstance("AES","AndroidKeyStore").run { init(spec);generateKey() }
    }
    val c=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
    if(p[1]=="read"){
        val b=android.util.Base64.decode(stored!!,android.util.Base64.NO_WRAP)
        c.init(javax.crypto.Cipher.DECRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,b.copyOfRange(0,12)))
        c.updateAAD(slot.encodeToByteArray())
        return c.doFinal(b.copyOfRange(12,b.size)).decodeToString()
    }
    require(p[1]=="save" && (slot!="owner"||stored==null))
    c.init(javax.crypto.Cipher.ENCRYPT_MODE,key)
    c.updateAAD(slot.encodeToByteArray())
    val encoded=android.util.Base64.encodeToString(c.iv+c.doFinal(p[3].encodeToByteArray()),android.util.Base64.NO_WRAP)
    return if(prefs.edit().putString(slot,encoded).commit())"ok" else "error"
}

/** Same authenticated HTTPS session as the existing service. Never expose cookies to Compose. */
internal fun connectJson(base: String, body: String): String {
    require(body.length <= 8_200_000)
    val cookies = android.webkit.CookieManager.getInstance()
    val endpoint = "$base/connect/api"
    val conn = URL(endpoint).openConnection() as HttpsURLConnection
    try {
        conn.instanceFollowRedirects = false
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.useCaches = false
        conn.connectTimeout = 10000
        conn.readTimeout = 20000
        conn.setRequestProperty("Origin", base)
        conn.setRequestProperty("Content-Type", "application/json")
        cookies.getCookie(endpoint)?.let { conn.setRequestProperty("Cookie", it) }
        conn.outputStream.use { it.write(body.encodeToByteArray()) }
        val status = conn.responseCode
        if (status in 200..299) {
            conn.headerFields.entries.filter { it.key?.equals("Set-Cookie", true) == true }
                .flatMap { it.value }.forEach { cookies.setCookie(endpoint, it) }
            cookies.flush()
        }
        val input = if (status in 200..299) conn.inputStream else conn.errorStream
        val result = input?.bufferedReader()?.use { reader ->
            val out = StringBuilder()
            val buffer = CharArray(4096)
            while (true) {
                val n = reader.read(buffer)
                if (n < 0) break
                require(out.length + n <= 8_200_000)
                out.append(buffer, 0, n)
            }
            out.toString()
        }.orEmpty()
        return "$status\n$result"
    } finally { conn.disconnect() }
}
