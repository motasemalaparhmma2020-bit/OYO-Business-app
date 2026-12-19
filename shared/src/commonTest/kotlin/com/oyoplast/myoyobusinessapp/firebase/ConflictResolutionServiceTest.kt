package com.oyoplast.myoyobusinessapp.firebase

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * Unit tests for ConflictResolutionService
 * Tests conflict detection, severity scoring, and resolution strategies
 */
class ConflictResolutionServiceTest {
    
    private lateinit var conflictResolver: ConflictResolutionService
    
    fun setup() {
        conflictResolver = ConflictResolutionService()
    }
    
    @Test
    fun testDetectAmountConflict() {
        // Arrange
        val localTx = createTransaction(
            id = "tx1",
            amount = 1000.0,
            type = "PAYMENT",
            status = "PENDING"
        )
        val remoteTx = createTransaction(
            id = "tx1",
            amount = 1500.0,  // Different amount
            type = "PAYMENT",
            status = "PENDING"
        )
        
        // Act
        val conflict = conflictResolver.detectConflict(localTx, remoteTx)
        
        // Assert
        assertTrue(conflict.hasConflict)
        assertEquals(ConflictSeverity.MODERATE, conflict.severity)
        assertTrue(conflict.type.contains("AMOUNT"))
    }
    
    @Test
    fun testDetectStatusConflict() {
        // Arrange
        val localTx = createTransaction(id = "tx1", status = "REJECTED")
        val remoteTx = createTransaction(id = "tx1", status = "COMPLETED")
        
        // Act
        val conflict = conflictResolver.detectConflict(localTx, remoteTx)
        
        // Assert
        assertTrue(conflict.hasConflict)
        assertEquals(ConflictSeverity.MODERATE, conflict.severity)
    }
    
    @Test
    fun testDetectDoubleSpendConflict() {
        // Arrange - Payment conflict (highest severity)
        val localTx = createTransaction(
            id = "pay1",
            amount = 10000.0,
            type = "PAYMENT",
            status = "COMPLETED"
        )
        val remoteTx = createTransaction(
            id = "pay1",
            amount = 10000.0,
            type = "PAYMENT",
            status = "COMPLETED"
        )
        // But with different transaction history - could indicate double-spend
        
        // Act
        val conflict = conflictResolver.detectPaymentConflict(localTx, remoteTx)
        
        // Assert
        assertTrue(conflict.hasConflict)
        assertEquals(ConflictSeverity.CRITICAL, conflict.severity)
        assertTrue(conflict.isPaymentConflict)
    }
    
    @Test
    fun testMultipleConflictDetection() {
        // Arrange - Multiple conflicts in same transaction
        val localTx = createTransaction(
            id = "tx1",
            amount = 1000.0,
            status = "REJECTED",
            timestamp = 100L
        )
        val remoteTx = createTransaction(
            id = "tx1",
            amount = 1500.0,  // Amount conflict
            status = "COMPLETED",  // Status conflict
            timestamp = 50L  // Timestamp conflict
        )
        
        // Act
        val conflicts = conflictResolver.detectMultipleConflicts(localTx, remoteTx)
        
        // Assert
        assertTrue(conflicts.size > 1)
        assertEquals(ConflictSeverity.CRITICAL, conflicts.maxByOrNull { it.severity }?.severity)
    }
    
    @Test
    fun testUnrecoverableConflictDetection() {
        // Arrange - Unrecoverable conflict: same ID, completely different data
        val localTx = createTransaction(
            id = "tx1",
            amount = 10000.0,
            type = "PAYMENT",
            status = "COMPLETED"
        )
        val remoteTx = createTransaction(
            id = "tx1",
            amount = 100.0,
            type = "REFUND",  // Completely different type
            status = "REJECTED"
        )
        
        // Act
        val conflict = conflictResolver.detectConflict(localTx, remoteTx)
        
        // Assert
        assertTrue(conflict.isUnrecoverable)
        assertEquals(ConflictSeverity.CRITICAL, conflict.severity)
    }
    
