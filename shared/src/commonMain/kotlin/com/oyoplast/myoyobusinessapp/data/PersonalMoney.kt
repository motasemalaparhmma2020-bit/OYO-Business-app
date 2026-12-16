package com.oyoplast.myoyobusinessapp.data

/** Existing snapshots store whole rials. New profiles use hundredths without floating point. */
enum class PersonalCurrency(val title: String, val symbol: String) {
    YER("ريال يمني", "ر.ي"),
    SAR("ريال سعودي", "ر.س"),
    USD("دولار أمريكي", "USD")
}

internal fun parsePersonalMoney(input: String, minor: Boolean = true): Long? {
    val raw = input.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
        .replace('٫', '.').replace('٬', ',')
    if (!Regex("([0-9]+|[0-9]{1,3}(,[0-9]{3})+)([.][0-9]{1,2})?").matches(raw)) return null
    val whole = raw.substringBefore('.').replace(",", "")
    if (!minor) return if ('.' in raw) null else whole.toLongOrNull()
    return (whole + raw.substringAfter('.', "").padEnd(2, '0')).toLongOrNull()
}
