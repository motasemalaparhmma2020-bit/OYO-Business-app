package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import kotlin.time.Clock
import kotlin.math.roundToLong
import kotlin.math.abs
import com.oyoplast.myoyobusinessapp.model.*

@OptIn(kotlin.time.ExperimentalTime::class)
class BusinessRepository(private val storage: BusinessStore? = null) {
    private val ledgerState = androidx.compose.runtime.mutableStateOf(AccountingEngine())
    private var ledger: AccountingEngine
        get() = ledgerState.value
        set(value) { ledgerState.value = value }
    val accountingEngine: com.oyoplast.myoyobusinessapp.engine.LedgerReadView get() = ledger

    private val productRows = mutableStateListOf<Product>()
    private val contactRows = mutableStateListOf<Contact>()
    private val invoiceRows = mutableStateListOf<Invoice>()
    private val voucherRows = mutableStateListOf<Voucher>()
    val products: List<Product> get() = productRows
    val contacts: List<Contact> get() = contactRows
    val invoices: List<Invoice> get() = invoiceRows
    val vouchers: List<Voucher> get() = voucherRows

    var closedThrough by androidx.compose.runtime.mutableStateOf(-1L)
        private set

    private var persisted: String? = storage?.load()

    init {
        persisted?.let { install(BusinessSnapshotCodec.decode(it)) }
    }

    private fun snapshot() = BusinessSnapshot(products.toList(), contacts.toList(), invoices.toList(),
        vouchers.toList(), ledger.getJournalEntries(), closedThrough)

    private fun install(state: BusinessSnapshot) {
        val restored = AccountingEngine()
        require(state.journal.isEmpty() || restored.postEntries(state.journal)) { "Invalid saved journal" }
        val accounts = restored.getAccounts().associateBy { it.id }
        fun balance(id: String) = accounts.getValue(id).balance
        require(state.products.map { it.id }.distinct().size == state.products.size)
        require(state.contacts.map { it.id }.distinct().size == state.contacts.size)
        require(state.invoices.map { it.id }.distinct().size == state.invoices.size)
        require(state.vouchers.map { it.id }.distinct().size == state.vouchers.size)
        require(state.closedThrough >= -1L)
        require(state.invoices.all { invoice -> invoice.items.all { it.postedCost == null || it.postedCost >= 0L } })
        require(state.products.all { it.inventoryValue >= 0 && units(it.stockQuantity) != null })
        require(state.contacts.all { it.balance >= 0 })
        require(state.products.fold(0L) { acc, p -> checkedAdd(acc, p.inventoryValue) } ==
            balance(AccountingEngine.ACC_INVENTORY)) { "Inventory does not reconcile" }
        for ((type, account) in listOf(Contact.ContactType.CUSTOMER to AccountingEngine.ACC_CUSTOMERS,
            Contact.ContactType.SUPPLIER to AccountingEngine.ACC_SUPPLIERS)) {
            require(state.contacts.filter { it.type == type }.fold(0L) { acc, c -> checkedAdd(acc, c.balance) } ==
                balance(account)) { "Contact balances do not reconcile" }
        }
        publish(state, restored)
    }

