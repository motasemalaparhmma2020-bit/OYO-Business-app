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
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.ui.LocalDeviceBooks
import com.oyoplast.myoyobusinessapp.ui.LocalOyoProofPicker
import com.oyoplast.myoyobusinessapp.ui.platformProofPicker
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * OYO-LEAN-01: one host for the purchase and the sale invoice (the screen, pickers and sheets are
 * shared already — only the direction differs): party picker, price default, preview/posting call
 * and the document kind. A saved invoice opens read-only with its data.
 *
 * Net, tax and remaining come from the repository preview — the same arithmetic the posting uses.
 * Cash forces paid = net; credit starts at 0, is editable, and needs a party (customer on sale).
 * OYO-SYNC-04: a credit invoice to an OYO-registered party is sent as a `sale`/`buy` document and
 * is NOT posted here; both books are written once the peer approves. 404 and every other case
 * keep the local save.
 */
@Composable
internal fun OyoInvoiceHost(
    repository: BusinessRepository,
    sale: Boolean,
    call: (suspend (String) -> String)? = null,
    existing: Invoice? = null,
    onBack: () -> Unit
) {
    val readOnly = existing != null
    val key = existing?.id
    var credit by remember(key) { mutableStateOf(existing != null && existing.paidAmount < existing.totalAmount) }
    var notes by remember(key) { mutableStateOf(existing?.notes ?: "") }
    var number by remember(key) { mutableStateOf(existing?.id ?: "") }
    var paidInput by remember(key) { mutableStateOf(if (existing != null && existing.paidAmount > 0L) moneyText(existing.paidAmount) else "") }
    var partyId by remember(key) { mutableStateOf(existing?.contactId) }
    var isReturn by remember(key) { mutableStateOf(existing?.type == (if (sale) Invoice.InvoiceType.SALE_RETURN else Invoice.InvoiceType.PURCHASE_RETURN)) }
    var warehouseId by remember(key) { mutableStateOf(existing?.warehouseId ?: "MAIN") }
    var currencyName by remember { mutableStateOf("ريال يمني") }
    var fundCode by remember { mutableStateOf(BusinessRepository.FundsAccount.CASH) }
    var itemQuery by remember { mutableStateOf("") }
    var items by remember(key) { mutableStateOf(existing?.items ?: listOf<InvoiceItem>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var showParty by remember { mutableStateOf(false) }
    var showItem by remember { mutableStateOf(false) }
    var qtyProduct by remember { mutableStateOf<Product?>(null) }
    var editingIndex by remember { mutableStateOf(-1) }
    var notice by remember { mutableStateOf<String?>(null) }
    val books = LocalDeviceBooks.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var discountMinor by remember(key) { mutableStateOf(existing?.discount ?: 0L) }
    var showDiscount by remember { mutableStateOf(false) }
    var proof by remember(key) { mutableStateOf("") }
    val nativePicker = LocalOyoProofPicker.current
    val browserPicker = platformProofPicker()
    val pickProof = nativePicker ?: browserPicker

    val party = repository.contacts.firstOrNull { it.id == partyId }
    val partyRequired = !sale || credit
    val warehouse = repository.warehouses.firstOrNull { it.id == warehouseId } ?: repository.warehouses.first()
    val currencyNames = repository.currencyCatalog.currencies.map { it.name }
    val currencyCode = repository.currencyCatalog.currencies.firstOrNull { it.name == currencyName }?.code ?: "YER"
    val preview = if (sale) repository.previewSaleTotals(items, discountMinor) else repository.previewPurchaseTotals(items)
    val total = preview?.total
    val netText = total?.let { moneyText(it) } ?: "—"
    val paidMinor = if (!credit) (total ?: 0L) else (parsePersonalMoney(paidInput) ?: 0L)
    val remaining = if (total != null && paidMinor <= total) moneyText(total - paidMinor) else "—"
    val taxText = if (repository.taxRateBp % 100L == 0L) (repository.taxRateBp / 100L).toString()
        else (repository.taxRateBp / 100.0).toString()
    val canSave = !readOnly && !sending && items.isNotEmpty() && total != null && total > 0L &&
        paidMinor in 0L..total && (!partyRequired || party != null)

    fun clearForm() {
        items = emptyList(); partyId = null; notes = ""; number = ""; paidInput = ""; proof = ""
    }

    fun saveLocally(chosen: Contact?, totalMinor: Long) {
        val rateScaled = repository.currencyCatalog.rate(currencyCode)?.scaled ?: 0L
        val saved = when {
            currencyCode != "YER" -> repository.processCurrencyInvoice(sale, chosen?.id, items, paidMinor, 0L, currencyCode, rateScaled, fundCode)
            sale -> repository.processSale(chosen?.id, chosen?.name, items, paidMinor, discountMinor, fundCode, notes = notes, warehouseId = warehouse.id)
            else -> chosen?.let { repository.processPurchase(it.id, it.name, items, paidMinor, fundCode, notes = notes, warehouseId = warehouse.id) } ?: false
        }
        if (saved) {
            notice = "تم حفظ فاتورة " + (if (sale) "البيع" else "الشراء") + ": " + items.size + " صنف بمبلغ " + moneyText(totalMinor) + " ر.ي"
            clearForm()
            error = null
        } else {
            error = if (sale) "تعذر الحفظ: تحقق من الكمية المتاحة في المخزن أو المبلغ"
                else "تعذر الحفظ: تحقق من رصيد الصندوق أو المبلغ"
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
        funds = BusinessRepository.FundsAccount.entries.map { it.title },
        warehouses = repository.warehouses.map { it.name },
        currencies = currencyNames,
        supplier = party?.name.orEmpty(),
        date = personalDate(Clock.System.now().toEpochMilliseconds()),
        number = number,
        notes = notes,
        itemQuery = itemQuery,
        lines = items.mapIndexed { index, item ->
            PurchaseLine(index.toString(), item.productName, quantityText(item.quantity), moneyText(item.unitPrice), moneyText(item.total),
                repository.products.firstOrNull { it.id == item.productId }?.unit.orEmpty())
        },
        discount = if (discountMinor > 0L) moneyText(discountMinor) else "0",
        tax = taxText,
        otherCosts = "0",
        paid = if (!credit) (if (total != null) netText else "") else paidInput,
        net = netText,
        remaining = remaining,
        canSave = canSave,
        error = error,
        taxAmount = preview?.tax?.let { moneyText(it) } ?: "0",
        discountEnabled = sale,
        otherCostsEnabled = false,
        notice = notice,
        suggestions = suggestions,
        readOnly = readOnly,
        proof = proof,
        title = (if (isReturn) (if (sale) "مرتجع بيع " else "مرتجع شراء ") else (if (sale) "بيع " else "شراء ")) + (if (credit) "آجل" else "نقدي"),
        partnerCaption = if (sale) "العميل" else "المورد",
        partnerPlaceholder = if (sale) "اختر العميل" else "اختر المورد"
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
                        val chosen = party
                        if (!canSave || total == null) {
                            error = when {
                                items.isEmpty() -> "أضف صنفًا واحدًا على الأقل"
                                chosen == null && partyRequired -> if (sale) "اختر العميل أولًا للبيع الآجل" else "اختر المورد أولًا"
                                paidMinor > (total ?: 0L) -> "المدفوع أكبر من الصافي"
                                else -> "تحقق من بيانات الفاتورة"
                            }
                            notice = null
                        } else if (isReturn) {
                            error = "المرتجع يُسجَّل من الفاتورة الأصلية: افتح الفاتورة ثم «إرجاع»"
                            notice = null
                        } else {
                            // OYO-SYNC-04: credit invoice to an OYO subscriber → `sale`/`buy` document.
                            val phone = chosen?.phone?.let { normalizeYemeniPhone(it) }
                            val doc = if (credit && paidMinor == 0L && preview?.tax == 0L && phone != null)
                                buildInvoiceDoc(items, 0L) else null
                            val send = call
                            if (doc != null && phone != null && send != null && !sending) {
                                sending = true
                                error = null
                                notice = null
                                scope.launch {
                                    val result = sendInvoiceDoc(send, books?.let { DocOutbox(it) }, newDocUuid(), phone,
                                        if (sale) "sale" else "buy", doc, note = notes.trim().take(300), proof = proof)
                                    when (result) {
                                        is InvoiceSendResult.Sent -> {
                                            notice = "أُرسلت فاتورة " + (if (sale) "البيع" else "الشراء") + " إلى " + result.peerName + " — تُقيَّد في الدفاترين بعد موافقته."
                                            clearForm()
                                        }
                                        is InvoiceSendResult.Queued -> {
                                            notice = "لا يوجد اتصال — أُضيفت الفاتورة إلى طابور الإرسال وستُرسل تلقائيًا."
                                            clearForm()
                                        }
                                        InvoiceSendResult.NotSubscriber -> saveLocally(chosen, total)
                                        is InvoiceSendResult.Failed -> { error = result.message; notice = null }
                                    }
                                    sending = false
                                }
                            } else saveLocally(chosen, total)
                        }
                    }
                    PurchaseAction.PickSupplier -> showParty = true
                    PurchaseAction.AddItem -> showItem = true
                    PurchaseAction.OpenDiscount -> showDiscount = true
                    PurchaseAction.PickWarehouse -> error = "اختيار المخزن يحتاج اعتمادًا"
                    PurchaseAction.PickCurrency -> error = "اختيار العملة يحتاج اعتمادًا"
                    PurchaseAction.PickDate -> error = "تغيير التاريخ غير مدعوم: دالة الترحيل لا تستقبل تاريخًا"
                    PurchaseAction.PickImage -> if (pickProof != null) {
                        pickProof { d -> if (d.isNotBlank()) { proof = d; error = null } }
                    } else error = "التقاط الصورة غير متاح على هذه المنصة"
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
                discountMinor = discountMinor,
                paidText = if (credit) paidInput else (total?.let { moneyText(it) } ?: ""),
                taxText = taxText, otherText = "0",
                discountEnabled = sale, paidEnabled = credit,
                onConfirm = { newDiscount, newPaid ->
                    discountMinor = newDiscount
                    if (credit) paidInput = newPaid.filter { ch -> ch.isDigit() || ch == '.' }
                    showDiscount = false; error = null
                },
                onClose = { showDiscount = false }
            )
        }
        if (showParty) {
            if (sale) CustomerPickerSheet(repository = repository, onPick = { partyId = it.id; showParty = false; error = null }, onClose = { showParty = false })
            else SupplierPickerSheet(repository = repository, onPick = { partyId = it.id; showParty = false; error = null }, onClose = { showParty = false })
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
                initialPrice = moneyText(current?.unitPrice ?: if (sale) product.sellPrice else product.buyPrice).replace(",", ""),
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

/** Thin aliases so callers keep their names; both share [OyoInvoiceHost]. */
@Composable
internal fun OyoPurchaseInvoiceScreen(repository: BusinessRepository, call: (suspend (String) -> String)? = null, existing: Invoice? = null, onBack: () -> Unit) =
    OyoInvoiceHost(repository, sale = false, call = call, existing = existing, onBack = onBack)

@Composable
internal fun OyoSaleInvoiceScreen(repository: BusinessRepository, call: (suspend (String) -> String)? = null, existing: Invoice? = null, onBack: () -> Unit) =
    OyoInvoiceHost(repository, sale = true, call = call, existing = existing, onBack = onBack)
