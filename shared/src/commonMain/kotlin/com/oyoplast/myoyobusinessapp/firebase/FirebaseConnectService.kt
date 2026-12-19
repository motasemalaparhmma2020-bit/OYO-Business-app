// Location: shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/FirebaseConnectService.kt

import kotlinx.coroutines.flow.Flow

/**
 * Firebase-based OYO Connect service
 * Handles peer-to-peer transactions, sync, and reconciliation
 */
interface FirebaseConnectService {
    
    // Authentication
    suspend fun authenticateWithPhone(
        phoneNumber: String,
        onCodeSent: suspend (verificationId: String) -> Unit
    ): Result<FirebaseUser>
    
    suspend fun verifyPhoneCode(
        verificationId: String,
        code: String
    ): Result<FirebaseUser>
    
    suspend fun getCurrentUser(): Result<FirebaseUser>
    
    suspend fun signOut(): Result<Unit>
    
    // User Management
    suspend fun getUserByPhone(phoneNumber: String): Result<FirebaseUser>
    
    suspend fun updateUserProfile(user: FirebaseUser): Result<Unit>
    
    suspend fun observeUser(userId: String): Flow<FirebaseUser>
    
    // Transaction Management
    suspend fun sendTransaction(
        receiverPhone: String,
        type: TransactionType,
        amount: Long,
        items: List<TransactionItem> = emptyList(),
        note: String = ""
    ): Result<FirebaseTransaction>
    
    suspend fun approveTransaction(transactionId: String): Result<FirebaseTransaction>
    
    suspend fun rejectTransaction(transactionId: String, reason: String = ""): Result<Unit>
    
    suspend fun getTransaction(transactionId: String): Result<FirebaseTransaction>
    
    suspend fun observeIncomingTransactions(userId: String): Flow<List<FirebaseTransaction>>
    
    suspend fun observeOutgoingTransactions(userId: String): Flow<List<FirebaseTransaction>>
    
    suspend fun observeAllTransactions(userId: String): Flow<List<FirebaseTransaction>>
    
    // Ledger Management
    suspend fun getLedger(userId: String): Result<FirebaseLedger>
    
    suspend fun observeLedger(userId: String): Flow<FirebaseLedger>
    
    suspend fun getAccountBalance(userId: String, otherUserId: String): Result<LedgerAccount>
    
    // Sync Operations
    suspend fun syncTransaction(transaction: FirebaseTransaction): Result<Unit>
    
    suspend fun observeSyncQueue(userId: String): Flow<List<SyncQueueItem>>
    
    suspend fun retrySyncItem(syncItemId: String): Result<Unit>
    
    // Conflict Resolution
    suspend fun detectConflict(transaction: FirebaseTransaction): Result<Boolean>
    
    suspend fun resolveConflict(
        transactionId: String,
        strategy: ResolutionStrategy,
        customData: Map<String, Any> = emptyMap()
    ): Result<FirebaseTransaction>
    
    // Notifications
    suspend fun subscribeToNotifications(userId: String): Result<Unit>
    
    suspend fun unsubscribeFromNotifications(userId: String): Result<Unit>
    
    // Backup & Restore
    suspend fun backupLedger(userId: String): Result<String>
    
    suspend fun restoreLedger(userId: String, backupId: String): Result<Unit>
    
    suspend fun observeBackups(userId: String): Flow<List<String>>
}

/**
 * Sync engine for local SQLite ↔ Firebase synchronization
 */
interface FirebaseSyncEngine {
    
    /**
     * Sync pending transactions from local SQLite to Firebase
     */
    suspend fun syncLocalToFirebase(userId: String): Result<SyncResult>
    
    /**
     * Pull new transactions from Firebase to local SQLite
     */
    suspend fun syncFirebaseToLocal(userId: String): Result<SyncResult>
    
    /**
     * Full sync cycle: upload local → download remote → reconcile
     */
    suspend fun fullSync(userId: String): Result<SyncResult>
    
    /**
     * Watch for changes and auto-sync
     */
    suspend fun watchForChanges(userId: String): Flow<SyncEvent>
    
    /**
     * Get sync status
     */
    suspend fun getSyncStatus(userId: String): Result<SyncStatus>
    
    /**
     * Handle conflict between local and remote
     */
    suspend fun handleSyncConflict(
        transactionId: String,
        localVersion: FirebaseTransaction,
        remoteVersion: FirebaseTransaction
    ): Result<FirebaseTransaction>
}

data class SyncResult(
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val conflicts: Int = 0,
    val resolved: Int = 0,
    val failed: Int = 0,
    val timestamp: Long = 0
)

sealed class SyncEvent {
    data class Syncing(val progress: Float) : SyncEvent()
    data class TransactionReceived(val transaction: FirebaseTransaction) : SyncEvent()
    data class ConflictDetected(val transactionId: String) : SyncEvent()
    data class SyncCompleted(val result: SyncResult) : SyncEvent()
    data class SyncFailed(val error: String) : SyncEvent()
}

/**
 * Result wrapper for all Firebase operations
 */
sealed class FirebaseResult<T> {
    data class Success<T>(val data: T) : FirebaseResult<T>()
    data class Error<T>(val exception: Exception, val message: String) : FirebaseResult<T>()
    data class Loading<T> : FirebaseResult<T>()
}
