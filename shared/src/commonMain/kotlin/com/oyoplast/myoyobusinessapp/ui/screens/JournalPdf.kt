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
        balanceLine = entry.description,
        showSignature = true,
    )
}
