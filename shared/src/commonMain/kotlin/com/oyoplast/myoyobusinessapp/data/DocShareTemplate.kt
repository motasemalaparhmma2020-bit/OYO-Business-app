package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.model.Voucher
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * OYO-SHARE-01: bilingual shop letterhead stored as device settings (no ledger schema change).
 * Falls back cleanly to [ShopProfile] when any optional field is blank.
 */
data class ShopLetterhead(
    val nameAr: String = "",
    val nameEn: String = "",
    val addressAr: String = "",
    val addressEn: String = "",
    val phones: String = "",
    val logoText: String = "OYO",
) {
    companion object {
        fun load(books: DeviceBooks?, scope: String = "business"): ShopLetterhead {
            val profile = ShopProfileStore.load(books, scope)
            fun read(key: String): String =
                if (books == null) "" else runCatching { books.setting("letterhead.$scope.$key") }.getOrNull().orEmpty()
            return ShopLetterhead(
                nameAr = profile.shopName.ifBlank { read("nameAr") }.ifBlank { "OYO Business" },
                nameEn = read("nameEn").ifBlank { "OYO Business OS" },
                addressAr = profile.addressLine.ifBlank { read("addressAr") },
                addressEn = read("addressEn"),
                phones = read("phones").ifBlank { profile.shopPhone },
                logoText = read("logoText").ifBlank { "OYO" },
            )
        }

        fun save(books: DeviceBooks?, scope: String, letterhead: ShopLetterhead): Boolean {
            if (books == null || scope.isBlank()) return false
            val pairs = listOf(
                "nameAr" to letterhead.nameAr,
                "nameEn" to letterhead.nameEn,
                "addressAr" to letterhead.addressAr,
                "addressEn" to letterhead.addressEn,
                "phones" to letterhead.phones,
                "logoText" to letterhead.logoText,
            )
            var ok = true
            pairs.forEach { (k, v) ->
                ok = runCatching { books.saveSetting("letterhead.$scope.$k", v.replace('\n', ' ').trim()) }.getOrDefault(false) && ok
            }
            return ok
        }
    }
}

/** One row in the 4-column document table: (الحساب | البيان | المبلغ | العملة). */
data class DocCardRow(
    val account: String,
    val note: String,
    val amount: String,
    val currency: String,
)

/**
 * Structured document rendered to BOTH PNG (for WhatsApp / WhatsApp Business) and A4 PDF
 * (for independent PDF sharing and printing). Applies to: القبض، الصرف، البيع، الشراء، كشف الحساب.
 */
data class DocCard(
    val letterhead: ShopLetterhead,
    val docType: String,         // e.g. "سند صرف", "سند قبض", "فاتورة بيع", "فاتورة شراء", "كشف حساب"
    val number: String,          // e.g. "668"
    val date: String,            // YYYY-MM-DD
    val accountHeader: String,   // e.g. "ح/: الصندوق" or "العميل: ..."
    val totalAmountText: String, // e.g. "YR 5,200"
    val rows: List<DocCardRow>,
    val balanceLine: String,     // e.g. "رصيدك الحالي هو: لكم 473,230 ريال"
    val showSignature: Boolean = true,
) {
    /** Compact JSON payload passed to the web canvas/print renderer. */
    fun toJson(): String = buildJsonObject {
        put("nameAr", letterhead.nameAr)
        put("nameEn", letterhead.nameEn)
        put("addressAr", letterhead.addressAr)
        put("addressEn", letterhead.addressEn)
        put("phones", letterhead.phones)
        put("logoText", letterhead.logoText)
        put("docType", docType)
        put("number", number)
        put("date", date)
        put("accountHeader", accountHeader)
        put("totalAmountText", totalAmountText)
        put("balanceLine", balanceLine)
        put("showSignature", showSignature)
        put("rows", JsonArray(rows.map { r ->
            buildJsonObject {
                put("account", r.account)
                put("note", r.note)
                put("amount", r.amount)
                put("currency", r.currency)
            }
        }))
    }.toString()

    /** Plain-text fallback when sharing without image/PDF support. */
    fun toPlainText(): String = buildString {
        appendLine(letterhead.nameAr + if (letterhead.nameEn.isNotBlank()) " — ${letterhead.nameEn}" else "")
        if (letterhead.addressAr.isNotBlank()) appendLine(letterhead.addressAr)
        if (letterhead.phones.isNotBlank()) appendLine("هاتف: ${letterhead.phones}")
        appendLine("----------------------------------------------")
        appendLine("$docType رقم #$number    التاريخ: $date")
        if (accountHeader.isNotBlank()) appendLine(accountHeader)
        if (totalAmountText.isNotBlank()) appendLine("المبلغ: $totalAmountText")
        appendLine("----------------------------------------------")
        appendLine("الحساب | البيان | المبلغ | العملة")
        rows.forEach { r -> appendLine("${r.account} | ${r.note} | ${r.amount} | ${r.currency}") }
        if (balanceLine.isNotBlank()) {
            appendLine("----------------------------------------------")
            appendLine("* $balanceLine")
        }
        if (showSignature) {
            appendLine()
            appendLine("توقيع المستلم: ________________")
        }
    }
}

