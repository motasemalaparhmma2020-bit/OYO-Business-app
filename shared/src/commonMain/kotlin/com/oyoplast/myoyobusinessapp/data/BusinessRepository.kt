package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateListOf
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import kotlin.time.Clock
import com.oyoplast.myoyobusinessapp.model.*

@OptIn(kotlin.time.ExperimentalTime::class)
class BusinessRepository {
    val accountingEngine = AccountingEngine()

    val products = mutableStateListOf<Product>()
    val contacts = mutableStateListOf<Contact>()
    val invoices = mutableStateListOf<Invoice>()
    val vouchers = mutableStateListOf<Voucher>()

    fun addProduct(product: Product) {
        products.add(product)
    }

    fun addContact(contact: Contact) {
        contacts.add(contact)
    }

    fun updateStock(productId: String, delta: Double) {
        val index = products.indexOfFirst { it.id == productId }
        if (index != -1) {
            val p = products[index]
            products[index] = p.copy(stockQuantity = p.stockQuantity + delta)
        }
    }

    fun updateContactBalance(contactId: String, amountDelta: Money) {
        val index = contacts.indexOfFirst { it.id == contactId }
        if (index != -1) {
            val c = contacts[index]
            contacts[index] = c.copy(balance = c.balance + amountDelta)
        }
    }

    private fun validTotal(items: List<InvoiceItem>): Long? {
        if (items.isEmpty() || items.map { it.productId }.distinct().size != items.size) return null
        var total = 0L
        for (item in items) {
            if (!item.quantity.isFinite() || item.quantity <= 0.0 || item.unitPrice <= 0L || item.total <= 0L) return null
            val computed = item.quantity * item.unitPrice
            if (!computed.isFinite() || computed >= Long.MAX_VALUE.toDouble() || computed.toLong() != item.total) return null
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
            if (p == null || !p.stockQuantity.isFinite() || p.stockQuantity < item.quantity || p.buyPrice < 0L) return false
        }

        var totalCost: Money = 0L
        for (item in items) {
            val p = products.find { it.id == item.productId }!!
            val cost = p.buyPrice * item.quantity
            if (!cost.isFinite() || cost >= Long.MAX_VALUE.toDouble()) return false
            try { totalCost = checkedAdd(totalCost, cost.toLong()) } catch (_: ArithmeticException) { return false }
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
            for (item in items) {
                updateStock(item.productId, -item.quantity)
            }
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
        for (item in items) {
            val product = products.find { it.id == item.productId } ?: return false
            if (!product.stockQuantity.isFinite() || product.stockQuantity < 0.0 || !(product.stockQuantity + item.quantity).isFinite()) return false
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
            for (item in items) {
                updateStock(item.productId, item.quantity)
                val idx = products.indexOfFirst { it.id == item.productId }
                if (idx != -1) {
                    products[idx] = products[idx].copy(buyPrice = item.unitPrice)
                }
            }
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
