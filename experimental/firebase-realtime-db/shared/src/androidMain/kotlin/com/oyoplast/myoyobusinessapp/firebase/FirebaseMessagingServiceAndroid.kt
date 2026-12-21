package com.oyoplast.myoyobusinessapp.firebase

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Android-specific Firebase Cloud Messaging (FCM) implementation
 * Handles push notifications for transactions and updates
 */
class FirebaseMessagingServiceAndroid(private val context: Context) {
    
    private val messaging = FirebaseMessaging.getInstance()
    
    companion object {
        private const val TAG = "FirebaseMessagingAndroid"
        private const val TOPIC_TRANSACTIONS = "transactions"
        private const val TOPIC_LEDGER_UPDATES = "ledger-updates"
    }
    
    /**
     * Get FCM registration token
     */
    suspend fun getRegistrationToken(): Result<String> = try {
        val token = messaging.token.await()
        Result.success(token)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Subscribe to transaction notifications
     */
    suspend fun subscribeToTransactions(userId: String): Result<Unit> = try {
        messaging.subscribeToTopic("$TOPIC_TRANSACTIONS-$userId").await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Subscribe to ledger update notifications
     */
    suspend fun subscribeToLedgerUpdates(userId: String): Result<Unit> = try {
        messaging.subscribeToTopic("$TOPIC_LEDGER_UPDATES-$userId").await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Unsubscribe from notifications
     */
    suspend fun unsubscribeFromAll(userId: String): Result<Unit> = try {
        messaging.unsubscribeFromTopic("$TOPIC_TRANSACTIONS-$userId").await()
        messaging.unsubscribeFromTopic("$TOPIC_LEDGER_UPDATES-$userId").await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Handle incoming FCM messages
     * This should be called from FirebaseMessagingService.onMessageReceived()
     */
    fun handleRemoteMessage(message: RemoteMessage): NotificationData? {
        val data = message.data
        val notificationData = message.notification
        
        return if (notificationData != null) {
            NotificationData(
                title = notificationData.title ?: "",
                body = notificationData.body ?: "",
                messageType = data["type"] ?: "unknown",
                transactionId = data["transactionId"],
                senderId = data["senderId"],
                senderName = data["senderName"],
                amount = data["amount"]?.toDoubleOrNull() ?: 0.0,
                timestamp = System.currentTimeMillis()
            )
        } else {
            null
        }
    }
    
    /**
     * Create notification for transaction
     */
    fun createTransactionNotification(
        transactionId: String,
        senderName: String,
        amount: Double,
        type: String = "new_transaction"
    ): Map<String, String> {
        return mapOf(
            "title" to "معاملة جديدة",
            "body" to "$senderName أرسل لك حوالة بمبلغ $amount ر.ي",
            "type" to type,
            "transactionId" to transactionId,
            "senderName" to senderName,
            "amount" to amount.toString()
        )
    }
}

/**
 * Data class for notification content
 */
data class NotificationData(
    val title: String,
    val body: String,
    val messageType: String,
    val transactionId: String? = null,
    val senderId: String? = null,
    val senderName: String? = null,
    val amount: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis()
)
