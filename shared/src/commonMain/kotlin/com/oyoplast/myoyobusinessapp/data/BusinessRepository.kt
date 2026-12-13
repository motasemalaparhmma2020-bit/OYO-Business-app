package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateListOf
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.*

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

    fun processSale(contactId: String?, contactName: String?, items: List<InvoiceItem>, paidAmount: Money, discount: Money): Boolean {
        val totalWithoutDiscount = items.sumOf { it.total }
        val total = totalWithoutDiscount - discount
        val invoiceId = "INV-${1000 + invoices.size + 1}"
        val timestamp = 1716210000L

        for (item in items) {
            val p = products.find { it.id == item.productId }
            if (p == null || p.stockQuantity < item.quantity) return false
        }

        var totalCost: Money = 0L
        for (item in items) {
            val p = products.find { it.id == item.productId }!!
            totalCost += (p.buyPrice * item.quantity).toLong()
        }

        val lines = mutableListOf<JournalLine>()
        if (paidAmount > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", paidAmount, 0L))
        }
        val remaining = total - paidAmount
        if (remaining > 0L && contactId != null) {
            lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", remaining, 0L))
            updateContactBalance(contactId, remaining)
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

        val success = accountingEngine.postEntry(entry)
        if (success) {
            for (item in items) {
                updateStock(item.productId, -item.quantity)
            }
            accountingEngine.postEntry(JournalEntry("JE-COGS-$invoiceId", timestamp, "إثبات تكلفة مبيعات $invoiceId", cogsLines))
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
        val total = items.sumOf { it.total }
        val invoiceId = "PUR-${1000 + invoices.size + 1}"
        val timestamp = 1716210000L

        val lines = mutableListOf<JournalLine>()
        lines.add(JournalLine(AccountingEngine.ACC_INVENTORY, "المخزون والبضائع", total, 0L))

        if (paidAmount > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", 0L, paidAmount))
        }
        val remaining = total - paidAmount
        if (remaining > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", 0L, remaining))
            updateContactBalance(supplierId, remaining)
        }

        val entry = JournalEntry(
            id = "JE-$invoiceId",
            timestamp = timestamp,
            description = "فاتورة مشريات رقم $invoiceId",
            lines = lines
        )

        val success = accountingEngine.postEntry(entry)
        if (success) {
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
        val entryId = "VCH-${1000 + vouchers.size + 1}"
        val lines = mutableListOf<JournalLine>()

        if (voucher.type == Voucher.VoucherType.RECEIPT) {
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", voucher.amount, 0L))
            if (voucher.contactId != null) {
                lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", 0L, voucher.amount))
                updateContactBalance(voucher.contactId, -voucher.amount)
            }
        } else {
            if (voucher.contactId != null) {
                lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", voucher.amount, 0L))
                updateContactBalance(voucher.contactId, -voucher.amount)
            }
            lines.add(JournalLine(AccountingEngine.ACC_CASH, "الصندوق والخزينة", 0L, voucher.amount))
        }

        val entry = JournalEntry(
            id = "JE-$entryId",
            timestamp = voucher.timestamp,
            description = voucher.notes.ifBlank { if (voucher.type == Voucher.VoucherType.RECEIPT) "سند قبض" else "سند صرف" },
            lines = lines
        )

        val success = accountingEngine.postEntry(entry)
        if (success) {
            vouchers.add(voucher)
            return true
        }
        return false
    }
}
