package com.oyoplast.myoyobusinessapp

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.print.PrintManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

/** Hosts only the configured HTTPS Connect service; the local Compose app stays independent. */
class ConnectActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var origin: Uri
    private var chooser: ValueCallback<Array<Uri>>? = null
    private fun trusted(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host == origin.host &&
            (if (uri.port == -1) 443 else uri.port) == (if (origin.port == -1) 443 else origin.port) &&
            uri.userInfo == null && (uri.path == "/connect/" || uri.path?.startsWith("/connect/") == true)

    private inner class OyoBridge {
        @JavascriptInterface fun enableNotifications() = runOnUiThread {
            CookieManager.getInstance().flush()
            OyoConnectMessagingService.enable(this@ConnectActivity)
        }
        private fun safe(text: String) = text.take(12000)
        @JavascriptInterface fun share(text: String, title: String) = runOnUiThread {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, safe(title)); putExtra(Intent.EXTRA_TEXT, safe(text))
            }
            startActivity(Intent.createChooser(intent, "مشاركة مستند أويو"))
        }
        @JavascriptInterface fun whatsapp(text: String, title: String) = runOnUiThread {
            val uri = Uri.parse("https://wa.me/?text=" + Uri.encode(safe(text)))
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                .onFailure { Toast.makeText(this@ConnectActivity, "تعذر فتح واتساب", Toast.LENGTH_LONG).show() }
        }
        @JavascriptInterface fun sms(text: String, title: String) = runOnUiThread {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", safe(text))
            runCatching { startActivity(intent) }
                .onFailure { Toast.makeText(this@ConnectActivity, "لا يوجد تطبيق رسائل متاح", Toast.LENGTH_LONG).show() }
        }
        @JavascriptInterface fun whatsappTo(phone: String, text: String) = runOnUiThread {
            if (!Regex("[+]9677[0-9]{8}").matches(phone)) return@runOnUiThread
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + phone.drop(1) + "?text=" + Uri.encode(safe(text))))) }
                .onFailure { Toast.makeText(this@ConnectActivity, "تعذر فتح واتساب", Toast.LENGTH_LONG).show() }
        }
        @JavascriptInterface fun smsTo(phone: String, text: String) = runOnUiThread {
            if (!Regex("[+]9677[0-9]{8}").matches(phone)) return@runOnUiThread
            runCatching { startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + phone)).putExtra("sms_body",safe(text))) }
                .onFailure { Toast.makeText(this@ConnectActivity, "لا يوجد تطبيق رسائل متاح", Toast.LENGTH_LONG).show() }
        }
        @JavascriptInterface fun printPage(text: String, title: String) = runOnUiThread {
            val manager = getSystemService(PRINT_SERVICE) as PrintManager
            manager.print(safe(title).ifBlank { "OYO-Document" }, web.createPrintDocumentAdapter(safe(title)), null)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            .metaData?.getString("oyo.connect.origin").orEmpty()
        if (!Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(url)) { finish(); return }
        origin = Uri.parse(url)
        if (origin.host.isNullOrBlank()) { finish(); return }
        ConnectNotificationReceiver.schedule(this, url)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 411)
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
        web.addJavascriptInterface(OyoBridge(), "OyoAndroid")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == origin.scheme && uri.host == origin.host && uri.port == origin.port && uri.path == "/") {
                    finish(); return true
                }
                return !trusted(uri)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                chooser?.onReceiveValue(null); chooser = callback
                return try {
                    startActivityForResult(params.createIntent(), 410)
                    true
                } catch (_: Exception) {
                    chooser?.onReceiveValue(null); chooser = null; true
                }
            }
        }
        // Blob downloads are not portable in Android WebView. Open the official service in
        // the user's browser for export, with a separate login if required.
        fun browser() {
            val target = Uri.parse(web.url ?: "$url/connect/")
            if (!trusted(target)) return
            try { startActivity(Intent(Intent.ACTION_VIEW, target)) }
            catch (_: Exception) { Toast.makeText(this, "لا يوجد متصفح متاح", Toast.LENGTH_LONG).show() }
        }
        web.setDownloadListener { _, _, _, _, _ ->
            Toast.makeText(this, "افتح الخدمة في المتصفح لتصدير الملف", Toast.LENGTH_LONG).show()
            browser()
        }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(Button(this).apply { text = "عودة إلى أويو"; setOnClickListener { finish() } })
        bar.addView(Button(this).apply { text = "فتح في المتصفح"; setOnClickListener { browser() } })
        root.addView(bar)
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        web.loadUrl("$url/connect/")
    }

    @Deprecated("Platform result API for WebView file selection")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 410) {
            chooser?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            chooser = null
        }
    }
    @Deprecated("Platform back navigation")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
    override fun onDestroy() {
        chooser?.onReceiveValue(null); chooser = null
        if (::web.isInitialized) { web.stopLoading(); web.destroy() }
        super.onDestroy()
    }
    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }
}
