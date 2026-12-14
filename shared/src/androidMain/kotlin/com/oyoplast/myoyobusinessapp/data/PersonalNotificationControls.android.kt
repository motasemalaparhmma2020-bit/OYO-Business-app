package com.oyoplast.myoyobusinessapp.data

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

private const val CHANNEL="oyo_personal_reminders"
private const val PREFS="oyo_personal_reminder_preferences"
private const val ENABLED="device_notifications"
private fun prefs(context:Context)=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
private fun reminderIntent(context:Context)=PendingIntent.getBroadcast(context,4211,
    Intent(context,PersonalReminderReceiver::class.java).setAction("com.oyoplast.PERSONAL_REMINDER"),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
private fun schedule(context:Context,enabled:Boolean) {
    val alarm=context.getSystemService(AlarmManager::class.java)
    val pending=reminderIntent(context)
    if(enabled) alarm.setInexactRepeating(AlarmManager.RTC,System.currentTimeMillis()+60_000L,
        AlarmManager.INTERVAL_DAY,pending)
    else alarm.cancel(pending)
}
private fun permitted(context:Context):Boolean =
    (Build.VERSION.SDK_INT<33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

/** Inexact daily device reminder. No names, balances or amounts in lock-screen text. */
class PersonalReminderReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val app=context.applicationContext
        if(!prefs(app).getBoolean(ENABLED,false))return
        if(intent.action==Intent.ACTION_BOOT_COMPLETED){schedule(app,true);return}
        if(!permitted(app))return
        val result=goAsync()
        Thread {
            try {
                val count=SqliteBusinessStore(app,personal=true).use { store -> PersonalRepository(store).alerts().size }
                if(count<=0)return@Thread
                val manager=app.getSystemService(NotificationManager::class.java)
                if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel(CHANNEL,"تذكيرات أويو الشخصية",NotificationManager.IMPORTANCE_DEFAULT))
                val launch=app.packageManager.getLaunchIntentForPackage(app.packageName)
                val pending=launch?.let { PendingIntent.getActivity(app,4212,it,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
                val builder=if(Build.VERSION.SDK_INT>=26)Notification.Builder(app,CHANNEL)else Notification.Builder(app)
                builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("أويو للأفراد")
                    .setContentText("لديك تنبيهات مالية. افتح أويو للاطلاع عليها.").setAutoCancel(true)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                if(pending!=null)builder.setContentIntent(pending)
                manager.notify(4213,builder.build())
            }catch(_:Exception){ /* Do not expose data or destroy unreadable snapshots. */ }
            finally { result.finish() }
        }.start()
    }
}
@Composable actual fun PersonalNotificationControls() {
    val context=LocalContext.current
    var enabled by remember { mutableStateOf(prefs(context).getBoolean(ENABLED,false)) }
    var message by remember { mutableStateOf("") }
    fun setEnabled(value:Boolean) {
        try {
            schedule(context,value)
            prefs(context).edit().putBoolean(ENABLED,value).apply()
            enabled=value
            message=if(value)"تمت جدولة تذكير يومي غير دقيق." else "أوقفت تذكيرات الجهاز."
        }catch(_:Exception){message="تعذر جدولة التذكير."}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted&&permitted(context))setEnabled(true)else message="لم يسمح الجهاز بالإشعارات."
    }
    Text("تذكيرات الجهاز للأقساط والميزانية (قد يؤخرها Android)")
    OutlinedButton(onClick={
        if(enabled)setEnabled(false)
        else if(permitted(context))setEnabled(true)
        else if(Build.VERSION.SDK_INT>=33)permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else message="فعّل إشعارات أويو من إعدادات الجهاز."
    }){Text(if(enabled)"إيقاف تذكيرات الجهاز" else "تفعيل تذكيرات الجهاز")}
    if(message.isNotBlank())Text(message)
}
