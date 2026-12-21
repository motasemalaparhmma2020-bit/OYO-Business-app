// Location: shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/FirebaseModels.kt

import kotlinx.serialization.Serializable

@Serializable
data class FirebaseUser(
    val id: String = "",
    val phone: String = "",
    val name: String = "",
    val kind: UserKind = UserKind.PERSONAL,
    val profile: UserProfile = UserProfile(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

@Serializable
enum class UserKind {
    PERSONAL, SHOP, SUPPLIER
}

@Serializable
data class UserProfile(
    val avatar: String = "",
    val storeName: String = "",
    val address: String = "",
    val bio: String = ""
)

@Serializable
data class FirebaseTransaction(
    val id: String = "",
    val sender: TransactionParty = TransactionParty(),
    val receiver: TransactionParty = TransactionParty(),
    val type: TransactionType = TransactionType.TRANSFER,
    val amount: Long = 0,
    val currency: String = "YER",
    val status: TransactionStatus = TransactionStatus.PENDING,
    val items: List<TransactionItem> = emptyList(),
    val note: String = "",
    val createdAt: Long = 0,
    val approvedAt: Long? = null,
    val syncedAt: Long? = null,
    val version: Int = 1,
    val conflictResolved: Boolean = false
)

@Serializable
data class TransactionParty(
    val id: String = "",
    val phone: String = "",
    val name: String = ""
)

@Serializable
enum class TransactionType {
    PAY, RECEIVE, SALE, BUY, TRANSFER
}

@Serializable
enum class TransactionStatus {
    PENDING, APPROVED, REJECTED, SYNCED, CONFLICTED
}

@Serializable
data class TransactionItem(
    val name: String = "",
    val qty: Double = 0.0,
    val price: Long = 0,
    val discount: Long = 0,
    val free: Int = 0
)

@Serializable
data class FirebaseLedger(
    val userId: String = "",
    val accounts: Map<String, LedgerAccount> = emptyMap(),
    val transactions: List<String> = emptyList(),
    val lastUpdated: Long = 0
)

@Serializable
data class LedgerAccount(
    val userId: String = "",
    val balance: Long = 0,
    val pending: Long = 0,
    val lastSync: Long = 0
)

@Serializable
data class SyncQueueItem(
    val id: String = "",
    val transactionId: String = "",
    val status: SyncStatus = SyncStatus.PENDING,
    val retries: Int = 0,
    val createdAt: Long = 0,
    val error: String? = null
)

@Serializable
enum class SyncStatus {
    PENDING, IN_PROGRESS, COMPLETED, FAILED
}

@Serializable
data class ConflictResolution(
    val transactionId: String = "",
    val resolution: ResolutionStrategy = ResolutionStrategy.LAST_WRITE_WINS,
    val resolvedAt: Long = 0,
    val notes: String = ""
)

@Serializable
enum class ResolutionStrategy {
    LAST_WRITE_WINS,
    AVERAGE_AMOUNT,
    MANUAL_APPROVAL,
    AUTO_REJECT
}