/** Exact message template requested by the user for SMS and WhatsApp captions. */
object DocShareTemplate {
    /** Formats minor units (1 rial = 100) with thousands commas and no trailing `.00`. */
    fun formatAmount(minor: Money): String {
        val raw = minor.toFormattedMoney().substringBefore(" ")
        val negative = raw.startsWith("-")
        val clean = raw.removePrefix("-")
        val whole = clean.substringBefore(".")
        val frac = clean.substringAfter(".", "").trimEnd('0')
        val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
        val body = if (frac.isNotEmpty()) "$grouped.$frac" else grouped
        return if (negative) "-$body" else body
    }

    /** Formats a currency label for short table display (YR / SAR / USD). */
    fun currencyCode(currencyName: String): String = when {
        "سعودي" in currencyName || currencyName.equals("SAR", true) -> "SAR"
        "دولار" in currencyName || currencyName.equals("USD", true) -> "USD"
        else -> "YR"
    }

    /** Formats a balance direction from the counterparty's perspective. */
    fun balanceDirection(isCustomer: Boolean, balanceMinor: Money): String = when {
        balanceMinor <= 0L -> ""
        isCustomer -> "عليكم "
        else -> "لكم "
    }

    /**
     * Exact template:
     * إشعار من {المحل}:
     * {عليكم/لكم} {المبلغ} {العملة}
     * {نوع المستند} رقم #{الرقم}
     * {البيان}
     * رصيدكم الحالي: {لكم/عليكم} {الرصيد} {العملة}
     */
    fun message(
        shopName: String,
        movementDirection: String,   // "عليكم" | "لكم"
        amountText: String,          // e.g. "5,200"
        currency: String,            // e.g. "ريال"
        docType: String,             // e.g. "سند صرف"
        number: String,              // e.g. "668"
        note: String,                // e.g. "ايداع جيب الى حسابكم..."
        balanceDirection: String,    // "لكم" | "عليكم" | ""
        balanceText: String,         // e.g. "473,230"
    ): String = buildString {
        appendLine("إشعار من ${shopName.trim().ifBlank { "المحل" }}:")
        appendLine("${movementDirection.trim()} ${amountText.trim()} ${currency.trim()}")
        val num = number.trim().removePrefix("#")
        appendLine("${docType.trim()} رقم #$num")
        if (note.isNotBlank()) appendLine(note.trim())
        val balPrefix = if (balanceDirection.isBlank()) "" else "${balanceDirection.trim()} "
        append("رصيدكم الحالي: $balPrefix${balanceText.trim()} ${currency.trim()}")
    }

    fun forVoucher(
        letterhead: ShopLetterhead,
        voucherType: Voucher.VoucherType,
        number: String,
        date: String,
        partyName: String,
        isCustomer: Boolean,
        fundTitle: String,
        note: String,
        amountMinor: Money,
        balanceMinor: Money,
        currencyName: String = "ريال",
    ): Pair<DocCard, String> {
        val isPayment = voucherType == Voucher.VoucherType.PAYMENT
        val docType = if (isPayment) "سند صرف" else "سند قبض"
        val movDir = if (isPayment) "عليكم" else "لكم"
        val amtText = formatAmount(amountMinor)
        val balDir = balanceDirection(isCustomer, balanceMinor)
        val balText = formatAmount(balanceMinor.coerceAtLeast(0L))
        val curCode = currencyCode(currencyName)
        val shortCur = if (curCode == "YR") "ريال" else currencyName
        val cleanNum = number.removePrefix("#")
        val rowNote = note.ifBlank { docType }
        val card = DocCard(
            letterhead = letterhead,
            docType = docType,
            number = cleanNum,
            date = date,
            accountHeader = "ح/: ${fundTitle.ifBlank { "الصندوق" }}",
            totalAmountText = "$curCode $amtText",
            rows = listOf(DocCardRow(partyName.ifBlank { "—" }, rowNote, amtText, curCode)),
            balanceLine = "رصيدك الحالي هو: $balDir$balText $shortCur",
            showSignature = true,
        )
        val text = message(
            shopName = letterhead.nameAr,
            movementDirection = movDir,
            amountText = amtText,
            currency = shortCur,
            docType = docType,
            number = cleanNum,
            note = rowNote,
            balanceDirection = balDir.trim(),
            balanceText = balText,
        )
        return card to text
    }

