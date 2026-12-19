package com.oyoplast.myoyobusinessapp.firebase

import kotlinx.coroutines.test.runTest
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * Unit tests for LedgerReconciliationService
 * Tests balance recalculation, discrepancy detection, health scoring
 */
class LedgerReconciliationServiceTest {
    
    private lateinit var reconciliationService: LedgerReconciliationService
    
    fun setup() {
        reconciliationService = LedgerReconciliationService()
    }
    
    @Test
    fun testBalanceRecalculation() {
        // Arrange
        val transactions = listOf(
            ReconcileTxn(id = "tx1", amount = "1000.00", type = "CREDIT"),
            ReconcileTxn(id = "tx2", amount = "500.00", type = "DEBIT"),
            ReconcileTxn(id = "tx3", amount = "250.00", type = "CREDIT")
        )
        val ledger = LedgerSnapshot(
            balance = "0.00",  // Will be recalculated
            pendingAmount = "0.00",
            rejectedAmount = "0.00"
        )
        
        // Act
        val recalculated = reconciliationService.recalculateBalance(transactions, ledger)
        
        // Assert
        assertEquals("750.00", recalculated.balance)  // 1000 - 500 + 250
        assertEquals("0.00", recalculated.rejectedAmount)
    }
    
    @Test
    fun testBalanceCalculationWithPending() {
        // Arrange
        val transactions = listOf(
            ReconcileTxn(id = "tx1", amount = "1000.00", type = "CREDIT", status = "COMPLETED"),
            ReconcileTxn(id = "tx2", amount = "500.00", type = "DEBIT", status = "PENDING"),
            ReconcileTxn(id = "tx3", amount = "250.00", type = "CREDIT", status = "COMPLETED")
        )
        
        // Act
        val result = reconciliationService.recalculateBalanceWithStatus(transactions)
        
        // Assert
        assertEquals("750.00", result.confirmedBalance)  // Only completed
        assertEquals("500.00", result.pendingAmount)  // Pending transactions
        assertEquals("1250.00", result.totalBalance)  // Including pending
    }
    
    @Test
    fun testBalanceCalculationWithRejected() {
        // Arrange
        val transactions = listOf(
            ReconcileTxn(id = "tx1", amount = "1000.00", type = "CREDIT", status = "COMPLETED"),
            ReconcileTxn(id = "tx2", amount = "300.00", type = "DEBIT", status = "REJECTED"),
            ReconcileTxn(id = "tx3", amount = "250.00", type = "CREDIT", status = "COMPLETED")
        )
        
        // Act
        val result = reconciliationService.recalculateBalanceWithStatus(transactions)
        
        // Assert
        assertEquals("1250.00", result.confirmedBalance)  // Rejected not included
        assertEquals("0.00", result.pendingAmount)
        assertEquals("300.00", result.rejectedAmount)
    }
    
    @Test
    fun testDiscrepancyDetection() {
        // Arrange
        val recordedBalance = "1500.00"
        val calculatedBalance = "1200.00"  // Discrepancy of 300
        
        // Act
        val discrepancy = reconciliationService.detectDiscrepancy(recordedBalance, calculatedBalance)
        
        // Assert
        assertTrue(discrepancy.hasDiscrepancy)
        assertEquals("300.00", discrepancy.amount)
        assertEquals(DiscrepancyType.BALANCE_MISMATCH, discrepancy.type)
    }
    
    @Test
    fun testMultipleDiscrepancyDetection() {
        // Arrange
        val transactions = listOf(
            ReconcileTxn(id = "tx1", amount = "1000.00", type = "CREDIT"),
            ReconcileTxn(id = "tx2", amount = "500.00", type = "DEBIT"),
            ReconcileTxn(id = "tx3", amount = "250.00", type = "CREDIT")
        )
        val ledger = LedgerSnapshot(
            balance = "1500.00",  // Wrong
            pendingAmount = "1000.00",  // Wrong (should be 0)
            rejectedAmount = "100.00"  // Wrong (should be 0)
        )
        
        // Act
        val discrepancies = reconciliationService.detectMultipleDiscrepancies(transactions, ledger)
        
        // Assert
        assertTrue(discrepancies.isNotEmpty())
        assertTrue(discrepancies.any { it.type == DiscrepancyType.BALANCE_MISMATCH })
        assertTrue(discrepancies.any { it.type == DiscrepancyType.PENDING_AMOUNT_MISMATCH })
    }
    
    @Test
    fun testNoDiscrepancy() {
        // Arrange
        val recordedBalance = "1500.00"
        val calculatedBalance = "1500.00"
        
        // Act
        val discrepancy = reconciliationService.detectDiscrepancy(recordedBalance, calculatedBalance)
        
        // Assert
        assertFalse(discrepancy.hasDiscrepancy)
        assertEquals("0.00", discrepancy.amount)
    }
    
