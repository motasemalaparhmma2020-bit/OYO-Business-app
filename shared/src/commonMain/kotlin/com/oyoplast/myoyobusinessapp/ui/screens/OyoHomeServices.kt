package com.oyoplast.myoyobusinessapp.ui.screens

/** One real destination that can appear in the home services grid. */
internal data class OyoHomeService(val id: String, val label: String, val icon: String, val tab: Int)

internal val OyoHomeServiceCatalog = listOf(
    OyoHomeService("pos", "نقطة البيع", "calculator", 1),
    OyoHomeService("sales", "المبيعات", "chart", 11),
    OyoHomeService("purchase", "المشتريات", "cart", 3),
    OyoHomeService("inventory", "المخزون", "boxes", 2),
    OyoHomeService("contacts", "العملاء", "people", 4),
    OyoHomeService("reports", "التقارير", "report", 5),
    OyoHomeService("receipt", "سند قبض", "hand", 13),
    OyoHomeService("payment", "سند صرف", "transfer", 14),
    OyoHomeService("funds", "الصناديق", "wallet", 7),
    OyoHomeService("currencies", "العملات", "coins", 16),
    OyoHomeService("journal", "سجل الحركات", "list", 9),
)

internal val DefaultHomeServiceIds = listOf("pos", "sales", "purchase", "inventory", "contacts", "reports")
private val LegacyDefaultHomeServiceIds = listOf("pos", "purchase", "receipt", "payment", "inventory", "reports")
internal const val MinHomeServices = 3
internal const val MaxHomeServices = 9

/** Parses a stored comma list, ignoring unknown ids and falling back to the default grid. */
internal fun parseHomeServiceIds(raw: String?): List<String> {
    val valid = OyoHomeServiceCatalog.map { it.id }.toSet()
    val parsed = raw?.split(',')?.map { it.trim() }?.filter { it in valid }?.distinct().orEmpty().take(MaxHomeServices)
    if (parsed == LegacyDefaultHomeServiceIds) return DefaultHomeServiceIds
    return if (parsed.size >= MinHomeServices) parsed else DefaultHomeServiceIds
}
