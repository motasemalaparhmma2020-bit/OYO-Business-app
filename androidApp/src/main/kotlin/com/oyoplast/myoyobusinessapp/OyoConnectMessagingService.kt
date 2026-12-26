package com.oyoplast.myoyobusinessapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Private token registration for the current authenticated Connect session, not public topics. */
class OyoConnectMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { register(applicationContext, token) }
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != "oyo_connect_refresh") return
        val origin = origin(applicationContext) ?: return
        if (CookieManager.getInstance().getCookie(origin + "/connect/").isNullOrBlank()) return
        val testId=message.data["testId"]?.takeIf{Regex("[a-f0-9-]{36}").matches(it)}
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL,"إشعارات أويو",NotificationManager.IMPORTANCE_HIGH))
        val permission=Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
        val enabled=permission && androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT<26 || manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE)
        val displayed=if(enabled)runCatching{
            // OYO-SYNC-04: `kind=doc` (sent/decision) opens the incoming documents box directly;
            // other events keep the general alerts path. No amounts or numbers travel in the payload.
            val document = testId == null && message.data["kind"] == "doc"
            val open = Intent(this, MainActivity::class.java)
                .putExtra(if (document) "oyo.docs" else "oyo.inbox", true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val launch = PendingIntent.getActivity(this, 9408, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val title = when { testId != null -> "أويو • اختبار الإشعارات"; document -> "أويو • مستند مالي جديد"; else -> "أويو • تحديث مالي" }
            val text = when {
                testId != null -> "وصل إشعار الاختبار إلى هذا الجهاز."
                document -> "لديك مستند وارد بانتظار مراجعتك؛ اضغط للفتح."
                else -> "لديك تحديث مالي؛ افتح أويو للمراجعة."
            }
            manager.notify(if(testId==null)9408 else 9409, NotificationCompat.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(title)
                .setContentText(text)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(launch).build())
            true
        }.getOrDefault(false) else false
        if(testId!=null){
            val cookie=CookieManager.getInstance().getCookie(origin+"/connect/") ?: return
            Thread{runCatching{
                val uid=post(origin,cookie,JSONObject().put("op","me")).getString("id")
                post(origin,cookie,JSONObject().put("op","pushTestAck").put("uid",uid).put("id",testId).put("displayed",displayed))
            }}.start()
        }
    }
    companion object {
        private const val CHANNEL="oyo-connect"
        private fun post(origin:String,cookie:String,body:JSONObject):JSONObject {
                        val connection=URL("$origin/connect/api").openConnection() as HttpURLConnection
                        try {
                            connection.instanceFollowRedirects=false;connection.requestMethod="POST";connection.connectTimeout=10000;connection.readTimeout=10000;connection.doOutput=true
                            connection.setRequestProperty("Origin",origin);connection.setRequestProperty("Cookie",cookie);connection.setRequestProperty("Content-Type","application/json")
                            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                            check(connection.responseCode==200)
                            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        } finally { connection.disconnect() }
                    }
        private fun origin(context:Context):String? {
            val meta=context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA).metaData
            return meta?.getString("oyo.connect.origin")?.takeIf { Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(it) }
        }
        private fun initialize(context:Context):Boolean = runCatching {
            if(FirebaseApp.getApps(context).isEmpty()) {
                val meta=context.packageManager.getApplicationInfo(context.packageName,PackageManager.GET_META_DATA).metaData
                val appId=meta?.getString("oyo.firebase.appId").orEmpty()
                val apiKey=meta?.getString("oyo.firebase.apiKey").orEmpty()
                val project=meta?.getString("oyo.firebase.projectId").orEmpty()
                val sender=meta?.getString("oyo.firebase.senderId").orEmpty().removePrefix("fcm:")
                if(listOf(appId,apiKey,project,sender).any { it.isBlank() || it=="disabled" }) return false
                FirebaseApp.initializeApp(context,FirebaseOptions.Builder().setApplicationId(appId).setApiKey(apiKey).setProjectId(project).setGcmSenderId(sender).build())
            }
            true
        }.getOrDefault(false)
        fun enable(context:Context) {
            if(!initialize(context))return
            runCatching { FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> register(context.applicationContext,token) } }
        }
        private fun register(context:Context, token:String) {
            val origin=origin(context)?:return
            val cookie=CookieManager.getInstance().getCookie(origin+"/connect/")?:return
            val prefs=context.getSharedPreferences("oyo-push-installation",Context.MODE_PRIVATE)
            val installation=prefs.getString("id",null)?:UUID.randomUUID().toString().also { prefs.edit().putString("id",it).apply() }
            Thread {
                runCatching {
                    val uid=post(origin,cookie,JSONObject().put("op","me")).getString("id")
                    post(origin,cookie,JSONObject().put("op","pushRegister").put("uid",uid).put("registration",token).put("installation",installation))
                }
            }.start()
        }
    }
}

