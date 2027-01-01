package com.oyoplast.myoyobusinessapp.model

// Money representation in minor units (fils / halalas) to prevent float errors. 1 Rial = 100 units.
typealias Money = Long

fun Money.toFormattedMoney(): String {
    val rials = this / 100
    val fils = kotlin.math.abs(this % 100)
    return if (fils == 0L) "$rials ر.ي" else "${if (this < 0 && rials == 0L) "-" else ""}$rials.${fils.toString().padStart(2, '0')} ر.ي"
}

data class Product(
    val id: String,
    val name: String,
    val barcode: String,
    val buyPrice: Money,
    val sellPrice: Money,
    val stockQuantity: Double,
    val category: String,
    val unit: String,
    // Book value in minor currency units; assigned by the repository.
    val inventoryValue: Money = 0L,
    val description: String = "",
    val imageUrls: List<String> = emptyList(),
    val packageUnit: String = "باكت",
    val unitsPerPackage: Int = 1,
    val cartonUnit: String = "كرتون",
    val unitsPerCarton: Int = 1,
    val wholesalePrice: Money = sellPrice,
    val semiWholesalePrice: Money = sellPrice,
    val minimumStock: Double = 0.0,
    val published: Boolean = false,
    // Optional expiry timestamp (end of expiry day, Yemen time); null when not tracked.
    val expiryDate: Long? = null
)

/** OYO-ITEM-01: opening stock as typed in the product form (quantity + cost in the chosen unit). */
/** OYO-ITEM-01: one sub-unit price spread over its base units, rounded to the nearest fils. */
fun basePriceFromPack(packPrice: Money, unitsPerPack: Int): Money? {
    if (packPrice < 0L || unitsPerPack < 1 || packPrice > Long.MAX_VALUE - unitsPerPack / 2L) return null
    return (packPrice + unitsPerPack / 2L) / unitsPerPack
}

data class OpeningStock(
    val quantity: Double,
    val unitIsSub: Boolean = false,
    val unitCost: Money = 0L,
    val warehouseId: String = "MAIN",
    val date: Long? = null,
    val expiryDate: Long? = null
)

data class Contact(
    val id: String,
    val name: String,
    val phone: String,
    val type: ContactType,
    val balance: Money // Positive = they owe us (Customer) or we owe them (Supplier)
) {
    enum class ContactType { CUSTOMER, SUPPLIER }
}

data class InvoiceItem(
    val productId: String,
    val productName: String,
    val quantity: Double,
    val unitPrice: Money,
    val total: Money,
    // Historical cost assigned by the posting engine, not by the UI.
    val postedCost: Money? = null
)

data class Invoice(
    val id: String,
    val type: InvoiceType,
    val contactId: String?,
    val contactName: String?,
    val items: List<InvoiceItem>,
    val totalAmount: Money,
    val paidAmount: Money,
    val discount: Money,
    val timestamp: Long,
    val status: InvoiceStatus,
    /** OYO-TAX-01: VAT part already included in totalAmount. */
    val taxAmount: Money = 0L,
    /** OYO-INV-02 (B6): free note shown on the printed invoice. */
    val notes: String = "",
    /** OYO-INV-02 (B6): payment due date (epoch millis), null for cash or undated credit. */
    val dueDate: Long? = null,
    /** OYO-LIFECYCLE-01 (B6): why the document was cancelled; empty unless CANCELLED. */
    val cancelReason: String = "",
    /** OYO-LIFECYCLE-01 (B6): when the reversal was posted, null unless CANCELLED. */
    val cancelledAt: Long? = null,
    /** OYO-BRANCH-01 (B12): owning branch. Legacy documents and single-branch books use MAIN. */
    val branchId: String = "MAIN",
    /** OYO-COST-01 (B13): optional cost centre. Null means unassigned. */
    val costCenterId: String? = null,
    /** OYO-WH-01: warehouse the goods left from or arrived into. MAIN for legacy rows. */
    val warehouseId: String = "MAIN"
) {
    enum class InvoiceType { SALE, PURCHASE, SALE_RETURN, PURCHASE_RETURN }
    enum class InvoiceStatus { COMPLETED, CANCELLED }
}

data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val balance: Money
) {
    enum class AccountType { ASSET, LIABILITY, EQUITY, REVENUE, EXPENSE }
}

data class JournalLine(
    val accountId: String,
    val accountName: String,
    val debit: Money,
    val credit: Money
)

data class JournalEntry(
    val id: String,
    val timestamp: Long,
    val description: String,
    val lines: List<JournalLine>,
    /** OYO-CUR-01: currency the document was written in. Ledger lines stay in the book currency (YER). */
    val currency: String = "YER",
    /** Amount in [currency] when it is not the book currency; 0 = same as the lines total. */
    val originalAmount: Money = 0L
)

