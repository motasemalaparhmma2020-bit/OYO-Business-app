package com.oyoplast.myoyobusinessapp.firebase

/**
 * JavaScript interop for Firebase Web SDK
 * To be used with webApp/src/main/resources/firebase/firebaseServices.js
 */

import kotlinx.browser.window
import org.w3c.dom.HTMLElement

/**
 * Web Firebase Auth Service
 * JavaScript-based phone authentication
 */
external object JsFirebaseAuth {
    fun sendPhoneOtp(phoneNumber: String, elementId: String)
    fun verifyOtp(code: String): String? // Returns userId
    fun getCurrentUser(): String? // Returns userId
    fun signOut()
}

/**
 * Web Firebase Database Service
 * Real-time database operations from browser
 */
external object JsFirebaseDatabase {
    fun saveTransaction(userId: String, transaction: dynamic): String // Returns transactionId
    fun getTransaction(transactionId: String): dynamic
    fun getAllUserTransactions(userId: String, callback: (dynamic) -> Unit)
    fun listenToTransaction(transactionId: String, callback: (dynamic) -> Unit)
    fun updateLedger(userId: String, ledger: dynamic)
    fun getLedger(userId: String, callback: (dynamic) -> Unit)
    fun getSyncQueue(userId: String, callback: (Array<String>) -> Unit)
    fun clearSyncQueue(userId: String)
}

/**
 * Web Firebase Messaging Service
 * FCM push notifications
 */
external object JsFirebaseMessaging {
    fun getToken(): String
    fun subscribeToTopic(topic: String)
    fun unsubscribeFromTopic(topic: String)
    fun onMessage(callback: (dynamic) -> Unit)
}

/**
 * Web Firebase Storage Service
 * File uploads and downloads
 */
external object JsFirebaseStorage {
    fun uploadProfileImage(userId: String, file: dynamic): String // Returns download URL
    fun uploadAttachment(transactionId: String, file: dynamic): String // Returns download URL
    fun downloadFile(url: String, callback: (dynamic) -> Unit)
    fun deleteFile(path: String)
}

/**
 * Kotlin wrapper for Firebase web services
 */
class FirebaseServicesWeb {
    
    fun sendPhoneOtp(phoneNumber: String, elementId: String) {
        JsFirebaseAuth.sendPhoneOtp(phoneNumber, elementId)
    }
    
    fun verifyOtp(code: String): String? {
        return JsFirebaseAuth.verifyOtp(code)
    }
    
    fun getCurrentUserId(): String? {
        return JsFirebaseAuth.getCurrentUser()
    }
    
    fun saveTransaction(userId: String, transaction: Map<String, Any>): String {
        val jsTransaction = js("{}")
        transaction.forEach { (k, v) ->
            jsTransaction[k] = v
        }
        return JsFirebaseDatabase.saveTransaction(userId, jsTransaction)
    }
    
    fun listenToTransactionUpdates(transactionId: String, callback: (Map<String, Any>?) -> Unit) {
        JsFirebaseDatabase.listenToTransaction(transactionId) { data ->
            if (data != null) {
                val map = mutableMapOf<String, Any>()
                for (key in js("Object.keys(data)") as Array<String>) {
                    map[key] = data[key] as Any
                }
                callback(map)
            } else {
                callback(null)
            }
        }
    }
    
    fun uploadProfileImage(userId: String, file: dynamic): String {
        return JsFirebaseStorage.uploadProfileImage(userId, file)
    }
    
    fun subscribeToNotifications(userId: String) {
        JsFirebaseMessaging.subscribeToTopic("transactions-$userId")
        JsFirebaseMessaging.subscribeToTopic("ledger-updates-$userId")
    }
    
    fun signOut() {
        JsFirebaseAuth.signOut()
    }
}
