package com.oyoplast.myoyobusinessapp.data

/**
 * Parses "YYYY-MM-DD" into the last millisecond of that day in Yemen time (UTC+3).
 * Returns null for malformed or impossible dates (e.g. 2027-02-31).
 */
fun parseExpiryDate(text: String): Long? {
    val parts = text.trim().split("-")
    if (parts.size != 3) return null
    if (parts[0].length != 4 || parts[1].length !in 1..2 || parts[2].length !in 1..2) return null
    if (!parts.all { p -> p.all { it in '0'..'9' } }) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (y !in 2000..2200 || m !in 1..12 || d !in 1..31) return null
    val days = daysFromCivil(y, m, d)
    if (civilFromDays(days) != Triple(y, m, d)) return null
    return days * 86_400_000L - 10_800_000L + 86_399_999L
}

private fun daysFromCivil(y: Int, m: Int, d: Int): Long {
    var year = y.toLong()
    val month = m.toLong()
    val day = d.toLong()
    if (month <= 2) year -= 1
    val era = (if (year >= 0) year else year - 399) / 400
    val yoe = year - era * 400
    val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}

private fun civilFromDays(z0: Long): Triple<Int, Int, Int> {
    val z = z0 + 719468
    val era = (if (z >= 0) z else z - 146096) / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = mp + if (mp < 10) 3 else -9
    return Triple((y + if (m <= 2) 1 else 0).toInt(), m.toInt(), d.toInt())
}
