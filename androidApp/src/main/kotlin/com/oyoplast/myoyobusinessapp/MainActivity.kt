package com.oyoplast.myoyobusinessapp

import android.os.Bundle
import android.content.Intent
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import androidx.compose.runtime.mutableStateOf
import com.oyoplast.myoyobusinessapp.ui.LocalOyoSessionReady
import com.oyoplast.myoyobusinessapp.ui.LocalOyoInboxRequest
import com.oyoplast.myoyobusinessapp.ui.LocalOyoDocsRequest
import com.oyoplast.myoyobusinessapp.data.SqliteBusinessStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.oyoplast.myoyobusinessapp.ui.LocalGoogleDriveBackup
import androidx.compose.ui.tooling.preview.Preview

class MainActivity : ComponentActivity() {
    private val inboxRequest = mutableStateOf(0)
    private val docsRequest = mutableStateOf(0)
    private var pushStarted = false
    private var lastPushAttempt = -60_000L

    private fun enableOyoNotifications() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastPushAttempt < 60_000L) return
        lastPushAttempt = now
        val origin = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            .metaData?.getString("oyo.connect.origin").orEmpty()
        if (!Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(origin)) return
        if (!pushStarted) {
            pushStarted = true
            ConnectNotificationReceiver.schedule(this, origin)
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                // Request once after an eligible session; respect refusal across Activity restarts.
                // A user can grant the permission manually in Android's app settings.
                val permissions = getSharedPreferences("oyo-notification-permission", MODE_PRIVATE)
                if (!permissions.getBoolean("asked", false)) {
                    permissions.edit().putBoolean("asked", true).apply()
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 411)
                }
            }
        }
        OyoConnectMessagingService.enable(this)
    }

    // OYO-SYNC-04: a document notification opens the incoming documents box; any other
    // OYO notification keeps the existing alerts path.
    private fun consumeInboxIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("oyo.docs", false) == true) docsRequest.value++
        else if (intent?.getBooleanExtra("oyo.inbox", false) == true) inboxRequest.value++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeInboxIntent(intent)
    }
    private val googleDrive by lazy { AndroidGoogleDriveBackup(this) }
    private val businessStore by lazy { SqliteBusinessStore(applicationContext) }
    private val personalStore by lazy { SqliteBusinessStore(applicationContext, personal = true) }
    private val stores = mutableMapOf<String, SqliteBusinessStore>()
    private val books = com.oyoplast.myoyobusinessapp.data.DeviceBooks { key ->
        stores.getOrPut(key) { SqliteBusinessStore(applicationContext, privateKey = key) }
    }

    override fun onDestroy() {
        super.onDestroy()
        stores.values.forEach { it.close() }
        OyoSnapshotJobService.activityClosed()
        OyoOutboxJobService.activityClosed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        OyoSnapshotJobService.activityOpened()
        OyoOutboxJobService.activityOpened()
        runCatching { OyoSnapshotJobService.schedule(this) }
        runCatching { OyoOutboxJobService.schedule(this) }

        consumeInboxIntent(intent)
        setContent {
            CompositionLocalProvider(LocalGoogleDriveBackup provides googleDrive,
                LocalOyoSessionReady provides { enableOyoNotifications() },
                LocalOyoInboxRequest provides inboxRequest.value,
                LocalOyoDocsRequest provides docsRequest.value) {
                OyoGoogleIdentityProvider { OyoJaibCaptureProvider { OyoProofProvider { App(businessStore, personalStore, books = books) } } }
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
