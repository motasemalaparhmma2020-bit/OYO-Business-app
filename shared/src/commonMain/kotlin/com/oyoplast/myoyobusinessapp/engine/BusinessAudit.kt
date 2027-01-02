package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.*

enum class AuditSeverity { ERROR, WARNING }
data class AuditFinding(val severity: AuditSeverity, val code: String, val detail: String)

/** Read-only reconciliation of the current local business state. Not a signed audit trail. */
fun BusinessRepository.auditBusiness(): List<AuditFinding> {
    val findings = mutableListOf<AuditFinding>()
    fun error(code: String, detail: String) { findings.add(AuditFinding(AuditSeverity.ERROR, code, detail)) }
    fun warning(code: String, detail: String) { findings.add(AuditFinding(AuditSeverity.WARNING, code, detail)) }
    val entries = accountingEngine.getJournalEntries()
    val accounts = accountingEngine.getAccounts().associateBy { it.id }
    fun balance(id: String) = accounts.getValue(id).balance
    try {
        val replay = AccountingEngine(accounts.values.map { it.copy(balance = 0L) })
        if (entries.isNotEmpty() && !replay.postEntries(entries)) error("JOURNAL", "تعذر إعادة ترحيل دفتر اليومية.")
        else if (replay.getAccounts().associateBy { it.id } != accounts) error("REPLAY", "الأرصدة الحالية لا تطابق دفتر اليومية.")
        val report = accountingEngine.financialReport()
        if (!report.trialBalanced) error("TRIAL", "ميزان المراجعة غير متوازن.")
        if (!report.positionBalanced) error("POSITION", "المركز المالي غير متوازن.")
        if (products.fold(0L) { sum, p -> checkedAdd(sum, p.inventoryValue) } != balance(AccountingEngine.ACC_INVENTORY))
            error("INVENTORY", "قيمة الأصناف لا تطابق حساب المخزون.")
        for ((type, account) in listOf(Contact.ContactType.CUSTOMER to AccountingEngine.ACC_CUSTOMERS,
            Contact.ContactType.SUPPLIER to AccountingEngine.ACC_SUPPLIERS)) {
            if (contacts.filter { it.type == type }.fold(0L) { sum, c -> checkedAdd(sum, c.balance) } != balance(account))
                error("CONTACT-" + account, "أرصدة الأطراف لا تطابق الحساب العام.")
        }
        for (product in products) {
            val quantities = warehouses.map { warehouseQuantity(product.id, it.id) }
            if (quantities.any { it < 0.0 } || kotlin.math.abs(quantities.sum() - product.stockQuantity) > 0.0001)
                error("WAREHOUSE-" + product.id, "كميات المخازن غير متطابقة للصنف " + product.name)
        }
        for (funds in BusinessRepository.FundsAccount.entries) {
            if (fundsBalance(funds) < 0L) warning("FUNDS-" + funds.accountId, "رصيد سالب: " + funds.title)
        }
        val journalIds = entries.map { it.id }.toSet()
        for (invoice in invoices) {
            when (invoice.status) {
                Invoice.InvoiceStatus.COMPLETED ->
                    if ("JE-" + invoice.id !in journalIds) error("INVOICE-" + invoice.id, "فاتورة دون قيد رئيسي: " + invoice.id)
                // OYO-LIFECYCLE-01: a cancelled document must carry its reversal and no return.
                Invoice.InvoiceStatus.CANCELLED -> {
                    if ("JE-CANCEL-" + invoice.id !in journalIds)
                        error("CANCEL-" + invoice.id, "فاتورة ملغاة دون قيد عكسي: " + invoice.id)
                    if (linkedReturnInvoices(invoices, invoice.id).isNotEmpty())
                        error("CANCEL-RET-" + invoice.id, "فاتورة ملغاة لها مرتجع مسجل: " + invoice.id)
                }
            }
        }
        for (voucher in vouchers) {
            if ("JE-VCH-" + voucher.id !in journalIds) error("VOUCHER-" + voucher.id, "سند دون قيد: " + voucher.id)
        }
        // OYO-ALLOC-01: a refund can only be promised back to a till that can be read from the
        // voucher entry. Ambiguous vouchers stay unallocated, so surface them instead of failing.
        val fundsAccounts = BusinessRepository.FundsAccount.entries.map { it.accountId }.toSet()
        val entriesById = entries.associateBy { it.id }
        for (voucher in vouchers) {
            val entry = entriesById["JE-VCH-" + voucher.id] ?: continue
            val receipt = voucher.type == Voucher.VoucherType.RECEIPT
            val sides = entry.lines.filter { it.accountId in fundsAccounts &&
                (if (receipt) it.debit else it.credit) == voucher.amount }.map { it.accountId }.distinct()
            if (sides.size != 1) warning("SETTLE-" + voucher.id,
                "تعذر تحديد حساب النقدية للسند؛ المرتجع المرتبط به لن يُرد إلى خزينة محددة.")
        }
        val closings = entries.filter { it.id.startsWith("CLOSE-") }
        if (closings.any { it.timestamp > closedThrough || it.id != "CLOSE-" + it.timestamp })
            error("CLOSING", "قيد إقفال غير مطابق لقفل الفترة.")
        if (this.snapshotSize() > 3_500_000)
            warning("SIZE", "حجم الدفتر قارب حد التخزين في المتصفح؛ صدّر نسخة احتياطية وقلّل الصور المرفقة.")
        if (entries.zipWithNext().any { (a, b) -> b.timestamp < a.timestamp })
            warning("CLOCK", "توجد قيود بتواريخ غير مرتبة؛ راجع ساعة الجهاز.")
    } catch (_: Exception) {
        error("AUDIT-INCOMPLETE", "تعذر إكمال المطابقة؛ لا تعتبر النتيجة اعتماداً مالياً.")
    }
    return findings.toList()
}
