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
    @Synchronized fun take():String {
        val fresh=at>0 && android.os.SystemClock.elapsedRealtime()-at<=15*60*1000
        val result=if(fresh)candidates else ""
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
            "read" -> if(prefs.getBoolean("enabled",false))JaibCapture.take() else ""
            else -> ""
        }
    }){content()}
}
