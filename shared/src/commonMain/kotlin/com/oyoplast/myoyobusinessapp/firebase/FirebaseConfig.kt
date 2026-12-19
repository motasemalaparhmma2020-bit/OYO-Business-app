# Firebase Configuration File
# Location: shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/FirebaseConfig.kt

object FirebaseConfig {
    // Replace these with your actual Firebase project values
    const val PROJECT_ID = "oyo-business-app"
    const val API_KEY = "YOUR_API_KEY_HERE"
    const val AUTH_DOMAIN = "oyo-business-app.firebaseapp.com"
    const val DATABASE_URL = "https://oyo-business-app.firebaseio.com"
    const val STORAGE_BUCKET = "oyo-business-app.appspot.com"
    const val MESSAGING_SENDER_ID = "YOUR_SENDER_ID_HERE"
    const val APP_ID = "YOUR_APP_ID_HERE"
    
    // Feature flags
    object Features {
        const val ENABLE_SYNC = true
        const val ENABLE_NOTIFICATIONS = true
        const val ENABLE_AUTO_RECONCILIATION = true
        const val CONFLICT_RESOLUTION_TIMEOUT_HOURS = 48
        const val MAX_SYNC_RETRIES = 3
        const val SYNC_RETRY_DELAY_MS = 5000L
    }
    
    // Paths
    object Paths {
        const val USERS = "users"
        const val TRANSACTIONS = "transactions"
        const val LEDGERS = "ledgers"
        const val SYNC_QUEUE = "sync-queue"
        const val BACKUPS = "backups"
    }
    
    // Timeouts
    object Timeouts {
        const val TRANSACTION_TIMEOUT_MS = 30000L
        const val SYNC_TIMEOUT_MS = 60000L
        const val AUTH_TIMEOUT_MS = 15000L
    }
}