    @Test
    fun testSeverityScoringMinor() {
        // Arrange - Minor: metadata/timestamp differences
        val conflict = ConflictData(
            hasConflict = true,
            type = "TIMESTAMP",
            severity = ConflictSeverity.MINOR
        )
        
        // Act & Assert
        assertEquals(ConflictSeverity.MINOR, conflict.severity)
        assertEquals(10, conflict.severityScore)  // Minor = 10 points
    }
    
    @Test
    fun testSeverityScoringModerate() {
        // Arrange - Moderate: amount or status changes
        val conflict = ConflictData(
            hasConflict = true,
            type = "AMOUNT",
            severity = ConflictSeverity.MODERATE
        )
        
        // Act & Assert
        assertEquals(ConflictSeverity.MODERATE, conflict.severity)
        assertEquals(50, conflict.severityScore)
    }
    
    @Test
    fun testSeverityScoringCritical() {
        // Arrange - Critical: payment or multiple conflicts
        val conflict = ConflictData(
            hasConflict = true,
            type = "DOUBLE_SPEND",
            severity = ConflictSeverity.CRITICAL
        )
        
        // Act & Assert
        assertEquals(ConflictSeverity.CRITICAL, conflict.severity)
        assertEquals(100, conflict.severityScore)
    }
    
    @Test
    fun testResolveWithLatestTimestamp() {
        // Arrange
        val localTx = createTransaction(id = "tx1", amount = 1000.0, timestamp = 200L)
        val remoteTx = createTransaction(id = "tx1", amount = 1500.0, timestamp = 100L)
        
        // Act
        val resolved = conflictResolver.resolveWithLatest(localTx, remoteTx)
        
        // Assert
        assertEquals(1000.0, resolved.amount)  // Local is newer
        assertEquals(200L, resolved.timestamp)
    }
    
    @Test
    fun testResolveWithFirebaseAuthority() {
        // Arrange
        val localTx = createTransaction(id = "tx1", amount = 1000.0, status = "PENDING")
        val remoteTx = createTransaction(id = "tx1", amount = 1500.0, status = "COMPLETED")
        
        // Act
        val resolved = conflictResolver.resolveWithFirebaseAuthority(localTx, remoteTx)
        
        // Assert
        assertEquals(1500.0, resolved.amount)  // Firebase is authoritative
        assertEquals("COMPLETED", resolved.status)
    }
    
    @Test
    fun testResolveWithLocalAuthority() {
        // Arrange
        val localTx = createTransaction(id = "tx1", amount = 1000.0, status = "REJECTED")
        val remoteTx = createTransaction(id = "tx1", amount = 1500.0, status = "COMPLETED")
        
        // Act
        val resolved = conflictResolver.resolveWithLocalAuthority(localTx, remoteTx)
        
        // Assert
        assertEquals(1000.0, resolved.amount)  // Local is authoritative
        assertEquals("REJECTED", resolved.status)
    }
    
    @Test
    fun testResolveWithMerge() {
        // Arrange
        val localTx = createTransaction(
            id = "tx1",
            amount = 1000.0,
            status = "PENDING",
            notes = "Local notes"
        )
        val remoteTx = createTransaction(
            id = "tx1",
            amount = 1500.0,
            status = "COMPLETED",
            notes = "Remote notes"
        )
        
        // Act
        val resolved = conflictResolver.resolveWithMerge(localTx, remoteTx)
        
        // Assert
        // Merge should take safe/non-conflicting fields and combine
        assertTrue(resolved.notes.contains("Local notes") || resolved.notes.contains("Remote notes"))
        // For amount conflicts, merge might take average or higher value
        assertTrue(resolved.amount >= 1000.0 && resolved.amount <= 1500.0)
    }
    
