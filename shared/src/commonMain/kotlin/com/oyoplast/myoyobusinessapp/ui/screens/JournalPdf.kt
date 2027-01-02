package com.oyoplast.myoyobusinessapp.ui.screens

import com.oyoplast.myoyobusinessapp.data.DocCard
import com.oyoplast.myoyobusinessapp.data.DocCardRow
import com.oyoplast.myoyobusinessapp.data.ShopLetterhead
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.JournalEntry

/** يبني بطاقة PDF «قيود يومية» من قيد محاسبي (الرأس من ترويسة المحل + جدول الحسابات). */
internal fun journalCard(letterhead: ShopLetterhead, entry: JournalEntry, accountName: String): DocCard {
    val rows = entry.lines.map { line ->
        val amount = if (line.debit > 0) line.debit else line.credit
        DocCardRow(
            account = line.accountName.ifBlank { line.accountId },
            note = if (line.debit > 0) "عليكم (مدين)" else "لكم (دائن)",
            amount = amount.rials(),
            currency = "ريال",
        )
    }
    val total = entry.lines.sumOf { it.debit }
    return DocCard(
        letterhead = letterhead,
        docType = "قيود يومية",
        number = entry.id.takeLast(8),
        date = personalDate(entry.timestamp),
        accountHeader = "الحساب: $accountName",
        totalAmountText = "YR " + total.rials(),
        rows = rows,
        balanceLine = "المبلغ بالكلمات: " + arabicAmountWords(total) + " ريال — " + entry.description,
        showSignature = true,
    )
}


/** تفقيط المبلغ بالعربية (لأغراض المستندات الرسمية). */
internal fun arabicAmountWords(amount: Long): String {
    if (amount == 0L) return "صفر"
    val ones = arrayOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة")
    val teens = arrayOf("عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر")
    val tens = arrayOf("", "", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
    val hundreds = arrayOf("", "مئة", "مئتان", "ثلاثمئة", "أربعمئة", "خمسمئة", "ستمئة", "سبعمئة", "ثمانمئة", "تسعمئة")

    fun under1000(n: Long): String {
        val h = (n / 100).toInt()
        val r = (n % 100).toInt()
        val parts = ArrayList<String>()
        if (h > 0) parts.add(hundreds[h])
        if (r in 10..19) parts.add(teens[r - 10])
        else {
            val t = r / 10
            val o = r % 10
            if (o > 0) parts.add(ones[o])
            if (t > 0) parts.add(tens[t])
        }
        return parts.joinToString(" و")
    }

    val scales = arrayOf("", "ألف", "مليون", "مليار", "تريليون")
    val groups = ArrayList<Long>()
    var n = amount
    while (n > 0) { groups.add(n % 1000); n /= 1000 }
    val out = ArrayList<String>()
    for (i in groups.indices.reversed()) {
        val g = groups[i]
        if (g == 0L) continue
        if (i == 0) out.add(under1000(g))
        else if (g == 1L) out.add(scales[i])
        else if (g == 2L) out.add(scales[i] + "ان")
        else out.add(under1000(g) + " " + scales[i])
    }
    return out.joinToString(" و")
}
