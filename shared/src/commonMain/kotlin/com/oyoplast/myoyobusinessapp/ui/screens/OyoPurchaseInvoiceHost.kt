@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.DocOutbox
import com.oyoplast.myoyobusinessapp.data.InvoiceSendResult
import com.oyoplast.myoyobusinessapp.data.buildInvoiceDoc
import com.oyoplast.myoyobusinessapp.data.newDocUuid
import com.oyoplast.myoyobusinessapp.data.normalizeYemeniPhone
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.data.sendInvoiceDoc
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.model.InvoiceType
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import kotlinx.coroutines.launch
import kotlin.time.Clock

private fun quantityText(quantity: Double): String =
    if (quantity % 1.0 == 0.0) quantity.toLong().toString() else quantity.toString()

private fun moneyText(minor: Long): String = minor.rials().substringBefore(" ")

/**
 * OYO-PUR-01: hosts the supplied [PurchaseInvoiceScreen]. Supplier and item pickers and the
 * quantity sheet are the approved designs (أ)(ب)(ج).
 * Net, tax and remaining come from [BusinessRepository.previewPurchaseTotals] — the same
 * arithmetic the posting uses. Cash forces paid = net; credit starts at 0 and is editable.
 *
 * OYO-SYNC-04: a credit purchase from a supplier registered in OYO is sent as a `buy` document
 * through the documents path and is NOT posted on this device; both books are written once the
 * supplier approves. Unregistered numbers (404) and every other case keep the local save.
 */