    @Test
    fun testAutomaticDiscrepancyCorrection() {
        // Arrange
        val wrongLedger = LedgerSnapshot(
            balance = "1500.00",
            pendingAmount = "500.00",
            rejectedAmount = "200.00"
        )
        val transactions = listOf(
            ReconcileTxn(id = "tx1", amount = "1000.00", type = "CREDIT"),
            ReconcileTxn(id = "tx2", amount = "500.00", type = "DEBIT"),
            ReconcileTxn(id = "tx3", amount = "250.00", type = "CREDIT")
        )
        
        // Act
        val corrected = reconciliationService.correctDiscrepancies(wrongLedger, transactions)
        
        // Assert
        assertEquals("750.00", corrected.balance)
        assertEquals("0.00", corrected.pendingAmount)
        assertEquals("0.00", corrected.rejectedAmount)
    }
    
    @Test
    fun testHealthScoringHealthy() {
        // Arrange
        val healthData = HealthMetrics(
            hasDiscrepancy = false,
            discrepancyPercentage = 0.0,
            pendingTransactionCount = 0,
            rejectedTransactionCount = 0,
            daysWithoutReconciliation = 0
        )
        
        // Act
        val score = reconciliationService.calculateHealthScore(healthData)
        
        // Assert
        assertEquals(100, score)  // Perfect health
        assertEquals(AccountHealth.HEALTHY, reconciliationService.getHealthStatus(score))
    }
    
    @Test
    fun testHealthScoringMostlyOK() {
        // Arrange
        val healthData = HealthMetrics(
            hasDiscrepancy = false,
            discrepancyPercentage = 0.0,
            pendingTransactionCount = 2,
            rejectedTransactionCount = 1,
            daysWithoutReconciliation = 1
        )
        
        // Act
        val score = reconciliationService.calculateHealthScore(healthData)
        
        // Assert
        assertTrue(score in 60..90)
        assertEquals(AccountHealth.MOSTLY_OK, reconciliationService.getHealthStatus(score))
    }
    
    @Test
    fun testHealthScoringNeedsAttention() {
        // Arrange
        val healthData = HealthMetrics(
            hasDiscrepancy = true,
            discrepancyPercentage = 2.0,  // 2% discrepancy
            pendingTransactionCount = 5,
            rejectedTransactionCount = 3,
            daysWithoutReconciliation = 3
        )
        
        // Act
        val score = reconciliationService.calculateHealthScore(healthData)
        
        // Assert
        assertTrue(score in 30..60)
        assertEquals(AccountHealth.NEEDS_ATTENTION, reconciliationService.getHealthStatus(score))
    }
    
    @Test
    fun testHealthScoringCritical() {
        // Arrange
        val healthData = HealthMetrics(
            hasDiscrepancy = true,
            discrepancyPercentage = 10.0,  // 10% discrepancy
            pendingTransactionCount = 20,
            rejectedTransactionCount = 15,
            daysWithoutReconciliation = 7
        )
        
        // Act
        val score = reconciliationService.calculateHealthScore(healthData)
        
        // Assert
        assertTrue(score < 30)
        assertEquals(AccountHealth.CRITICAL, reconciliationService.getHealthStatus(score))
    }
    
    @Test
    fun testHealthAdvisoryGeneration() {
        // Arrange
        val healthData = HealthMetrics(
            hasDiscrepancy = true,
            discrepancyPercentage = 5.0,
            pendingTransactionCount = 10,
            rejectedTransactionCount = 5,
            daysWithoutReconciliation = 2
        )
        val score = 45  // Needs attention
        
        // Act
        val advisory = reconciliationService.generateAdvisory(score, healthData)
        
        // Assert
        assertTrue(advisory.isNotEmpty())
        assertTrue(advisory.any { it.contains("discrepancy") })
        assertTrue(advisory.any { it.contains("pending") })
    }
    
    @Test
    fun testTransactionVerification() {
        // Arrange
        val transaction = ReconcileTxn(
            id = "tx1",
            amount = "1000.00",
            type = "CREDIT",
            status = "COMPLETED",
            timestamp = System.currentTimeMillis()
        )
        val ledger = LedgerSnapshot(
            balance = "1000.00",
            pendingAmount = "0.00",
            rejectedAmount = "0.00"
        )
        
        // Act
        val isValid = reconciliationService.verifyTransaction(transaction, ledger)
        
        // Assert
        assertTrue(isValid)
    }
    
    @Test
    fun testTransactionVerificationFailure() {
        // Arrange
        val transaction = ReconcileTxn(
            id = "tx1",
            amount = "1000.00",
            type = "DEBIT",
            status = "COMPLETED"
        )
        val ledger = LedgerSnapshot(
            balance = "500.00",  // Not enough balance
            pendingAmount = "0.00",
            rejectedAmount = "0.00"
        )
        
        // Act
        val isValid = reconciliationService.verifyTransaction(transaction, ledger)
        
        // Assert
        assertFalse(isValid)
    }
    