/** OYO-PAY-01 (B9): an employee and the pay terms that drive the monthly accrual. */
data class Employee(
    val id: String,
    val name: String,
    val phone: String = "",
    val baseSalary: Money = 0L,
    val allowances: Money = 0L,
    val deductions: Money = 0L,
    val active: Boolean = true
)

/** OYO-PAY-01 (B9): one accrued month for one employee. Gross is expensed when accrued,
 *  deductions stay a liability, and net is paid out of a fund later. */
data class PayrollRun(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val month: String,
    val gross: Money,
    val deductions: Money,
    val net: Money,
    val timestamp: Long,
    val paid: Boolean = false,
    val paidAt: Long = 0L
)

/** OYO-ASSET-01 (B10): a fixed asset at cost, depreciated straight-line by the month. */
data class FixedAsset(
    val id: String,
    val name: String,
    val cost: Money,
    val purchaseDate: Long,
    val lifeMonths: Int,
    val salvage: Money = 0L,
    val disposedAt: Long? = null,
    val proceeds: Money = 0L
) {
    val depreciable: Money get() = (cost - salvage).coerceAtLeast(0L)
    val monthly: Money get() = if (lifeMonths <= 0) 0L else depreciable / lifeMonths
}

/** OYO-AUDIT-02 (B15): who posted a journal entry. Kept beside the entry so the entry itself
 *  stays exactly what the engine compares. */
data class ActorMark(val entryId: String, val actor: String)

/** OYO-COST-01 (B13): a cost centre / activity that documents can be charged to. */
data class CostCenter(val id: String, val name: String)

/** OYO-QUOTE-01 (B13): an offer or purchase order. It becomes an invoice only on acceptance. */
data class Quote(
    val id: String,
    val purchase: Boolean,
    val contactId: String?,
    val contactName: String?,
    val items: List<InvoiceItem>,
    val totalAmount: Money,
    val notes: String,
    val timestamp: Long,
    val branchId: String = "MAIN",
    val acceptedAt: Long? = null,
    val cancelledReason: String = ""
)

/** OYO-CHAT-01: one assistant conversation, kept on the device for 30 days. */
data class ChatMessage(val at: Long, val fromUser: Boolean, val text: String)

data class ChatSession(val id: String, val title: String, val createdAt: Long, val updatedAt: Long,
    val messages: List<ChatMessage>)

/** OYO-BRANCH-01 (B12): an additional branch of the same business. MAIN is built in. */
data class Branch(val id: String, val name: String, val accountType: String = "business", val verified: Boolean = false)

/** OYO-BANK-01 (B11): a cheque is registered when received or issued, and only moves money
 *  when the bank clears it. A returned cheque leaves no trace in the ledger. */
data class Cheque(
    val id: String,
    val incoming: Boolean,
    val contactId: String? = null,
    val contactName: String? = null,
    val amount: Money,
    val number: String,
    val dueDate: Long,
    val bankAccount: String,
    val timestamp: Long,
    val clearedAt: Long? = null,
    val returnedAt: Long? = null,
    val returnReason: String = ""
) {
    val open: Boolean get() = clearedAt == null && returnedAt == null
}

/** OYO-BANK-01 (B11): book balance against the bank statement, explained by open cheques. */
data class BankReconciliation(
    val bankAccount: String,
    val bookBalance: Money,
    val statementBalance: Money,
    val pendingOutgoing: Money,
    val pendingIncoming: Money
) {
    val difference: Money get() = statementBalance - bookBalance
    val explainedByCheques: Money get() = pendingOutgoing - pendingIncoming
    val balanced: Boolean get() = difference == explainedByCheques
}

data class Voucher(
    val id: String,
    val type: VoucherType,
    val contactId: String?,
    val contactName: String?,
    val amount: Money,
    val timestamp: Long,
    val notes: String,
    /** OYO-BRANCH-01 (B12): owning branch. Legacy rows default to MAIN. */
    val branchId: String = "MAIN",
    /** OYO-COST-01 (B13): optional cost centre. Null means unassigned. */
    val costCenterId: String? = null
) {
    enum class VoucherType { RECEIPT, PAYMENT }
}

data class StoreOrderLine(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: Money,
    val total: Money
)

data class StoreOrder(
    val id: String,
    val customerName: String,
    val customerPhone: String,
    val lines: List<StoreOrderLine>,
    val totalAmount: Money,
    val timestamp: Long,
    val note: String = "",
    val status: Status = Status.PENDING,
    val invoiceId: String? = null
) {
    enum class Status { PENDING, COMPLETED, DELIVERED, REJECTED, CANCELLED }
}

// Locations within one legal entity. Quantity is measured in thousandths of the base unit.
data class Warehouse(val id: String, val name: String)
data class StockTransfer(val id: String, val productId: String, val fromId: String, val toId: String,
    val quantityMilli: Long, val timestamp: Long, val reason: String)


