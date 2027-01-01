package com.oyoplast.myoyobusinessapp.ui.screens

/** One real destination that can appear in the home services grid. */
internal data class OyoHomeService(val id: String, val label: String, val icon: String, val tab: Int)

/**
 * Every tile the customer can put on the home screen. The first six are the default set
 * (المبيعات، المشتريات، قبض/صرف، العملاء والموردون، الأصناف، قيد يومي) and the rest are extras.
 */
internal val OyoHomeServiceCatalog = listOf(
    OyoHomeService("sales", "المبيعات", "chart", 11),
    OyoHomeService("purchase", "المشتريات", "cart", 3),
    OyoHomeService("vouchers", "سند قبض/صرف", "receipt", 45),
    OyoHomeService("services", "الخدمات", "grid", 15),
    OyoHomeService("subscription", "الاشتراك", "spark", 47),
    OyoHomeService("support", "الدعم", "support", 48),
    OyoHomeService("contacts", "العملاء والموردون", "people", 4),
    OyoHomeService("items", "الأصناف", "boxes", 26),
    OyoHomeService("journal", "قيد يومي", "edit", 9),
    OyoHomeService("pos", "نقطة البيع", "calculator", 1),
    OyoHomeService("inventory", "المخزون", "boxes", 2),
    OyoHomeService("reports", "التقارير", "report", 5),
    OyoHomeService("funds", "الصناديق", "wallet", 7),
    OyoHomeService("currencies", "العملات", "coins", 16),
)

internal val DefaultHomeServiceIds = listOf("sales", "purchase", "vouchers", "contacts", "items", "journal", "subscription", "services")
private val LegacyDefaultHomeServiceIds = listOf("pos", "purchase", "inventory", "reports")
private val OlderDefaultHomeServiceIds = listOf("pos", "sales", "purchase", "inventory", "contacts", "reports")
internal const val MinHomeServices = 3
internal val MaxHomeServices: Int get() = OyoHomeServiceCatalog.size

/** Parses a stored comma list, ignoring unknown ids and falling back to the default grid. */
internal fun parseHomeServiceIds(raw: String?): List<String> {
    val valid = OyoHomeServiceCatalog.map { it.id }.toSet()
    val parsed = raw?.split(',')?.map { it.trim() }?.filter { it in valid }?.distinct().orEmpty().take(MaxHomeServices)
    if (parsed == LegacyDefaultHomeServiceIds || parsed == OlderDefaultHomeServiceIds) return DefaultHomeServiceIds
    return if (parsed.size >= MinHomeServices) parsed else DefaultHomeServiceIds
}
