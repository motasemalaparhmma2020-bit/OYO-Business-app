package com.oyoplast.myoyobusinessapp.firebase

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.min

/**
 * Offline-First Sync Engine
 * Handles synchronization between local SQLite and Firebase Realtime Database
 * Implements conflict resolution and automatic retry
 */
class FirebaseSyncEngine(
    private val userId: String,
    private val databaseService: FirebaseDatabaseServiceAndroid,
    private val localDatabase: LocalDatabaseService
) {
    
    companion object {
        private const val TAG = "FirebaseSyncEngine"
        private const val MAX_RETRIES = 3
        private const val INITIAL_RETRY_DELAY_MS = 1000L
        private const val MAX_RETRY_DELAY_MS = 30000L
        private const val SYNC_BATCH_SIZE = 10
        private const val CONFLICT_TIMEOUT_HOURS = 48
    }
    
    private var syncJob: Job? = null
    
    /**
     * Start continuous sync in background
     * Monitors local changes and syncs to Firebase
     */
    fun startContinuousSync(scope: CoroutineScope) {
        syncJob = scope.launch {
            while (isActive) {
                try {
                    syncLocalChanges()
                    syncFirebaseChanges()
                    delay(5000) // Check every 5 seconds
                } catch (e: Exception) {
                    println("Sync error: ${e.message}")
                    delay(10000) // Wait longer before retry on error
                }
            }
        }
    }
    
    /**
     * Stop continuous sync
     */
    fun stopContinuousSync() {
        syncJob?.cancel()
        syncJob = null
    }
    
    /**
     * Sync local changes to Firebase
     */
    private suspend fun syncLocalChanges() {
        try {
            // Get pending transactions from sync queue
            val pendingTxns = databaseService.getSyncQueue().getOrNull() ?: emptyList()
            
            if (pendingTxns.isEmpty()) return
            
            println("Found ${pendingTxns.size} pending transactions to sync")
            
            // Process in batches
            for (batch in pendingTxns.chunked(SYNC_BATCH_SIZE)) {
                for (transactionId in batch) {
                    syncTransactionWithRetry(transactionId)
                }
            }
        } catch (e: Exception) {
            println("Error syncing local changes: ${e.message}")
        }
    }
    
    /**
     * Sync transaction with automatic retry
     */
    private suspend fun syncTransactionWithRetry(transactionId: String) {
        var delay = INITIAL_RETRY_DELAY_MS
        var lastError: Exception? = null
        
        for (attempt in 1..MAX_RETRIES) {
            try {
                val localTxn = localDatabase.getTransaction(transactionId)
                if (localTxn != null) {
                    databaseService.saveTransaction(localTxn).getOrThrow()
                    println("Synced transaction: $transactionId")
                    return
                }
            } catch (e: Exception) {
                lastError = e
                println("Sync attempt $attempt failed: ${e.message}")
                
                if (attempt < MAX_RETRIES) {
                    delay(delay)
                    delay = min(delay * 2, MAX_RETRY_DELAY_MS)
                }
            }
        }
        
        // Log permanent failure
        println("Failed to sync transaction $transactionId after $MAX_RETRIES attempts: ${lastError?.message}")
    }
    
    /**
     * Sync Firebase changes to local
     */
    private suspend fun syncFirebaseChanges() {
        try {
            // Get all transactions from Firebase
            val firebaseTxns = databaseService.getSyncQueue().getOrNull() ?: emptyList()
            
            for (transactionId in firebaseTxns) {
                val firebaseTxn = databaseService.getTransaction(transactionId).getOrNull()
                if (firebaseTxn != null) {
                    val localTxn = localDatabase.getTransaction(transactionId)
                    
                    if (localTxn == null) {
                        // New transaction from Firebase
                        localDatabase.saveTransaction(firebaseTxn)
                        println("Synced new transaction from Firebase: $transactionId")
                    } else {
                        // Existing transaction - check for conflicts
                        resolveConflict(transactionId, localTxn, firebaseTxn)
                    }
                }
            }
        } catch (e: Exception) {
            println("Error syncing Firebase changes: ${e.message}")
        }
    }
    
    /**
     * Resolve conflicts between local and Firebase versions
     */
    private suspend fun resolveConflict(
        transactionId: String,
        localTxn: Map<String, Any>,
        firebaseTxn: Map<String, Any>
    ) {
        val localVersion = localTxn["version"] as? Long ?: 0L
        val firebaseVersion = firebaseTxn["version"] as? Long ?: 0L
        val localUpdatedAt = localTxn["updatedAt"] as? Long ?: 0L
        val firebaseUpdatedAt = firebaseTxn["updatedAt"] as? Long ?: 0L
        
        when {
            // Firebase version is newer
            firebaseVersion > localVersion -> {
                localDatabase.saveTransaction(firebaseTxn)
                println("Firebase version newer for transaction $transactionId")
            }
            
            // Local version is newer
            localVersion > firebaseVersion -> {
                databaseService.saveTransaction(localTxn)
                println("Local version newer for transaction $transactionId")
            }
            
            // Same version - check by timestamp
            firebaseUpdatedAt > localUpdatedAt -> {
                localDatabase.saveTransaction(firebaseTxn)
                println("Firebase updated later for transaction $transactionId")
            }
            
            localUpdatedAt > firebaseUpdatedAt -> {
                databaseService.saveTransaction(localTxn)
                println("Local updated later for transaction $transactionId")
            }
            
            // Identical - no conflict
            else -> {
                println("No conflict for transaction $transactionId")
            }
        }
    }
    
    /**
     * Manual sync trigger
     */
    suspend fun syncNow(): Result<SyncResult> = try {
        syncLocalChanges()
        syncFirebaseChanges()
        
        Result.success(SyncResult(
            success = true,
            syncedCount = 0,
            conflictCount = 0,
            errorCount = 0,
            timestamp = System.currentTimeMillis()
        ))
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Get sync status
     */
    fun getSyncStatus(): Flow<SyncStatus> = flow {
        while (true) {
            try {
                val pendingCount = databaseService.getSyncQueue().getOrNull()?.size ?: 0
                val ledger = databaseService.getLedger().getOrNull()
                
                emit(SyncStatus(
                    isSynced = pendingCount == 0,
                    pendingTransactions = pendingCount,
                    lastSyncTime = System.currentTimeMillis(),
                    ledgerStatus = ledger?.get("status") as? String ?: "unknown"
                ))
                
                delay(2000) // Update every 2 seconds
            } catch (e: Exception) {
                println("Error getting sync status: ${e.message}")
                delay(5000)
            }
        }
    }
}

/**
 * Local Database Service Interface
 * Implementation depends on the SQLite wrapper being used
 */
interface LocalDatabaseService {
    suspend fun getTransaction(transactionId: String): Map<String, Any>?
    suspend fun saveTransaction(transaction: Map<String, Any>)
    suspend fun deleteTransaction(transactionId: String)
    suspend fun getAllTransactions(): List<Map<String, Any>>
    suspend fun updateLedger(ledger: Map<String, Any>)
    suspend fun getLedger(): Map<String, Any>?
}

/**
 * Sync result data class
 */
data class SyncResult(
    val success: Boolean,
    val syncedCount: Int,
    val conflictCount: Int,
    val errorCount: Int,
    val timestamp: Long
)

/**
 * Sync status data class
 */
data class SyncStatus(
    val isSynced: Boolean,
    val pendingTransactions: Int,
    val lastSyncTime: Long,
    val ledgerStatus: String
)
