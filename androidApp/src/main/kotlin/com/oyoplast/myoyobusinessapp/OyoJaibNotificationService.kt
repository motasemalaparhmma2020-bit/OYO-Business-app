package com.oyoplast.myoyobusinessapp

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.oyoplast.myoyobusinessapp.ui.LocalOyoJaibCapture

/** No raw notification is retained, logged or sent. The OS grants broad notification access,
 * but this listener processes only the configured official Jaib package and transaction candidates.
 */
internal object JaibCapture {
    const val PACKAGE = "com.ahd.jaib"
    private var candidates = ""
    private var at = 0L
    @Synchronized fun clear() { candidates="";at=0L }
    @Synchronized fun update(text:String) {
        val normalized=text.map{it.digitToIntOrNull()?.digitToChar()?:it}.joinToString("").replace('٬',',')
        if(listOf("رمز التحقق","رمز الدخول","كلمة المرور","كلمة مرور","otp","verification","login","password").any{normalized.contains(it,ignoreCase=true)})return
        if(listOf("تحويل","حوالة","إيصال","ايصال","إيداع","ايداع","قبض","صرف","استلم","مبلغ").none{normalized.contains(it)})return
        val refs=Regex("(?<![0-9])[0-9]{11,24}(?![0-9])").findAll(normalized).map{it.value}.distinct().take(5).toList()
        val phones=Regex("(?<![0-9])(?:\\+?967)?7[0-9]{8}(?![0-9])").findAll(normalized).map{it.value}.distinct().take(5).toList()
        val amounts=Regex("(?:مبلغ|المبلغ)\\s*[:：]?\\s*([0-9][0-9,]{0,15})").findAll(normalized).map{"مبلغ "+it.groupValues[1]}.distinct().take(5).toList()
        if(refs.isEmpty()&&phones.isEmpty()&&amounts.isEmpty())return
        candidates=(refs+phones+amounts).joinToString("\n")
        at=android.os.SystemClock.elapsedRealtime()
    }
    @Synchronized fun peek():String {
        val fresh=at>0 && android.os.SystemClock.elapsedRealtime()-at<=15*60*1000
        return if(fresh)candidates else ""
    }
    @Synchronized fun consume():String {
        val result=peek()
        clear()
        return result
    }
}
class OyoJaibNotificationService:NotificationListenerService(){
    override fun onNotificationPosted(sbn:StatusBarNotification){
        if(sbn.packageName!=JaibCapture.PACKAGE || !getSharedPreferences("oyo-jaib-consent",Context.MODE_PRIVATE).getBoolean("enabled",false))return
        val extras=sbn.notification.extras ?: return
        val data=listOf(Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT)
            .mapNotNull{extras.getCharSequence(it)?.toString()}.distinct().joinToString("\n").take(4000)
        JaibCapture.update(data)
        if(JaibCapture.peek().isNotBlank()){
            val manager=getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if(android.os.Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(android.app.NotificationChannel(
                "oyo_jaib_inbox","إشعارات جيب داخل أويو",android.app.NotificationManager.IMPORTANCE_HIGH))
            val open=android.app.PendingIntent.getActivity(this,9410,
                packageManager.getLaunchIntentForPackage(packageName)?.putExtra("oyo.inbox",true),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val notification=androidx.core.app.NotificationCompat.Builder(this,"oyo_jaib_inbox")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("أويو • رسالة من جيب")
                .setContentText("وصلت بيانات معاملة؛ افتح جرس الإشعارات للمراجعة.")
                .setAutoCancel(true).setContentIntent(open).build()
            manager.notify(9410,notification)
        }
    }
    override fun onListenerDisconnected(){JaibCapture.clear();super.onListenerDisconnected()}
}
@Composable
internal fun OyoJaibCaptureProvider(content:@Composable ()->Unit){
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("oyo-jaib-consent",Context.MODE_PRIVATE)}
    CompositionLocalProvider(LocalOyoJaibCapture provides { command->
        when(command){
            "status" -> if(prefs.getBoolean("enabled",false)) "enabled" else "disabled"
            "enable" -> {prefs.edit().putBoolean("enabled",true).apply();context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));"enabled"}
            "disable" -> {prefs.edit().putBoolean("enabled",false).apply();JaibCapture.clear();"disabled"}
            "peek" -> if(prefs.getBoolean("enabled",false))JaibCapture.peek() else ""
            "read" -> if(prefs.getBoolean("enabled",false))JaibCapture.consume() else ""
            else -> ""
        }
    }){content()}
}