@Composable
internal fun OyoPurchaseInvoiceScreen(repository: BusinessRepository, call: (suspend (String) -> String)? = null, existing: Invoice? = null, onBack: () -> Unit) {
    val readOnly = existing != null
    val key = existing?.id
    var credit by remember(key) { mutableStateOf(existing != null && existing.paidAmount < existing.totalAmount) }
    var notes by remember(key) { mutableStateOf(existing?.notes ?: "") }
    var number by remember(key) { mutableStateOf(existing?.id ?: "") }
    var paidInput by remember(key) { mutableStateOf(if (existing != null && existing.paidAmount > 0L) moneyText(existing.paidAmount) else "") }
    var supplierId by remember(key) { mutableStateOf(existing?.contactId) }
    var isReturn by remember(key) { mutableStateOf(existing?.type == InvoiceType.PURCHASE_RETURN) }
    var warehouseId by remember(key) { mutableStateOf(existing?.warehouseId ?: "MAIN") }
    var currencyName by remember { mutableStateOf("ريال يمني") }
    var fundCode by remember { mutableStateOf(BusinessRepository.FundsAccount.CASH) }
    var itemQuery by remember { mutableStateOf("") }
    var items by remember(key) { mutableStateOf(existing?.items ?: listOf<InvoiceItem>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSupplier by remember { mutableStateOf(false) }
    var showItem by remember { mutableStateOf(false) }
    var qtyProduct by remember { mutableStateOf<Product?>(null) }
    var editingIndex by remember { mutableStateOf(-1) }
    var notice by remember { mutableStateOf<String?>(null) }
    val books = LocalDeviceBooks.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var showDiscount by remember { mutableStateOf(false) }

    val supplier = repository.contacts.firstOrNull { it.id == supplierId }
    val warehouse = repository.warehouses.firstOrNull { it.id == warehouseId } ?: repository.warehouses.first()
    val warehouseNames = repository.warehouses.map { it.name }
    val fundNames = BusinessRepository.FundsAccount.entries.map { it.title }
    val currencyNames = repository.currencyCatalog.currencies.map { it.name }
    val currencyCode = repository.currencyCatalog.currencies.firstOrNull { it.name == currencyName }?.code ?: "YER"
    val preview = repository.previewPurchaseTotals(items)
    val total = preview?.total
    val netText = total?.let { moneyText(it) } ?: "—"
    val paidMinor = if (!credit) (total ?: 0L) else (parsePersonalMoney(paidInput) ?: 0L)
    val remaining = if (total != null && paidMinor <= total) moneyText(total - paidMinor) else "—"
    val taxText = if (repository.taxRateBp % 100L == 0L) (repository.taxRateBp / 100L).toString()
        else (repository.taxRateBp / 100.0).toString()
    // OYO-PUR-04: saving is allowed only with a supplier, lines, and paid ≤ net (posted total).
    val canSave = !readOnly && !sending && supplier != null && items.isNotEmpty() && total != null && total > 0L && paidMinor in 0L..total

    fun saveLocally(chosen: Contact, totalMinor: Long) {
        val rateScaled = repository.currencyCatalog.rate(currencyCode)?.scaled ?: 0L
        val saved = if (currencyCode == "YER")
            repository.processPurchase(chosen.id, chosen.name, items, paidMinor, fundCode, notes = notes, warehouseId = warehouse.id)
        else repository.processCurrencyInvoice(false, chosen.id, items, paidMinor, 0L, currencyCode, rateScaled, fundCode)
        if (saved) {
            notice = "تم حفظ فاتورة الشراء: " + items.size + " صنف بمبلغ " + moneyText(totalMinor) + " ر.ي"
            items = emptyList(); supplierId = null; notes = ""; number = ""; paidInput = ""
            error = null
        } else {
            error = "تعذر الحفظ: تحقق من رصيد الصندوق أو المبلغ"
            notice = null
        }
    }

    val suggestions = if (itemQuery.isBlank()) emptyList()
        else repository.products.filter { it.name.contains(itemQuery.trim()) || it.barcode == itemQuery.trim() }.take(6).map { it.name }
    val ui = PurchaseUi(
        credit = credit,
        isReturn = isReturn,
        warehouse = warehouse.name,
        currency = currencyName,
        rate = null,
        fund = fundCode.title,
        funds = fundNames,
        warehouses = warehouseNames,
        currencies = currencyNames,
        supplier = supplier?.name.orEmpty(),
        date = personalDate(Clock.System.now().toEpochMilliseconds()),
        number = number,
        notes = notes,
        itemQuery = itemQuery,
        lines = items.mapIndexed { index, item ->
            PurchaseLine(index.toString(), item.productName, quantityText(item.quantity), moneyText(item.unitPrice), moneyText(item.total),
                repository.products.firstOrNull { it.id == item.productId }?.unit.orEmpty())
        },
        discount = "0",
        tax = taxText,
        otherCosts = "0",
        paid = if (!credit) (if (total != null) netText else "") else paidInput,
        net = netText,
        remaining = remaining,
        canSave = canSave,
        error = error,
        taxAmount = preview?.tax?.let { moneyText(it) } ?: "0",
        discountEnabled = false,
        otherCostsEnabled = false,
        notice = notice,
        suggestions = suggestions,
        readOnly = readOnly,
        title = (if (isReturn) "مرتجع شراء " else "شراء ") + (if (credit) "آجل" else "نقدي")
    )

    Box(Modifier.fillMaxSize()) {
        PurchaseInvoiceScreen(
            ui = ui,
            onChange = change@{ next ->
                if (readOnly) return@change
                credit = next.credit
                isReturn = next.isReturn
                notes = next.notes
                number = next.number
                itemQuery = next.itemQuery
                if (next.credit) paidInput = next.paid.filter { it.isDigit() || it == '.' }
                if (next.warehouse != warehouse.name) warehouseId = repository.warehouses.firstOrNull { it.name == next.warehouse }?.id ?: warehouseId
                if (next.fund != fundCode.title) fundCode = BusinessRepository.FundsAccount.entries.firstOrNull { it.title == next.fund } ?: fundCode
                currencyName = next.currency
                error = null
                notice = null
            },
            onAction = act@{ action ->
                if (readOnly) { if (action == PurchaseAction.Back) onBack(); return@act }
                when (action) {
                    PurchaseAction.Back -> onBack()
                    PurchaseAction.Save -> {
                        val chosen = supplier
                        if (!canSave || chosen == null || total == null) {
                            error = when {
                                chosen == null -> "اختر المورد أولًا"
                                items.isEmpty() -> "أضف صنفًا واحدًا على الأقل"
                                paidMinor > (total ?: 0L) -> "المدفوع أكبر من الصافي"
                                else -> "تحقق من بيانات الفاتورة"
                            }
                            notice = null
                        } else if (isReturn) {
                            error = "المرتجع يُسجَّل من الفاتورة الأصلية: افتح الفاتورة ثم «إرجاع»"
                            notice = null
                        } else {
                            // OYO-SYNC-04: credit purchase from an OYO subscriber → `buy` document.
                            // No local posting here; book-feed writes both books after approval.
                            val phone = normalizeYemeniPhone(chosen.phone)
                            val doc = if (credit && paidMinor == 0L && preview?.tax == 0L && phone != null)
                                buildInvoiceDoc(items, 0L) else null
                            val send = call
                            if (doc != null && phone != null && send != null && !sending) {
                                sending = true
                                error = null
                                notice = null
                                scope.launch {
                                    val result = sendInvoiceDoc(send, books?.let { DocOutbox(it) }, newDocUuid(), phone,
                                        "buy", doc, note = notes.trim().take(300))
                                    when (result) {
                                        is InvoiceSendResult.Sent -> {
                                            notice = "أُرسلت فاتورة الشراء إلى " + result.peerName + " — تُقيَّد في الدفاترين بعد موافقته."
                                            items = emptyList(); supplierId = null; notes = ""; number = ""; paidInput = ""
                                        }
                                        is InvoiceSendResult.Queued -> {
                                            notice = "لا يوجد اتصال — أُضيفت الفاتورة إلى طابور الإرسال وستُرسل تلقائيًا."
                                            items = emptyList(); supplierId = null; notes = ""; number = ""; paidInput = ""
                                        }
                                        InvoiceSendResult.NotSubscriber -> saveLocally(chosen, total)
                                        is InvoiceSendResult.Failed -> { error = result.message; notice = null }
                                    }
                                    sending = false
                                }
                            } else saveLocally(chosen, total)
                        }
                    }
                    PurchaseAction.PickSupplier -> showSupplier = true
                    PurchaseAction.AddItem -> showItem = true
                    PurchaseAction.PickWarehouse -> error = "اختيار المخزن يحتاج اعتمادًا"
                    PurchaseAction.PickCurrency -> error = "اختيار العملة يحتاج اعتمادًا"
                    PurchaseAction.PickDate -> error = "تغيير التاريخ غير مدعوم: دالة الترحيل لا تستقبل تاريخًا"
                    PurchaseAction.PickImage -> error = "إرفاق صورة يحتاج اعتمادًا"
                    PurchaseAction.OpenDiscount -> showDiscount = true
                    PurchaseAction.Print, PurchaseAction.Pdf, PurchaseAction.Thermal ->
                        error = "الطباعة غير متاحة قبل حفظ الفاتورة"
                    PurchaseAction.Share, PurchaseAction.Sms, PurchaseAction.WhatsApp ->
                        error = "الإرسال غير متاح قبل حفظ الفاتورة"
                    PurchaseAction.Search, PurchaseAction.Delete ->
                        error = "هذا الإجراء يخص فاتورة محفوظة"
                }
            },
            onLineClick = { line ->
                val index = line.id.toIntOrNull()
                val item = index?.let { items.getOrNull(it) }
                val product = item?.let { wanted -> repository.products.firstOrNull { it.id == wanted.productId } }
                if (index != null && item != null) {
                    editingIndex = index
                    qtyProduct = product
                    if (product == null) error = "الصنف غير موجود في المخزون"
                }
            },
            onSuggestion = { name ->
                itemQuery = name
                val picked = repository.products.firstOrNull { it.name == name }
                if (picked != null) { editingIndex = -1; qtyProduct = picked; error = null }
            }
        )

        if (showDiscount) {
            CommercialDiscountSheet(
                subtotalMinor = items.sumOf { it.total },
                discountMinor = 0L,
                paidText = if (credit) paidInput else (total?.let { moneyText(it) } ?: ""),
                taxText = taxText, otherText = "0",
                discountEnabled = false, paidEnabled = credit,
                onConfirm = { _, newPaid ->
                    if (credit) paidInput = newPaid.filter { ch -> ch.isDigit() || ch == '.' }
                    showDiscount = false; error = null
                },
                onClose = { showDiscount = false }
            )
        }
        if (showSupplier) {
            SupplierPickerSheet(
                repository = repository,
                onPick = { picked -> supplierId = picked.id; showSupplier = false; error = null },
                onClose = { showSupplier = false }
            )
        }
        if (showItem) {
            ItemPickerSheet(
                repository = repository,
                initialQuery = itemQuery,
                onPick = { product -> showItem = false; editingIndex = -1; qtyProduct = product; error = null },
                onClose = { showItem = false }
            )
        }
        qtyProduct?.let { product ->
            val editing = editingIndex >= 0 && editingIndex < items.size
            val current = if (editing) items[editingIndex] else null
            QuantitySheet(
                name = product.name,
                units = listOf(product.unit, product.packageUnit, product.cartonUnit).filter { it.isNotBlank() }.distinct(),
                initialQty = current?.let { quantityText(it.quantity) } ?: "1",
                initialPrice = moneyText(current?.unitPrice ?: product.buyPrice).replace(",", ""),
                confirmLabel = if (editing) "تعديل" else "إضافة",
                onConfirm = { qty, price, lineTotal ->
                    val line = InvoiceItem(product.id, product.name, qty, price, lineTotal)
                    items = if (editing) items.toMutableList().also { it[editingIndex] = line } else items + line
                    qtyProduct = null
                    editingIndex = -1
                    itemQuery = ""
                    error = null
                },
                onClose = { qtyProduct = null; editingIndex = -1 }
            )
        }
    }
}
