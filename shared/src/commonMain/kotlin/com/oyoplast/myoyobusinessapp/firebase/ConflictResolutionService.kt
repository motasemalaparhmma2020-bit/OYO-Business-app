package com.oyoplast.myoyobusinessapp.firebase

import kotlinx.serialization.Serializable

/**
 * Advanced Conflict Resolution Service
 * Handles complex conflict scenarios in multi-party transactions
 */
class ConflictResolutionService(private val userId: String) {
    
    companion object {
        private const val TAG = "ConflictResolution"
        private const val CONFLICT_TIMEOUT_HOURS = 48
    }
    
    /**
     * Analyze conflicts and suggest resolution
     */
    fun analyzeConflict(
        transactionId: String,
        localVersion: TransactionVersion,
        firebaseVersion: TransactionVersion
    ): ConflictResolution {
        
        // Check if conflict is recoverable
        val isRecoverable = isConflictRecoverable(localVersion, firebaseVersion)
        
        if (!isRecoverable) {
            return ConflictResolution(
                strategy = ResolutionStrategy.MANUAL_INTERVENTION,
                selectedVersion = null,
                reason = "Unrecoverable conflict: requires manual intervention",
                severity = ConflictSeverity.CRITICAL
            )
        }
        
        // Analyze conflict severity
        val severity = analyzeConflictSeverity(localVersion, firebaseVersion)
        
        // Choose resolution strategy based on severity and type
        val strategy = when {
            severity == ConflictSeverity.MINOR -> ResolutionStrategy.ACCEPT_LATEST
            severity == ConflictSeverity.MODERATE && isPaymentConflict(localVersion, firebaseVersion) -> 
                ResolutionStrategy.ACCEPT_FIREBASE // Trust server for payments
            severity == ConflictSeverity.MODERATE && isStatusConflict(localVersion, firebaseVersion) ->
                ResolutionStrategy.ACCEPT_FIREBASE // Server has authoritative status
            else -> ResolutionStrategy.ACCEPT_LATEST
        }
        
        // Get the version to accept
        val selectedVersion = when (strategy) {
            ResolutionStrategy.ACCEPT_LATEST -> {
                if (firebaseVersion.timestamp > localVersion.timestamp) firebaseVersion else localVersion
            }
            ResolutionStrategy.ACCEPT_FIREBASE -> firebaseVersion
            ResolutionStrategy.ACCEPT_LOCAL -> localVersion
            else -> null
        }
        
        return ConflictResolution(
            strategy = strategy,
            selectedVersion = selectedVersion,
            reason = getResolutionReason(strategy, severity),
            severity = severity
        )
    }
    
    /**
     * Check if conflict is recoverable
     */
    private fun isConflictRecoverable(
        local: TransactionVersion,
        firebase: TransactionVersion
    ): Boolean {
        // Conflict is unrecoverable if:
        // 1. Both versions have different final states (accepted/rejected)
        // 2. Amount is significantly different (> 10%)
        // 3. Parties are different
        
        val amountDiff = kotlin.math.abs(local.amount - firebase.amount) / maxOf(local.amount, firebase.amount)
        
        return !(
            (local.status != firebase.status && 
             listOf(local.status, firebase.status).any { it in listOf("accepted", "rejected") }) ||
            amountDiff > 0.1 ||
            local.sender != firebase.sender ||
            local.receiver != firebase.receiver
        )
    }
    
    /**
     * Analyze severity of conflict
     */
    private fun analyzeConflictSeverity(
        local: TransactionVersion,
        firebase: TransactionVersion
    ): ConflictSeverity {
        var severity = ConflictSeverity.MINOR
        
        // Check status conflict
        if (local.status != firebase.status) {
            severity = ConflictSeverity.MODERATE
        }
        
        // Check amount conflict
        val amountDiff = kotlin.math.abs(local.amount - firebase.amount)
        if (amountDiff > 0) {
            severity = ConflictSeverity.MODERATE
        }
        
        // Check items conflict
        if (local.items != firebase.items) {
            severity = ConflictSeverity.MODERATE
        }
        
        // Check multiple conflicts
        val conflictCount = listOfNotNull(
            if (local.status != firebase.status) 1 else null,
            if (amountDiff > 0) 1 else null,
            if (local.items != firebase.items) 1 else null
        ).size
        
        if (conflictCount > 1) {
            severity = ConflictSeverity.CRITICAL
        }
        
        return severity
    }
    
    /**
     * Check if conflict is related to payment
     */
    private fun isPaymentConflict(
        local: TransactionVersion,
        firebase: TransactionVersion
    ): Boolean = local.amount != firebase.amount
    
    /**
     * Check if conflict is related to status
     */
    private fun isStatusConflict(
        local: TransactionVersion,
        firebase: TransactionVersion
    ): Boolean = local.status != firebase.status
    
    /**
     * Get resolution reason
     */
    private fun getResolutionReason(
        strategy: ResolutionStrategy,
        severity: ConflictSeverity
    ): String = when (strategy) {
        ResolutionStrategy.ACCEPT_LATEST -> "Using latest version based on timestamp"
        ResolutionStrategy.ACCEPT_FIREBASE -> "Firebase version is authoritative"
        ResolutionStrategy.ACCEPT_LOCAL -> "Local version is more recent"
        ResolutionStrategy.MERGE -> "Merging both versions"
        ResolutionStrategy.MANUAL_INTERVENTION -> "Requires manual resolution"
    }
    
    /**
     * Apply resolution
     */
    suspend fun applyResolution(
        transactionId: String,
        resolution: ConflictResolution,
        onApplied: suspend (Map<String, Any>) -> Unit
    ): Result<Unit> = try {
        val selectedVersion = resolution.selectedVersion
        if (selectedVersion != null) {
            val transaction = mapOf(
                "id" to transactionId,
                "sender" to selectedVersion.sender,
                "receiver" to selectedVersion.receiver,
                "amount" to selectedVersion.amount,
                "status" to selectedVersion.status,
                "items" to selectedVersion.items,
                "resolvedConflict" to true,
                "resolution" to resolution.strategy.name,
                "resolvedAt" to System.currentTimeMillis()
            )
            onApplied(transaction)
            Result.success(Unit)
        } else {
            Result.failure(Exception("No selected version for resolution"))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Transaction version for conflict comparison
 */
data class TransactionVersion(
    val id: String,
    val sender: String,
    val receiver: String,
    val amount: Double,
    val status: String,
    val items: List<Map<String, Any>>,
    val timestamp: Long,
    val version: Long = 1,
    val deviceId: String = "",
    val hash: String = ""
)

/**
 * Conflict resolution data
 */
data class ConflictResolution(
    val strategy: ResolutionStrategy,
    val selectedVersion: TransactionVersion?,
    val reason: String,
    val severity: ConflictSeverity
)

/**
 * Resolution strategies
 */
enum class ResolutionStrategy {
    ACCEPT_LATEST,
    ACCEPT_FIREBASE,
    ACCEPT_LOCAL,
    MERGE,
    MANUAL_INTERVENTION
}

/**
 * Conflict severity levels
 */
enum class ConflictSeverity {
    MINOR,
    MODERATE,
    CRITICAL
}
