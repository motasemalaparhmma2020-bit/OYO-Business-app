package com.oyoplast.myoyobusinessapp.ui.screens

/** One real destination that can appear in the home services grid. */
internal data class OyoHomeService(val id: String, val label: String, val icon: String, val tab: Int)

internal val OyoHomeServiceCatalog = listOf(
    OyoHomeService("pos", "نقطة البيع", "cart", 1),
    OyoHomeService("purchase", "فاتورة شراء", "receipt", 3),
    OyoHomeService("receipt", "سند قبض", "hand", 13),
    OyoHomeService("payment", "سند صرف", "transfer", 14),
    OyoHomeService("inventory", "المخزون", "box", 2),
    OyoHomeService("reports", "التقارير", "chart", 5),
    OyoHomeService("contacts", "العملاء والموردون", "person", 4),
    OyoHomeService("funds", "الصناديق", "wallet", 7),
    OyoHomeService("currencies", "العملات", "coins", 16),
    OyoHomeService("journal", "سجل الحركات", "list", 9),
)

internal val DefaultHomeServiceIds = listOf("pos", "purchase", "receipt", "payment", "inventory", "reports")
internal const val MinHomeServices = 3
internal const val MaxHomeServices = 9

/** Parses a stored comma list, ignoring unknown ids and falling back to the default grid. */
internal fun parseHomeServiceIds(raw: String?): List<String> {
    val valid = OyoHomeServiceCatalog.map { it.id }.toSet()
    val parsed = raw?.split(',')?.map { it.trim() }?.filter { it in valid }?.distinct().orEmpty().take(MaxHomeServices)
    return if (parsed.size >= MinHomeServices) parsed else DefaultHomeServiceIds
}
