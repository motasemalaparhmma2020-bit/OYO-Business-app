package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher

/** OYO-NOTICE-05: one voucher has two sides. A notice describes the sender's side, so the receiver
 *  books the mirror: a receipt by the sender is a payment by the receiver and the other way round.
 *  The mirror also fixes which contact type the receiver's book expects for that voucher. */
internal data class NoticeMirror(
    val voucher: Voucher.VoucherType,
    val party: Contact.ContactType,
    val title: String
)

internal fun mirrorOfSenderReceipt(senderReceipt: Boolean): NoticeMirror =
    if (senderReceipt) NoticeMirror(Voucher.VoucherType.PAYMENT, Contact.ContactType.SUPPLIER, "سند صرف")
    else NoticeMirror(Voucher.VoucherType.RECEIPT, Contact.ContactType.CUSTOMER, "سند قبض")

/** Digits only, last nine — the same shape the books compare phone numbers with. */
internal fun phoneKey(raw: String): String = raw.filter { it.isDigit() }.takeLast(9)
