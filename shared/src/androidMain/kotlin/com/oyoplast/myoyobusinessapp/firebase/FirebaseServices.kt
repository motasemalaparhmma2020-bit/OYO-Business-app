package com.oyoplast.myoyobusinessapp.firebase

import android.content.Context

/**
 * Unified Firebase Services Facade for Android
 * Provides a single entry point for all Firebase operations
 */
class FirebaseServices(context: Context, userId: String? = null) {
    
    val auth: FirebaseAuthServiceAndroid = FirebaseAuthServiceAndroid(context)
    val database: FirebaseDatabaseServiceAndroid? = userId?.let { FirebaseDatabaseServiceAndroid(it) }
    val messaging: FirebaseMessagingServiceAndroid = FirebaseMessagingServiceAndroid(context)
    val storage: FirebaseStorageServiceAndroid? = userId?.let { FirebaseStorageServiceAndroid(context, it) }
    
    companion object {
        private var instance: FirebaseServices? = null
        
        /**
         * Get or create singleton instance
         */
        fun getInstance(context: Context, userId: String? = null): FirebaseServices {
            if (instance == null || userId != null) {
                instance = FirebaseServices(context, userId)
            }
            return instance!!
        }
    }
}
