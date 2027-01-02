# Android Manifest & Permissions for Firebase

**Location:** `androidApp/src/main/AndroidManifest.xml`

Add these permissions and configuration after Phase 4 integration:

---

## 📋 Required Permissions

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    
    <!-- Internet permissions -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    
    <!-- Firebase Cloud Messaging -->
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    
    <!-- Camera (for profile image capture) -->
    <uses-permission android:name="android.permission.CAMERA" />
    
    <!-- File access (for document uploads) -->
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />
    
    <!-- For Android 13+ (READ_MEDIA_IMAGES) -->
    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
    
    <application>
        <!-- Firebase messaging service -->
        <service
            android:name="com.google.firebase.messaging.FirebaseMessagingService"
            android:exported="false">
            <intent-filter>
                <action android:name="com.google.firebase.MESSAGING_EVENT" />
            </intent-filter>
        </service>
        
        <!-- Main activity -->
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        
    </application>
    
</manifest>
```

---

## 🔐 Requested Permissions (Runtime)

For Android 6.0+ (API 23+), request these at runtime:

```kotlin
// Camera
Manifest.permission.CAMERA

// File access  
Manifest.permission.READ_EXTERNAL_STORAGE
Manifest.permission.WRITE_EXTERNAL_STORAGE
Manifest.permission.READ_MEDIA_IMAGES

// Phone state (optional)
Manifest.permission.READ_PHONE_STATE
```

---

## 🛠️ Firebase Messaging Service Implementation

Create: `androidApp/src/main/kotlin/com/oyoplast/myoyobusinessapp/firebase/OyoMessagingService.kt`

```kotlin
package com.oyoplast.myoyobusinessapp.firebase

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class OyoMessagingService : FirebaseMessagingService() {
    
    companion object {
        private const val TAG = "OyoMessagingService"
        private const val CHANNEL_ID = "oyo_transactions"
        private const val CHANNEL_NAME = "معاملات أويو"
    }
    
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        // Handle FCM message
        val notificationData = remoteMessage.data
        val notification = remoteMessage.notification
        
        if (notification != null) {
            showNotification(
                notification.title ?: "أويو كانيكت",
                notification.body ?: "",
                notificationData
            )
        }
    }
    
    override fun onNewToken(token: String) {
        // Handle new FCM token
        // Save to Firebase or your backend
        sendRegistrationTokenToServer(token)
    }
    
    private fun showNotification(title: String, message: String, data: Map<String, String>) {
        createNotificationChannel()
        
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("transactionId", data["transactionId"])
        
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info) // Replace with your app icon
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance)
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun sendRegistrationTokenToServer(token: String) {
        // TODO: Send FCM token to your backend/database
    }
}
```

---

## 📱 Add to AndroidManifest.xml

```xml
<service
    android:name="com.oyoplast.myoyobusinessapp.firebase.OyoMessagingService"
    android:exported="false">
    <intent-filter>
        <action android:name="com.google.firebase.MESSAGING_EVENT" />
    </intent-filter>
</service>
```

---

## ✅ Verification Checklist

- [ ] Permissions added to AndroidManifest.xml
- [ ] Google Play Services plugin added to build.gradle
- [ ] Firebase dependencies added
- [ ] google-services.json downloaded from Firebase Console
- [ ] google-services.json placed in androidApp/
- [ ] OyoMessagingService created
- [ ] NotificationChannel implemented for Android 8.0+
- [ ] Runtime permissions handled (Android 6.0+)

---

## 🧪 Testing

```bash
# Build APK
./gradlew :androidApp:assembleDebug

# Install on device
./gradlew :androidApp:installDebug

# View logs
adb logcat | grep "OyoMessagingService\|Firebase"
```

---

**Next:** Phase 5 (Web Integration)