    fun forInvoice(
        letterhead: ShopLetterhead,
        invoice: Invoice,
        date: String,
        balanceMinor: Money,
        currencyName: String = "ريال",
    ): Pair<DocCard, String> {
        val isCustomer = invoice.type == Invoice.InvoiceType.SALE || invoice.type == Invoice.InvoiceType.SALE_RETURN
        val docType = when (invoice.type) {
            Invoice.InvoiceType.SALE -> "فاتورة بيع"
            Invoice.InvoiceType.PURCHASE -> "فاتورة شراء"
            Invoice.InvoiceType.SALE_RETURN -> "مرتجع بيع"
            Invoice.InvoiceType.PURCHASE_RETURN -> "مرتجع شراء"
        }
        val movDir = when (invoice.type) {
            Invoice.InvoiceType.SALE, Invoice.InvoiceType.PURCHASE_RETURN -> "عليكم"
            Invoice.InvoiceType.PURCHASE, Invoice.InvoiceType.SALE_RETURN -> "لكم"
        }
        val amtText = formatAmount(invoice.totalAmount)
        val balDir = balanceDirection(isCustomer, balanceMinor)
        val balText = formatAmount(balanceMinor.coerceAtLeast(0L))
        val curCode = currencyCode(currencyName)
        val shortCur = if (curCode == "YR") "ريال" else currencyName
        val partyName = invoice.contactName.orEmpty().ifBlank { if (isCustomer) "عميل نقدي" else "مورد" }
        val rows = invoice.items.map { item ->
            val q = if (item.quantity % 1.0 == 0.0) item.quantity.toLong().toString() else item.quantity.toString()
            DocCardRow(
                account = item.productName,
                note = "$q × ${formatAmount(item.unitPrice)}",
                amount = formatAmount(item.total),
                currency = curCode,
            )
        }
        val summaryNote = buildString {
            append("${invoice.items.size} صنف")
            if (invoice.discount > 0L) append(" · خصم ${formatAmount(invoice.discount)}")
            if (invoice.taxAmount > 0L) append(" · ضريبة ${formatAmount(invoice.taxAmount)}")
            if (invoice.paidAmount > 0L) append(" · مدفوع ${formatAmount(invoice.paidAmount)}")
            if (invoice.notes.isNotBlank()) append(" · ${invoice.notes}")
        }
        val card = DocCard(
            letterhead = letterhead,
            docType = docType,
            number = invoice.id,
            date = date,
            accountHeader = (if (isCustomer) "العميل: " else "المورد: ") + partyName,
            totalAmountText = "$curCode $amtText",
            rows = rows.ifEmpty { listOf(DocCardRow(partyName, summaryNote, amtText, curCode)) },
            balanceLine = "رصيدك الحالي هو: $balDir$balText $shortCur",
            showSignature = true,
        )
        val text = message(
            shopName = letterhead.nameAr,
            movementDirection = movDir,
            amountText = amtText,
            currency = shortCur,
            docType = docType,
            number = invoice.id,
            note = summaryNote,
            balanceDirection = balDir.trim(),
            balanceText = balText,
        )
        return card to text
    }

    fun forStatement(
        letterhead: ShopLetterhead,
        contact: Contact,
        rows: List<ContactLedgerRow>,
        date: String,
        currencyName: String = "ريال",
    ): Pair<DocCard, String> {
        val isCustomer = contact.type == Contact.ContactType.CUSTOMER
        val curCode = currencyCode(currencyName)
        val shortCur = if (curCode == "YR") "ريال" else currencyName
        val balDir = balanceDirection(isCustomer, contact.balance)
        val balText = formatAmount(contact.balance.coerceAtLeast(0L))
        val docRows = rows.takeLast(40).map { r ->
            val movAmt = if (r.charge > 0L) "+${formatAmount(r.charge)}" else "-${formatAmount(r.settle)}"
            DocCardRow(
                account = r.label,
                note = listOf(personalDate(r.timestamp), r.reference, r.note).filter { it.isNotBlank() }.joinToString(" · "),
                amount = movAmt,
                currency = curCode,
            )
        }
        val summary = ContactLedger.summary(rows)
        val note = "فواتير: ${summary.invoices} · سندات: ${summary.vouchers} · مستحق: ${formatAmount(summary.totalCharges)} · مسدد: ${formatAmount(summary.totalSettled)}"
        val card = DocCard(
            letterhead = letterhead,
            docType = "كشف حساب",
            number = contact.id,
            date = date,
            accountHeader = (if (isCustomer) "العميل: " else "المورد: ") + contact.name,
            totalAmountText = "$curCode $balText",
            rows = docRows.ifEmpty { listOf(DocCardRow(contact.name, "لا توجد حركات", "0", curCode)) },
            balanceLine = "رصيدك الحالي هو: $balDir$balText $shortCur",
            showSignature = true,
        )
        val text = message(
            shopName = letterhead.nameAr,
            movementDirection = if (balDir.isBlank()) "رصيد" else balDir.trim(),
            amountText = balText,
            currency = shortCur,
            docType = "كشف حساب",
            number = contact.id,
            note = note,
            balanceDirection = balDir.trim(),
            balanceText = balText,
        )
        return card to text
    }

    /** Phone normalization for SMS (`sms:`) and WhatsApp (`wa.me/` / `jid`). */
    fun cleanPhoneForIntent(raw: String): String {
        val ascii = raw.filter { it.isDigit() || it in '٠'..'٩' || it in '۰'..'۹' }.map { ch ->
            when (ch) {
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                else -> ch
            }
        }.joinToString("")
        return when {
            ascii.isEmpty() -> ""
            ascii.length == 9 && ascii.startsWith("7") -> "967$ascii"
            ascii.length == 10 && ascii.startsWith("07") -> "967${ascii.drop(1)}"
            else -> ascii
        }
    }
}
