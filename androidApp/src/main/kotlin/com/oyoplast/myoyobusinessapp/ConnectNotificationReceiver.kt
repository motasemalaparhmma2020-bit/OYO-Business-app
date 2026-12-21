package com.oyoplast.myoyobusinessapp

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Best-effort prototype polling while Connect is closed. No SMS or external push provider. */
class ConnectNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("origin", null)
            if (saved != null) schedule(context, saved)
        }
        val origin = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("origin", null)?.trimEnd('/')
        val cookie = origin?.let { CookieManager.getInstance().getCookie(it + "/connect/") }
        val pending = goAsync()
        Thread { try { if (origin != null && cookie != null) check(context, origin, cookie) } finally { pending.finish() } }.start()
    }

    private fun post(origin: String, cookie: String, body: JSONObject): Any {
        val connection = URL(origin.trimEnd('/') + "/connect/api").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"; connection.connectTimeout = 12000; connection.readTimeout = 12000
        connection.doOutput = true
        connection.setRequestProperty("Origin", origin.trimEnd('/'))
        connection.setRequestProperty("Cookie", cookie)
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        if (connection.responseCode !in 200..299) error("connect")
        val text = connection.inputStream.bufferedReader().use { it.readText() }
        return if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text)
    }

    private fun check(context: Context, origin: String, cookie: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val me = post(origin, cookie, JSONObject().put("op", "me")) as JSONObject
        val uid = me.getString("id")
        val rows = post(origin, cookie, JSONObject().put("op", "list").put("uid", uid).put("scope","all")) as JSONArray
        val incoming = linkedSetOf<String>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            if (row.getString("peer") == uid && row.getString("status") == "pending") incoming += row.getString("id")
        }
        val seen = prefs.getStringSet("pending", emptySet()).orEmpty()
        val fresh = incoming - seen
        prefs.edit().putStringSet("pending", incoming).apply()
        if (fresh.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, "إشعارات أويو", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).putExtra("oyo.inbox",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle("مستند مالي وارد")
            .setContentText(if (fresh.size == 1) "لديك مستند جديد للمراجعة" else "لديك ${fresh.size} مستندات جديدة للمراجعة")
            .setAutoCancel(true).setContentIntent(open).setPriority(NotificationCompat.PRIORITY_HIGH).build()
        NotificationManagerCompat.from(context).notify(9408, notification)
    }

    companion object {
        private const val PREFS = "oyo-connect-notifications"
        private const val CHANNEL = "oyo-connect"
        fun schedule(context: Context, origin: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("origin", origin.trimEnd('/')).apply()
            val intent = Intent(context, ConnectNotificationReceiver::class.java)
            val alarm = PendingIntent.getBroadcast(context, 9408, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            manager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 60_000L, 15 * 60_000L, alarm)
        }
    }
}
