package com.oyoplast.myoyobusinessapp.data

/**
 * OYO-VCH-07: the Money (minor units, 1 rial = 100) that a voucher posts for a typed amount.
 * [foreign] means the typed amount is in a foreign currency and [rate] converts it to rials.
 */
internal fun voucherAmountMinor(amountText: String, rate: Double = 0.0, foreign: Boolean = false): Long? {
    val units = parsePersonalMoney(amountText) ?: return null
    val entered = if (foreign) (units * rate).toLong() else units
    return entered * 10L
}
