@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.*
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import kotlin.time.Clock

/**
 * OYO-PUR-01: hosts the supplied [PurchaseInvoiceScreen] with what the repository supports today.
 * Only fields that have a posting function are editable. Item lines, supplier picker, warehouse /
 * currency / date pickers and the quantity dialog are intentionally not implemented yet (design
 * pending approval), so they are disabled and say so. Net and remaining come from
 * [BusinessRepository.previewPurchaseTotals], the same arithmetic the posting uses.
 */
@Composable
internal fun OyoPurchaseInvoiceScreen(repository: BusinessRepository, onBack: () -> Unit) {
    var credit by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val warehouse = repository.warehouses.firstOrNull { it.id == "MAIN" } ?: repository.warehouses.first()
    // No line can be added until the item picker + quantity dialog are approved.
    val items: List<InvoiceItem> = emptyList()
    val preview = repository.previewPurchaseTotals(items)
    val total = preview?.total
    // parsePersonalMoney returns minor units (1 rial = 100), the same unit Money uses.
    val paidMinor = parsePersonalMoney(paid) ?: 0L
    val remaining = if (total != null && paidMinor <= total) (total - paidMinor).rials().substringBefore(" ") else "—"
    val taxText = if (repository.taxRateBp % 100L == 0L) (repository.taxRateBp / 100L).toString()
        else (repository.taxRateBp / 100.0).toString()

    val ui = PurchaseUi(
        credit = credit,
        isReturn = false,
        warehouse = warehouse.name,
        currency = "ريال يمني",
        rate = null,
        supplier = "",
        date = personalDate(Clock.System.now().toEpochMilliseconds()),
        number = "",
        notes = notes,
        itemQuery = "",
        lines = emptyList(),
        discount = "0",
        tax = taxText,
        otherCosts = "0",
        paid = paid,
        net = total?.rials()?.substringBefore(" ") ?: "—",
        remaining = remaining,
        canSave = false,
        error = error
    )

    PurchaseInvoiceScreen(
        ui = ui,
        onChange = { next ->
            if (next.isReturn) error = "مرتجع الشراء غير مدعوم: لا توجد دالة ترحيل لمرتجع شراء جديد"
            else {
                credit = next.credit
                notes = next.notes
                paid = next.paid.filter { it.isDigit() || it == '.' }
                error = null
            }
        },
        onAction = { action ->
            when (action) {
                PurchaseAction.Back -> onBack()
                PurchaseAction.Save -> error = "لا يمكن الحفظ: لا توجد أصناف (اختيار الصنف ونافذة الكمية قيد التصميم)"
                PurchaseAction.PickSupplier -> error = "اختيار المورد قيد التصميم — يحتاج اعتمادك"
                PurchaseAction.AddItem -> error = "اختيار الصنف قيد التصميم — يحتاج اعتمادك"
                PurchaseAction.PickWarehouse -> error = "اختيار المخزن قيد التصميم — يحتاج اعتمادك"
                PurchaseAction.PickCurrency -> error = "اختيار العملة قيد التصميم — يحتاج اعتمادك"
                PurchaseAction.PickDate -> error = "تغيير التاريخ غير مدعوم: دالة الترحيل لا تستقبل تاريخًا"
                PurchaseAction.PickImage -> error = "إرفاق صورة قيد التصميم — يحتاج اعتمادك"
                PurchaseAction.Print, PurchaseAction.Pdf, PurchaseAction.Thermal ->
                    error = "الطباعة غير متاحة قبل حفظ الفاتورة"
                PurchaseAction.Share, PurchaseAction.Sms, PurchaseAction.WhatsApp ->
                    error = "الإرسال غير متاح قبل حفظ الفاتورة"
                PurchaseAction.Search, PurchaseAction.Delete ->
                    error = "هذا الإجراء يخص فاتورة محفوظة"
            }
        },
        onLineClick = { error = "تعديل السطر يحتاج نافذة الكمية — قيد التصميم" }
    )
}
