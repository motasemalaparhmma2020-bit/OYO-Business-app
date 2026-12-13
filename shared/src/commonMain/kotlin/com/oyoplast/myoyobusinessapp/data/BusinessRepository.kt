package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateListOf
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import kotlin.time.Clock
import kotlin.math.roundToLong
import kotlin.math.abs
import com.oyoplast.myoyobusinessapp.model.*

@OptIn(kotlin.time.ExperimentalTime::class)
class BusinessRepository {
    val accountingEngine = AccountingEngine()

    val products = mutableStateListOf<Product>()
    val contacts = mutableStateListOf<Contact>()
    val invoices = mutableStateListOf<Invoice>()
    val vouchers = mutableStateListOf<Voucher>()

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
        return accountingEngine.postEntry(JournalEntry(id, Clock.System.now().toEpochMilliseconds(), "رصيد افتتاحي", lines))
    }

    fun addProduct(product: Product): Boolean {
        if (product.id.isBlank() || product.name.isBlank() || product.buyPrice < 0L || product.sellPrice <= 0L ||
            products.any { it.id == product.id || (product.barcode.isNotBlank() && it.barcode == product.barcode) }) return false
        val quantity = units(product.stockQuantity) ?: return false
        val value = prorate(product.buyPrice, quantity, 1000L) ?: return false
        if (quantity > 0L && value == 0L) return false
        if (!openingEntry("OPEN-P-" + product.id, AccountingEngine.ACC_INVENTORY, value, true)) return false
        products.add(product.copy(stockQuantity = quantity / 1000.0, inventoryValue = value))
        return true
    }

    fun addContact(contact: Contact): Boolean {
        if (contact.id.isBlank() || contact.name.isBlank() || contact.balance < 0L || contacts.any { it.id == contact.id }) return false
        val customer = contact.type == Contact.ContactType.CUSTOMER
        val account = if (customer) AccountingEngine.ACC_CUSTOMERS else AccountingEngine.ACC_SUPPLIERS
        if (!openingEntry("OPEN-C-" + contact.id, account, contact.balance, customer)) return false
        contacts.add(contact)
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

    fun processSale(contactId: String?, contactName: String?, items: List<InvoiceItem>, paidAmount: Money, discount: Money): Boolean {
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
        val changedProducts = mutableMapOf<Int, Product>()
        for (item in items) {
            val index = products.indexOfFirst { it.id == item.productId }
            val p = products[index]
            val available = units(p.stockQuantity) ?: return false
            val sold = units(item.quantity) ?: return false
            if (sold <= 0L || sold > available) return false
            val cost = prorate(p.inventoryValue, sold, available) ?: return false
            try { totalCost = checkedAdd(totalCost, cost) } catch (_: ArithmeticException) { return false }
            changedProducts[index] = p.copy(stockQuantity = (available - sold) / 1000.0, inventoryValue = p.inventoryValue - cost)
        }

        val lines = mutableListOf<JournalLine>()
        if (paidAmount > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", paidAmount, 0L))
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
        val success = accountingEngine.postEntries(batch)
        if (success) {
            if (customer != null && newBalance != null) contacts[contacts.indexOf(customer)] = customer.copy(balance = newBalance)
            for ((index, product) in changedProducts) products[index] = product
            invoices.add(
                Invoice(
                    id = invoiceId,
                    type = Invoice.InvoiceType.SALE,
                    contactId = contactId,
                    contactName = contactName ?: "عميل نقدي",
                    items = items,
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

    fun processPurchase(supplierId: String, supplierName: String, items: List<InvoiceItem>, paidAmount: Money): Boolean {
        val total = validTotal(items) ?: return false
        if (paidAmount < 0L || paidAmount > total) return false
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
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", 0L, paidAmount))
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

        val success = accountingEngine.postEntry(entry)
        if (success) {
            contacts[contacts.indexOf(supplier)] = supplier.copy(balance = newBalance)
            for ((index, product) in changedProducts) products[index] = product
            invoices.add(
                Invoice(
                    id = invoiceId,
                    type = Invoice.InvoiceType.PURCHASE,
                    contactId = supplierId,
                    contactName = supplierName,
                    items = items,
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

    fun addVoucher(voucher: Voucher): Boolean {
        if (voucher.id.isBlank() || vouchers.any { it.id == voucher.id } || voucher.amount <= 0L) return false
        val expectedType = if (voucher.type == Voucher.VoucherType.RECEIPT) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
        val contact = contacts.find { it.id == voucher.contactId && it.type == expectedType } ?: return false
        if (voucher.amount > contact.balance) return false
        val timestamp = Clock.System.now().toEpochMilliseconds()
        val entryId = "VCH-${voucher.id}"
        val lines = mutableListOf<JournalLine>()

        if (voucher.type == Voucher.VoucherType.RECEIPT) {
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", voucher.amount, 0L))
            if (voucher.contactId != null) {
                lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", 0L, voucher.amount))
            }
        } else {
            if (voucher.contactId != null) {
                lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", voucher.amount, 0L))
            }
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", 0L, voucher.amount))
        }

        val entry = JournalEntry(
            id = "JE-$entryId",
            timestamp = timestamp,
            description = voucher.notes.ifBlank { if (voucher.type == Voucher.VoucherType.RECEIPT) "سند قبض" else "سند صرف" },
            lines = lines
        )

        val success = accountingEngine.postEntry(entry)
        if (success) {
            contacts[contacts.indexOf(contact)] = contact.copy(balance = contact.balance - voucher.amount)
            vouchers.add(voucher.copy(timestamp = timestamp))
            return true
        }
        return false
    }
}