    private fun publish(state: BusinessSnapshot, restored: AccountingEngine) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            productRows.clear(); productRows.addAll(state.products)
            contactRows.clear(); contactRows.addAll(state.contacts)
            invoiceRows.clear(); invoiceRows.addAll(state.invoices)
            voucherRows.clear(); voucherRows.addAll(state.vouchers)
            ledger = restored
            closedThrough = state.closedThrough
        }
    }

    // The staged repository cannot change visible data. Publish only after durable save.
    // This initial snapshot store is intended for a single writer; no remote sync yet.
    private fun transact(action: BusinessRepository.() -> Boolean): Boolean {
        val store = storage
        val before = snapshot()
        val staged = BusinessRepository()
        return try {
            staged.install(before)
            if (!staged.action()) return false
            val state = staged.snapshot()
            if (state.closedThrough < before.closedThrough ||
                state.journal.take(before.journal.size) != before.journal ||
                state.journal.drop(before.journal.size).any { it.timestamp <= before.closedThrough }) return false
            staged.install(state) // Reconcile subledgers before publishing or saving.
            if (store != null) {
                val next = BusinessSnapshotCodec.encode(state)
                if (!store.compareAndSet(persisted, next)) return false
                persisted = next
            }
            publish(state, staged.ledger)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Plaintext, versioned business data only. Do not send to logs or external services. */
    fun exportBusinessBackup(): String = BusinessSnapshotCodec.encode(snapshot())

    /**
     * Restore is intentionally limited to an empty durable repository.
     * Existing data cannot be replaced; stale writers and invalid snapshots are rejected.
     * A full replacement/merge workflow requires explicit confirmation and separate backups.
     */
    fun restoreBusinessBackupIntoEmpty(payload: String): Boolean {
        val store = storage ?: return false
        if (products.isNotEmpty() || contacts.isNotEmpty() || invoices.isNotEmpty() ||
            vouchers.isNotEmpty() || ledger.getJournalEntries().isNotEmpty() || closedThrough >= 0L) return false
        val staged = BusinessRepository()
        return try {
            val state = BusinessSnapshotCodec.decode(payload)
            staged.install(state)
            val encoded = BusinessSnapshotCodec.encode(state)
            if (!store.compareAndSet(persisted, encoded)) return false
            persisted = encoded
            publish(state, staged.ledger)
            true
        } catch (_: Exception) {
            false
        }
    }

    // Quantities are validated to 3 decimal places. All book values are Long.
    // Bound intermediate multiplication; reject oversized transactions instead of wrapping.
    private fun units(quantity: Double): Long? {
        if (!quantity.isFinite() || quantity < 0 || quantity > 1_000_000_000.0) return null
        val scaled = quantity * 1000
        val rounded = scaled.roundToLong()
        return if (abs(scaled - rounded) <= 0.0001) rounded else null
    }

    private fun prorate(value: Long, part: Long, whole: Long): Long? {
        if (value < 0 || part < 0 || whole <= 0) return null
        if (part == whole) return value
        if (part != 0L && value > Long.MAX_VALUE / part) return null
        return value * part / whole
    }

    private fun openingEntry(id: String, account: String, amount: Long, debit: Boolean): Boolean {
        if (amount == 0L) return true
        val lines = if (debit) listOf(
            JournalLine(account, "", amount, 0L),
            JournalLine(AccountingEngine.ACC_CAPITAL, "", 0L, amount)
        ) else listOf(
            JournalLine(AccountingEngine.ACC_CAPITAL, "", amount, 0L),
            JournalLine(account, "", 0L, amount)
        )
        return ledger.postEntry(JournalEntry(id, Clock.System.now().toEpochMilliseconds(), "رصيد افتتاحي", lines))
    }

    fun addProduct(product: Product): Boolean = transact { addProductInternal(product) }

    private fun addProductInternal(product: Product): Boolean {
        if (product.id.isBlank() || product.name.isBlank() || product.buyPrice < 0L || product.sellPrice <= 0L ||
            products.any { it.id == product.id || (product.barcode.isNotBlank() && it.barcode == product.barcode) }) return false
        val quantity = units(product.stockQuantity) ?: return false
        val value = prorate(product.buyPrice, quantity, 1000L) ?: return false
        if (quantity > 0L && value == 0L) return false
        if (!openingEntry("OPEN-P-" + product.id, AccountingEngine.ACC_INVENTORY, value, true)) return false
        productRows.add(product.copy(stockQuantity = quantity / 1000.0, inventoryValue = value))
        return true
    }

    // Metadata edits never alter cost, stock quantity, or historical invoice lines.
    fun editProduct(id: String, name: String, barcode: String, sellPrice: Money, category: String): Boolean =
        transact {
            val index = products.indexOfFirst { it.id == id }
            if (index < 0 || name.isBlank() || sellPrice <= 0L ||
                products.any { it.id != id && barcode.isNotBlank() && it.barcode == barcode }) false
            else {
                productRows[index] = products[index].copy(name = name.trim(), barcode = barcode.trim(),
                    sellPrice = sellPrice, category = category.trim().ifBlank { "عام" })
                true
            }
        }

    fun addContact(contact: Contact): Boolean = transact { addContactInternal(contact) }

    private fun addContactInternal(contact: Contact): Boolean {
        if (contact.id.isBlank() || contact.name.isBlank() || contact.balance < 0L || contacts.any { it.id == contact.id }) return false
        val customer = contact.type == Contact.ContactType.CUSTOMER
        val account = if (customer) AccountingEngine.ACC_CUSTOMERS else AccountingEngine.ACC_SUPPLIERS
        if (!openingEntry("OPEN-C-" + contact.id, account, contact.balance, customer)) return false
        contactRows.add(contact)
        return true
    }

    private fun validTotal(items: List<InvoiceItem>): Long? {
        if (items.isEmpty() || items.map { it.productId }.distinct().size != items.size) return null
        var total = 0L
        for (item in items) {
            if (!item.quantity.isFinite() || item.quantity <= 0.0 || item.unitPrice <= 0L || item.total <= 0L) return null
            val quantity = units(item.quantity) ?: return null
            val computed = prorate(item.unitPrice, quantity, 1000L) ?: return null
            if (computed != item.total) return null
            try { total = checkedAdd(total, item.total) } catch (_: ArithmeticException) { return null }
        }
        return total
    }

    fun processSale(contactId: String?, contactName: String?, items: List<InvoiceItem>, paidAmount: Money, discount: Money, funds: FundsAccount = FundsAccount.CASH): Boolean = transact { processSaleInternal(contactId, contactName, items, paidAmount, discount, funds) }

    private fun processSaleInternal(contactId: String?, contactName: String?, items: List<InvoiceItem>, paidAmount: Money, discount: Money, funds: FundsAccount): Boolean {
        val totalWithoutDiscount = validTotal(items) ?: return false
        if (discount < 0L || discount >= totalWithoutDiscount) return false
        val total = totalWithoutDiscount - discount
        if (paidAmount < 0L || paidAmount > total) return false
        val customer = contactId?.let { id -> contacts.find { it.id == id && it.type == Contact.ContactType.CUSTOMER } }
        if ((contactId != null && customer == null) || (paidAmount < total && customer == null)) return false
        val newBalance = try { customer?.let { checkedAdd(it.balance, total - paidAmount) } } catch (_: ArithmeticException) { return false }
        val invoiceId = "INV-${1000 + invoices.size + 1}"
        val timestamp = Clock.System.now().toEpochMilliseconds()

        for (item in items) {
            val p = products.find { it.id == item.productId }
            if (p == null || p.buyPrice < 0L) return false
        }

        var totalCost: Money = 0L
        val historicalCosts = mutableMapOf<String, Money>()
        val changedProducts = mutableMapOf<Int, Product>()
        for (item in items) {
            val index = products.indexOfFirst { it.id == item.productId }
            val p = products[index]
            val available = units(p.stockQuantity) ?: return false
            val sold = units(item.quantity) ?: return false
            if (sold <= 0L || sold > available) return false
            val cost = prorate(p.inventoryValue, sold, available) ?: return false
            try { totalCost = checkedAdd(totalCost, cost) } catch (_: ArithmeticException) { return false }
            historicalCosts[item.productId] = cost
            changedProducts[index] = p.copy(stockQuantity = (available - sold) / 1000.0, inventoryValue = p.inventoryValue - cost)
        }

        val lines = mutableListOf<JournalLine>()
        if (paidAmount > 0L) {
            lines.add(JournalLine(funds.accountId, funds.title, paidAmount, 0L))
        }
        val remaining = total - paidAmount
        if (remaining > 0L && contactId != null) {
            lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", remaining, 0L))
        }
        lines.add(JournalLine(AccountingEngine.ACC_SALES, "إيرادات المبيعات", 0L, total))

        val cogsLines = listOf(
            JournalLine(AccountingEngine.ACC_PURCHASES, "تكلفة البضاعة المباعة", totalCost, 0L),
            JournalLine(AccountingEngine.ACC_INVENTORY, "المخزون والبضائع", 0L, totalCost)
        )

        val entry = JournalEntry(
            id = "JE-$invoiceId",
            timestamp = timestamp,
            description = "فاتورة مبيعات رقم $invoiceId",
            lines = lines
        )

        val batch = if (totalCost > 0L) listOf(entry, JournalEntry("JE-COGS-$invoiceId", timestamp, "إثبات تكلفة مبيعات $invoiceId", cogsLines)) else listOf(entry)
        val success = ledger.postEntries(batch)
        if (success) {
            if (customer != null && newBalance != null) contactRows[contacts.indexOf(customer)] = customer.copy(balance = newBalance)
            for ((index, product) in changedProducts) productRows[index] = product
            invoiceRows.add(
                Invoice(
                    id = invoiceId,
                    type = Invoice.InvoiceType.SALE,
                    contactId = contactId,
                    contactName = contactName ?: "عميل نقدي",
                    items = items.map { it.copy(postedCost = historicalCosts.getValue(it.productId)) },
                    totalAmount = total,
                    paidAmount = paidAmount,
                    discount = discount,
                    timestamp = timestamp,
                    status = Invoice.InvoiceStatus.COMPLETED
                )
            )
            return true
        }
        return false
    }

    fun processPurchase(supplierId: String, supplierName: String, items: List<InvoiceItem>, paidAmount: Money, funds: FundsAccount = FundsAccount.CASH): Boolean = transact { processPurchaseInternal(supplierId, supplierName, items, paidAmount, funds) }

    private fun processPurchaseInternal(supplierId: String, supplierName: String, items: List<InvoiceItem>, paidAmount: Money, funds: FundsAccount): Boolean {
        val total = validTotal(items) ?: return false
        if (paidAmount < 0L || paidAmount > total) return false
        if (paidAmount > 0L && paidAmount > fundsBalance(funds)) return false
        val supplier = contacts.find { it.id == supplierId && it.type == Contact.ContactType.SUPPLIER } ?: return false
        val newBalance = try { checkedAdd(supplier.balance, total - paidAmount) } catch (_: ArithmeticException) { return false }
        val changedProducts = mutableMapOf<Int, Product>()
        for (item in items) {
            val index = products.indexOfFirst { it.id == item.productId }
            if (index < 0) return false
            val product = products[index]
            val oldQuantity = units(product.stockQuantity) ?: return false
            val received = units(item.quantity) ?: return false
            val newQuantity = oldQuantity + received
            if (newQuantity <= 0L || newQuantity > 1_000_000_000_000L) return false
            val value = try { checkedAdd(product.inventoryValue, item.total) } catch (_: ArithmeticException) { return false }
            val average = prorate(value, 1000L, newQuantity) ?: return false
            changedProducts[index] = product.copy(
                stockQuantity = newQuantity / 1000.0,
                buyPrice = average,
                inventoryValue = value
            )
        }
        val invoiceId = "PUR-${1000 + invoices.size + 1}"
        val timestamp = Clock.System.now().toEpochMilliseconds()

        val lines = mutableListOf<JournalLine>()
        lines.add(JournalLine(AccountingEngine.ACC_INVENTORY, "المخزون والبضائع", total, 0L))

        if (paidAmount > 0L) {
            lines.add(JournalLine(funds.accountId, funds.title, 0L, paidAmount))
        }
        val remaining = total - paidAmount
        if (remaining > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", 0L, remaining))
        }

        val entry = JournalEntry(
            id = "JE-$invoiceId",
            timestamp = timestamp,
            description = "فاتورة مشريات رقم $invoiceId",
            lines = lines
        )

        val success = ledger.postEntry(entry)
        if (success) {
            contactRows[contacts.indexOf(supplier)] = supplier.copy(balance = newBalance)
            for ((index, product) in changedProducts) productRows[index] = product
            invoiceRows.add(
                Invoice(
                    id = invoiceId,
                    type = Invoice.InvoiceType.PURCHASE,
                    contactId = supplierId,
                    contactName = supplierName,
                    items = items.map { it.copy(postedCost = it.total) },
                    totalAmount = total,
                    paidAmount = paidAmount,
                    discount = 0L,
                    timestamp = timestamp,
                    status = Invoice.InvoiceStatus.COMPLETED
                )
            )
            return true
        }
        return false
    }

    /** Monotonic posting lock, not a year-end transfer of profit to retained earnings. */
    fun lockPeriodThrough(cutoffMillis: Long): Boolean = transact {
        if (cutoffMillis < 0L || cutoffMillis <= closedThrough ||
            cutoffMillis >= Clock.System.now().toEpochMilliseconds()) false
        else { closedThrough = cutoffMillis; true }
    }

    fun isFullyReturned(invoiceId: String): Boolean = invoices.any { it.id == "RET-" + invoiceId }

    /**
     * Full reversal only. Refund the original paid amount to/from its original funds
     * account. Unallocated later settlements are deliberately not guessed.
     */
    fun returnInvoice(invoiceId: String): Boolean = transact {
        returnInvoiceInternal(invoiceId)
    }

    private fun returnInvoiceInternal(invoiceId: String): Boolean {
        val original = invoices.find { it.id == invoiceId } ?: return false
        if (original.type != Invoice.InvoiceType.SALE && original.type != Invoice.InvoiceType.PURCHASE) return false
        if (original.status != Invoice.InvoiceStatus.COMPLETED || isFullyReturned(invoiceId)) return false
        if (original.timestamp <= closedThrough) return false
        val sale = original.type == Invoice.InvoiceType.SALE
        val journal = ledger.getJournalEntries()
        val originalEntryIndex = journal.indexOfFirst { it.id == "JE-" + invoiceId }
        if (originalEntryIndex < 0) return false
        val originalEntry = journal[originalEntryIndex]
        val costEntry = journal.find { it.id == "JE-COGS-" + invoiceId }
        val originalCost = costEntry?.lines?.filter { it.accountId == AccountingEngine.ACC_PURCHASES }
            ?.fold(0L) { sum, line -> checkedAdd(sum, line.debit) } ?: 0L
        val debt = original.totalAmount - original.paidAmount
        val contact = original.contactId?.let { id -> contacts.find { it.id == id } ?: return false }
        if (contact != null && debt > 0L) {
            val laterIds = journal.drop(originalEntryIndex + 1).map { it.id }.toSet()
            if (vouchers.any { it.contactId == contact.id && "JE-VCH-" + it.id in laterIds }) return false
            if (contact.balance < debt) return false
        } else if (debt > 0L) return false
        if (sale && original.paidAmount > 0L) {
            val funds = FundsAccount.entries.singleOrNull { a ->
                originalEntry.lines.any { it.accountId == a.accountId && it.debit == original.paidAmount }
            } ?: return false
            if (fundsBalance(funds) < original.paidAmount) return false
        }
        val changed = mutableMapOf<Int, Product>()
        var restoredCost = 0L
        for (item in original.items) {
            val index = products.indexOfFirst { it.id == item.productId }
            if (index < 0 || changed.containsKey(index)) return false
            val product = products[index]
            val current = units(product.stockQuantity) ?: return false
            val quantity = units(item.quantity) ?: return false
            if (quantity <= 0L) return false
            val cost = if (!sale) item.total else item.postedCost
                ?: if (original.items.size == 1) originalCost else return false
            if (cost < 0L) return false
            val nextQuantity: Long
            val nextValue: Long
            if (sale) {
                nextQuantity = current + quantity
                if (nextQuantity > 1_000_000_000_000L) return false
                nextValue = checkedAdd(product.inventoryValue, cost)
                restoredCost = checkedAdd(restoredCost, cost)
            } else {
                if (quantity > current) return false
                // Until purchase-price variance posting is implemented, do not
                // reverse a purchase at a different current carrying cost.
                if (prorate(product.inventoryValue, quantity, current) != cost) return false
                nextQuantity = current - quantity
                nextValue = product.inventoryValue - cost
            }
            val average = if (nextQuantity == 0L) product.buyPrice
                else prorate(nextValue, 1000L, nextQuantity) ?: return false
            changed[index] = product.copy(stockQuantity = nextQuantity / 1000.0,
                inventoryValue = nextValue, buyPrice = average)
        }
        if (sale && restoredCost != originalCost) return false
        val id = "RET-" + invoiceId
        val timestamp = Clock.System.now().toEpochMilliseconds()
        fun reverse(entry: JournalEntry, suffix: String) = JournalEntry(
            "JE-" + id + suffix, timestamp, "مرتجع كامل للفاتورة " + invoiceId,
            entry.lines.map { it.copy(debit = it.credit, credit = it.debit) })
        val entries = listOf(reverse(originalEntry, "")) +
            (if (sale && costEntry != null) listOf(reverse(costEntry, "-COGS")) else emptyList())
        if (!ledger.postEntries(entries)) return false
        changed.forEach { (index, product) -> productRows[index] = product }
        if (contact != null && debt > 0L) contactRows[contacts.indexOf(contact)] = contact.copy(balance = contact.balance - debt)
        invoiceRows.add(original.copy(id = id, type = if (sale) Invoice.InvoiceType.SALE_RETURN
            else Invoice.InvoiceType.PURCHASE_RETURN, timestamp = timestamp))
        return true
    }

    /** Single-location stock count; reconcile at carrying cost, never rewrite an invoice. */
    fun adjustStockCount(requestId: String, productId: String, expectedQuantity: Double,
                         countedQuantity: Double, reason: String): Boolean = transact {
        if (requestId.isBlank() || requestId.length > 100 || reason.isBlank() || reason.length > 240) return@transact false
        val index = products.indexOfFirst { it.id == productId }
        if (index < 0) return@transact false
        val product = products[index]
        val old = units(product.stockQuantity) ?: return@transact false
        val expected = units(expectedQuantity) ?: return@transact false
        val counted = units(countedQuantity) ?: return@transact false
        if (old != expected || old == counted) return@transact false
        val increase = counted > old
        val difference = if (increase) counted - old else old - counted
        val value = (if (old == 0L) prorate(product.buyPrice, difference, 1000L)
            else prorate(product.inventoryValue, difference, old)) ?: return@transact false
        if (value <= 0L) return@transact false
        val newValue = if (increase) checkedAdd(product.inventoryValue, value) else product.inventoryValue - value
        val average = if (counted == 0L) product.buyPrice else prorate(newValue, 1000L, counted) ?: return@transact false
        val debit = if (increase) AccountingEngine.ACC_INVENTORY else AccountingEngine.ACC_EXPENSES
        val credit = if (increase) AccountingEngine.ACC_OTHER_INCOME else AccountingEngine.ACC_INVENTORY
        val description = "تسوية جرد: " + product.id + " — " + product.name +
            " (" + expectedQuantity + " إلى " + countedQuantity + ") — " + reason.trim()
        if (!ledger.postEntry(JournalEntry("COUNT-" + requestId, Clock.System.now().toEpochMilliseconds(),
                description, listOf(JournalLine(debit, "", value, 0L), JournalLine(credit, "", 0L, value))))) return@transact false
        productRows[index] = product.copy(stockQuantity = counted / 1000.0, inventoryValue = newValue, buyPrice = average)
        true
    }

    enum class FundsAccount(val accountId: String, val title: String) {
        CASH(AccountingEngine.ACC_CASH, "الصندوق الرئيسي"),
        WALLET(AccountingEngine.ACC_WALLET, "المحفظة الإلكترونية"),
        BANK(AccountingEngine.ACC_BANK, "الحساب البنكي")
    }

    fun fundsBalance(account: FundsAccount): Money =
        accountingEngine.getAccounts().single { it.id == account.accountId }.balance

    val cashBalance: Money get() = fundsBalance(FundsAccount.CASH)

    fun fundsJournal(account: FundsAccount): List<JournalEntry> =
        accountingEngine.getJournalEntries().filter { entry ->
            entry.lines.any { it.accountId == account.accountId }
        }

    fun cashJournal(): List<JournalEntry> = fundsJournal(FundsAccount.CASH)

    enum class CashKind { CAPITAL_DEPOSIT, OTHER_INCOME, EXPENSE, OWNER_WITHDRAWAL }

    fun postCash(requestId: String, kind: CashKind, amount: Money, note: String): Boolean =
        postFunds(requestId, FundsAccount.CASH, kind, amount, note)

    // This records a financial movement; it never calls a bank or wallet provider.
    fun postFunds(requestId: String, account: FundsAccount, kind: CashKind, amount: Money, note: String): Boolean =
        transact {
            if (!validFundsRequest(requestId, amount, note)) false
            else {
                val outgoing = kind == CashKind.EXPENSE || kind == CashKind.OWNER_WITHDRAWAL
                if (outgoing && amount > fundsBalance(account)) false
                else {
                    val counterpart = when (kind) {
                        CashKind.CAPITAL_DEPOSIT, CashKind.OWNER_WITHDRAWAL -> AccountingEngine.ACC_CAPITAL
                        CashKind.OTHER_INCOME -> AccountingEngine.ACC_OTHER_INCOME
                        CashKind.EXPENSE -> AccountingEngine.ACC_EXPENSES
                    }
                    val title = when (kind) {
                        CashKind.CAPITAL_DEPOSIT -> "إيداع رأس مال"
                        CashKind.OTHER_INCOME -> "إيراد آخر"
                        CashKind.EXPENSE -> "مصروف تشغيلي"
                        CashKind.OWNER_WITHDRAWAL -> "مسحوبات المالك"
                    }
                    val debit = if (outgoing) counterpart else account.accountId
                    val credit = if (outgoing) account.accountId else counterpart
                    postFundsEntry("CASH-" + requestId, title + " — " + note.trim(),
                        debit, credit, amount)
                }
            }
        }

    // One balanced entry, one durable commit. No revenue or expense is recognized.
    fun transferFunds(requestId: String, from: FundsAccount, to: FundsAccount,
                      amount: Money, note: String): Boolean = transact {
        if (!validFundsRequest(requestId, amount, note) || from == to || amount > fundsBalance(from)) false
        else postFundsEntry("TRF-" + requestId,
            "تحويل داخلي: " + from.title + " إلى " + to.title + " — " + note.trim(),
            to.accountId, from.accountId, amount)
    }

    private fun validFundsRequest(requestId: String, amount: Money, note: String): Boolean =
        requestId.isNotBlank() && requestId.length <= 100 && amount > 0L &&
            note.isNotBlank() && note.length <= 240

    private fun postFundsEntry(id: String, description: String, debit: String, credit: String, amount: Money): Boolean {
        val posted = ledger.postEntry(JournalEntry(id, Clock.System.now().toEpochMilliseconds(),
            description, listOf(JournalLine(debit, "", amount, 0L), JournalLine(credit, "", 0L, amount))))
        if (posted) {
            val refreshed = AccountingEngine()
            check(refreshed.postEntries(ledger.getJournalEntries()))
            ledger = refreshed
        }
        return posted
    }

    fun addVoucher(voucher: Voucher, funds: FundsAccount = FundsAccount.CASH): Boolean = transact { addVoucherInternal(voucher, funds) }

    private fun addVoucherInternal(voucher: Voucher, funds: FundsAccount): Boolean {
        if (voucher.id.isBlank() || vouchers.any { it.id == voucher.id } || voucher.amount <= 0L) return false
        val expectedType = if (voucher.type == Voucher.VoucherType.RECEIPT) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
        val contact = contacts.find { it.id == voucher.contactId && it.type == expectedType } ?: return false
        if (voucher.amount > contact.balance) return false
        if (voucher.type == Voucher.VoucherType.PAYMENT && voucher.amount > fundsBalance(funds)) return false
        val timestamp = Clock.System.now().toEpochMilliseconds()
        val entryId = "VCH-${voucher.id}"
        val lines = mutableListOf<JournalLine>()

        if (voucher.type == Voucher.VoucherType.RECEIPT) {
            lines.add(JournalLine(funds.accountId, funds.title, voucher.amount, 0L))
            if (voucher.contactId != null) {
                lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", 0L, voucher.amount))
            }
        } else {
            if (voucher.contactId != null) {
                lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", voucher.amount, 0L))
            }
            lines.add(JournalLine(funds.accountId, funds.title, 0L, voucher.amount))
        }

        val entry = JournalEntry(
            id = "JE-$entryId",
            timestamp = timestamp,
            description = voucher.notes.ifBlank { if (voucher.type == Voucher.VoucherType.RECEIPT) "سند قبض" else "سند صرف" },
            lines = lines
        )

        val success = ledger.postEntry(entry)
        if (success) {
            contactRows[contacts.indexOf(contact)] = contact.copy(balance = contact.balance - voucher.amount)
            voucherRows.add(voucher.copy(timestamp = timestamp))
            return true
        }
        return false
    }
}
