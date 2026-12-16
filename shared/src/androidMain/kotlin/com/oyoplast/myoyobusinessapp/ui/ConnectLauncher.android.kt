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
    return { code ->
        withContext(Dispatchers.IO) {
            requireNotNull(base)
            val sync = code.contains('|')
            val target = if (sync) "sync" else "redeem"
            val c = URL("$base/connect/$target").openConnection() as HttpsURLConnection
            try {
                c.instanceFollowRedirects = false
                c.requestMethod = "POST"
                c.doOutput = true
                c.useCaches = false
                c.connectTimeout = 8000
                c.readTimeout = 12000
                c.setRequestProperty("Content-Type", "text/plain")
                c.outputStream.use { it.write(code.encodeToByteArray()) }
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