    @Test
    fun testPaymentConflictPriority() {
        // Arrange - Payment should always require Firebase authority
        val paymentTx = createTransaction(
            id = "pay1",
            amount = 10000.0,
            type = "PAYMENT",
            status = "COMPLETED"
        )
        
        // Act
        val strategy = conflictResolver.selectResolutionStrategy(
            isPaymentConflict = true,
            severity = ConflictSeverity.CRITICAL,
            conflictType = "DOUBLE_SPEND"
        )
        
        // Assert
        assertEquals(ResolutionStrategy.ACCEPT_FIREBASE, strategy)
    }
    
    @Test
    fun testStatusConflictHandling() {
        // Arrange - Status changes should use Firebase for payments
        val localTx = createTransaction(
            id = "pay1",
            type = "PAYMENT",
            status = "PENDING"
        )
        val remoteTx = createTransaction(
            id = "pay1",
            type = "PAYMENT",
            status = "REJECTED"
        )
        
        // Act
        val conflict = conflictResolver.detectStatusConflict(localTx, remoteTx)
        val strategy = conflictResolver.selectResolutionStrategy(
            isPaymentConflict = true,
            severity = conflict.severity,
            conflictType = "STATUS"
        )
        
        // Assert
        assertEquals(ResolutionStrategy.ACCEPT_FIREBASE, strategy)
    }
    
    @Test
    fun testManualInterventionRequired() {
        // Arrange - Unrecoverable conflict
        val conflict = ConflictData(
            hasConflict = true,
            type = "UNRECOVERABLE",
            severity = ConflictSeverity.CRITICAL,
            isUnrecoverable = true
        )
        
        // Act
        val strategy = conflictResolver.selectResolutionStrategy(
            isPaymentConflict = false,
            severity = conflict.severity,
            conflictType = conflict.type,
            isUnrecoverable = true
        )
        
        // Assert
        assertEquals(ResolutionStrategy.MANUAL_INTERVENTION, strategy)
    }
    
    @Test
    fun testConflictLogging() {
        // Arrange
        val conflict = ConflictData(
            hasConflict = true,
            type = "AMOUNT",
            severity = ConflictSeverity.MODERATE
        )
        
        // Act
        conflictResolver.logConflict(conflict)
        val logs = conflictResolver.getConflictLogs()
        
        // Assert
        assertEquals(1, logs.size)
        assertEquals(conflict.type, logs[0].type)
    }
    
    @Test
    fun testConflictStatistics() {
        // Arrange
        repeat(5) {
            conflictResolver.recordConflict(ConflictSeverity.MINOR)
        }
        repeat(3) {
            conflictResolver.recordConflict(ConflictSeverity.MODERATE)
        }
        repeat(1) {
            conflictResolver.recordConflict(ConflictSeverity.CRITICAL)
        }
        
        // Act
        val stats = conflictResolver.getConflictStatistics()
        
        // Assert
        assertEquals(9, stats.totalConflicts)
        assertEquals(5, stats.minorConflicts)
        assertEquals(3, stats.moderateConflicts)
        assertEquals(1, stats.criticalConflicts)
    }
}

// Test data classes
data class ConflictData(
    val hasConflict: Boolean,
    val type: String,
    val severity: ConflictSeverity,
    val isUnrecoverable: Boolean = false,
    val severityScore: Int = when (severity) {
        ConflictSeverity.MINOR -> 10
        ConflictSeverity.MODERATE -> 50
        ConflictSeverity.CRITICAL -> 100
    }
)

enum class ConflictSeverity {
    MINOR,
    MODERATE,
    CRITICAL
}

enum class ResolutionStrategy {
    ACCEPT_LATEST,
    ACCEPT_FIREBASE,
    ACCEPT_LOCAL,
    MERGE,
    MANUAL_INTERVENTION
}

// Helper function
fun createTransaction(
    id: String = "tx1",
    amount: Double = 1000.0,
    type: String = "PAYMENT",
    status: String = "PENDING",
    timestamp: Long = System.currentTimeMillis(),
    notes: String = ""
): Map<String, Any> = mapOf(
    "id" to id,
    "amount" to amount,
    "type" to type,
    "status" to status,
    "timestamp" to timestamp,
    "notes" to notes
)
