package com.oyoplast.myoyobusinessapp.firebase

import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json

/**
 * Android-specific Firebase Realtime Database implementation
 * Handles database operations for transactions, users, and ledgers
 */
class FirebaseDatabaseServiceAndroid(private val userId: String) {
    
    private val database = FirebaseDatabase.getInstance().reference
    
    companion object {
        private const val TAG = "FirebaseDatabaseAndroid"
    }
    
    /**
     * Save transaction to Firebase
     */
    suspend fun saveTransaction(transaction: Map<String, Any>): Result<String> = try {
        val transactionRef = database.child("transactions").push()
        val transactionId = transactionRef.key ?: return Result.failure(Exception("No transaction ID generated"))
        
        val transactionWithId = transaction.toMutableMap().apply {
            put("id", transactionId)
            put("createdAt", System.currentTimeMillis())
        }
        
        transactionRef.setValue(transactionWithId).await()
        
        // Also save to sync queue for offline sync
        saveToSyncQueue(transactionId)
        
        Result.success(transactionId)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Get transaction by ID
     */
    suspend fun getTransaction(transactionId: String): Result<Map<String, Any>?> = try {
        val snapshot = database.child("transactions").child(transactionId).get().await()
        Result.success(snapshot.value as? Map<String, Any>)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Get all transactions for user (as sender or receiver)
     */
    fun getAllUserTransactions(): Flow<List<Map<String, Any>>> = flow {
        database.child("transactions")
            .orderByChild("sender")
            .equalTo(userId)
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val transactions = mutableListOf<Map<String, Any>>()
                    for (child in snapshot.children) {
                        (child.value as? Map<String, Any>)?.let { transactions.add(it) }
                    }
                    // Also get where user is receiver
                    getReceiverTransactions { receivedTransactions ->
                        transactions.addAll(receivedTransactions)
                        // Should emit here, but Flow doesn't support mutable updates
                    }
                    emit(transactions)
                }
                
                override fun onCancelled(error: DatabaseError) {
                    // Log error
                }
            })
    }
    
    /**
     * Get transactions where user is receiver
     */
    private suspend fun getReceiverTransactions(callback: (List<Map<String, Any>>) -> Unit) {
        database.child("transactions")
            .orderByChild("receiver")
            .equalTo(userId)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val transactions = mutableListOf<Map<String, Any>>()
                    for (child in snapshot.children) {
                        (child.value as? Map<String, Any>)?.let { transactions.add(it) }
                    }
                    callback(transactions)
                }
                
                override fun onCancelled(error: DatabaseError) {
                    callback(emptyList())
                }
            })
    }
    
    /**
     * Update user ledger
     */
    suspend fun updateLedger(ledgerData: Map<String, Any>): Result<Unit> = try {
        database.child("ledgers").child(userId).setValue(ledgerData).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Get user ledger
     */
    suspend fun getLedger(): Result<Map<String, Any>?> = try {
        val snapshot = database.child("ledgers").child(userId).get().await()
        Result.success(snapshot.value as? Map<String, Any>)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Save to sync queue for offline sync
     */
    private suspend fun saveToSyncQueue(transactionId: String) {
        try {
            val queueRef = database.child("sync-queue").child(userId)
            val existingQueue = queueRef.get().await()
            val queue = (existingQueue.value as? String)?.split(",")?.toMutableList() ?: mutableListOf()
            queue.add(transactionId)
            queueRef.setValue(queue.joinToString(",")).await()
        } catch (e: Exception) {
            // Log error but don't fail
        }
    }
    
    /**
     * Get sync queue
     */
    suspend fun getSyncQueue(): Result<List<String>> = try {
        val snapshot = database.child("sync-queue").child(userId).get().await()
        val queueString = snapshot.value as? String ?: ""
        val queue = if (queueString.isNotEmpty()) queueString.split(",") else emptyList()
        Result.success(queue)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Clear sync queue after successful sync
     */
    suspend fun clearSyncQueue(): Result<Unit> = try {
        database.child("sync-queue").child(userId).removeValue().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Listen to transaction updates in real-time
     */
    fun listenToTransactionUpdates(transactionId: String): Flow<Map<String, Any>?> = flow {
        database.child("transactions").child(transactionId)
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    emit(snapshot.value as? Map<String, Any>)
                }
                
                override fun onCancelled(error: DatabaseError) {
                    // Log error
                }
            })
    }
}
