package com.oyoplast.myoyobusinessapp.firebase

object FirebaseConfig {
    // Firebase Project Configuration
    // ✅ NOTE: These credentials should be populated from Firebase Console
    // See: https://console.firebase.google.com → Project Settings → Web SDK config
    
    const val PROJECT_ID = "oyo-business-app"
    const val API_KEY = "AIzaSyDxxx_YOUR_API_KEY_xxx"  // Will be updated after Firebase setup
    const val AUTH_DOMAIN = "oyo-business-app.firebaseapp.com"
    const val DATABASE_URL = "https://oyo-business-app-default-rtdb.firebaseio.com"
    const val STORAGE_BUCKET = "oyo-business-app.appspot.com"
    const val MESSAGING_SENDER_ID = "123456789012"  // Will be updated after Firebase setup
    const val APP_ID = "1:123456789012:web:abcdef123456"  // Will be updated after Firebase setup
    
    // Environment-specific settings
    object Environment {
        const val USE_EMULATOR_FOR_DEVELOPMENT = false  // Set to true for local testing
        const val EMULATOR_HOST = "localhost"
        const val EMULATOR_PORT = 9000
    }
    
    // Feature flags and sync behavior
    object Features {
        const val ENABLE_SYNC = true
        const val ENABLE_NOTIFICATIONS = true
        const val ENABLE_AUTO_RECONCILIATION = true
        const val ENABLE_OFFLINE_FIRST = true
        const val CONFLICT_RESOLUTION_TIMEOUT_HOURS = 48
        const val MAX_SYNC_RETRIES = 3
        const val SYNC_RETRY_DELAY_MS = 5000L
        const val MAX_LOCAL_CHANGES_BEFORE_SYNC = 100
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