    @Test
    fun testReconciliationHistory() {
        // Arrange
        val reconciliation1 = ReconciliationRecord(
            timestamp = System.currentTimeMillis(),
            previousBalance = "1000.00",
            newBalance = "1200.00",
            discrepanciesFound = 0,
            discrepanciesCorrected = 0
        )
        val reconciliation2 = ReconciliationRecord(
            timestamp = System.currentTimeMillis() + 1000,
            previousBalance = "1200.00",
            newBalance = "1250.00",
            discrepanciesFound = 1,
            discrepanciesCorrected = 1
        )
        
        // Act
        reconciliationService.recordReconciliation(reconciliation1)
        reconciliationService.recordReconciliation(reconciliation2)
        val history = reconciliationService.getReconciliationHistory(limit = 10)
        
        // Assert
        assertEquals(2, history.size)
        assertEquals("1250.00", history.first().newBalance)  // Most recent first
    }
    
    @Test
    fun testLargeScaleReconciliation() {
        // Arrange - 1000 transactions
        val transactions = (1..1000).map { i ->
            ReconcileTxn(
                id = "tx$i",
                amount = (100.00).toString(),
                type = if (i % 2 == 0) "CREDIT" else "DEBIT"
            )
        }
        val ledger = LedgerSnapshot(balance = "0.00")
        
        // Act
        val startTime = System.currentTimeMillis()
        val recalculated = reconciliationService.recalculateBalance(transactions, ledger)
        val duration = System.currentTimeMillis() - startTime
        
        // Assert
        assertEquals("0.00", recalculated.balance)  // 500 credits - 500 debits
        assertTrue(duration < 1000, "Reconciliation of 1000 transactions should complete in <1s")
    }
    
    @Test
    fun testConcurrentReconciliation() = runTest {
        // Arrange
        val ledgers = (1..10).map { i ->
            LedgerSnapshot(
                id = "ledger$i",
                balance = "1000.00"
            )
        }
        
        // Act
        val results = reconciliationService.reconcileMultipleLedgers(ledgers)
        
        // Assert
        assertEquals(10, results.size)
        assertTrue(results.all { it.isValid })
    }
    
    @Test
    fun testReconciliationWithMissingTransactions() {
        // Arrange
        val transactions = listOf(
            ReconcileTxn(id = "tx1", amount = "1000.00", type = "CREDIT"),
            ReconcileTxn(id = "tx3", amount = "250.00", type = "CREDIT")
            // tx2 is missing
        )
        
        // Act
        val result = reconciliationService.detectMissingTransactions(transactions)
        
        // Assert
        assertEquals(1, result.missingTransactionCount)
        assertEquals("tx2", result.missingIds.first())
    }
}

// Test data classes for reconciliation
data class ReconcileTxn(
    val id: String,
    val amount: String,
    val type: String,  // CREDIT or DEBIT
    val status: String = "COMPLETED",
    val timestamp: Long = System.currentTimeMillis()
)

data class LedgerSnapshot(
    val id: String = "main",
    val balance: String = "0.00",
    val pendingAmount: String = "0.00",
    val rejectedAmount: String = "0.00"
)

data class HealthMetrics(
    val hasDiscrepancy: Boolean,
    val discrepancyPercentage: Double,
    val pendingTransactionCount: Int,
    val rejectedTransactionCount: Int,
    val daysWithoutReconciliation: Int
)

enum class AccountHealth {
    HEALTHY,
    MOSTLY_OK,
    NEEDS_ATTENTION,
    CRITICAL
}

enum class DiscrepancyType {
    BALANCE_MISMATCH,
    PENDING_AMOUNT_MISMATCH,
    REJECTED_AMOUNT_MISMATCH,
    TRANSACTION_MISSING,
    TRANSACTION_DUPLICATE
}

data class DiscrepancyData(
    val hasDiscrepancy: Boolean,
    val amount: String,
    val type: DiscrepancyType
)

data class ReconciliationRecord(
    val timestamp: Long,
    val previousBalance: String,
    val newBalance: String,
    val discrepanciesFound: Int,
    val discrepanciesCorrected: Int
)

data class ReconciliationResult(
    val confirmedBalance: String = "0.00",
    val pendingAmount: String = "0.00",
    val totalBalance: String = "0.00",
    val rejectedAmount: String = "0.00"
)

data class MultiLedgerResult(
    val isValid: Boolean,
    val ledgerId: String,
    val balanceCorrection: String = "0.00"
)

data class MissingTransactionData(
    val missingTransactionCount: Int,
    val missingIds: List<String>
)
