@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import com.oyoplast.myoyobusinessapp.data.personalDate
import kotlin.time.Instant

/** OYO-REPORT-03 (B7): the same ranges for every period report, in Yemen time (UTC+3, no DST). */
internal enum class ReportPeriod(val label: String) {
    TODAY("اليوم"), WEEK("آخر 7 أيام"), MONTH("هذا الشهر"), QUARTER("هذا الربع"), YEAR("هذه السنة"), ALL("كل الفترات")
}

internal const val REPORT_TZ = 10_800_000L
internal const val REPORT_DAY = 86_400_000L

internal fun twoDigits(value: Int): String = if (value < 10) "0" + value else value.toString()

/** Local midnight of an ISO date (YYYY-MM-DD) in Yemen time. */
internal fun oyoMidnight(date: String): Long? =
    runCatching { Instant.parse(date + "T00:00:00Z").toEpochMilliseconds() - REPORT_TZ }.getOrNull()

internal fun reportPeriodStart(now: Long, period: ReportPeriod): Long {
    val today = personalDate(now)                       // YYYY-MM-DD in Yemen time
    val year = today.take(4).toIntOrNull() ?: return 0L
    val month = today.substring(5, 7).toIntOrNull() ?: return 0L
    return when (period) {
        ReportPeriod.TODAY -> ((now + REPORT_TZ) / REPORT_DAY) * REPORT_DAY - REPORT_TZ
        ReportPeriod.WEEK -> ((now + REPORT_TZ) / REPORT_DAY) * REPORT_DAY - REPORT_TZ - 6 * REPORT_DAY
        ReportPeriod.MONTH -> oyoMidnight(year.toString() + "-" + twoDigits(month) + "-01") ?: 0L
        ReportPeriod.QUARTER -> oyoMidnight(year.toString() + "-" + twoDigits(((month - 1) / 3) * 3 + 1) + "-01") ?: 0L
        ReportPeriod.YEAR -> oyoMidnight(year.toString() + "-01-01") ?: 0L
        ReportPeriod.ALL -> 0L
    }
}
