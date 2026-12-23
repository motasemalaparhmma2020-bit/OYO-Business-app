package com.oyoplast.myoyobusinessapp.data

/**
 * Public subscriber profile collected by the onboarding wizard. The subscriber
 * directory is keyed by phone, so every other subscriber who searches this
 * number sees these fields. Country is fixed to Yemen.
 */
data class ShopProfile(
    val activity: String = "",
    val activityType: String = "",
    val shopName: String = "",
    val ownerName: String = "",
    val shopPhone: String = "",
    val governorate: String = "",
    val district: String = "",
    val azla: String = "",
    val area: String = "",
    val market: String = "",
) {
    companion object {
        const val COUNTRY = "YE"
        const val COUNTRY_LABEL = "اليمن"
        const val TYPE_WHOLESALE = "wholesale"
        const val TYPE_RETAIL = "retail"
        const val TYPE_BOTH = "both"
        val activityTypes = listOf(
            TYPE_BOTH to "جملة وتجزئة",
            TYPE_RETAIL to "تجزئة",
            TYPE_WHOLESALE to "جملة",
        )
    }

    val activityTypeLabel: String
        get() = activityTypes.firstOrNull { it.first == activityType }?.second.orEmpty()

    val addressLine: String
        get() = listOf(governorate, district, azla, area, market).filter { it.isNotBlank() }.joinToString(" · ")

    fun isComplete(): Boolean = activity.isNotBlank() && activityTypes.any { it.first == activityType } &&
        shopName.isNotBlank() && ownerName.isNotBlank() && shopPhone.isNotBlank() &&
        governorate.isNotBlank() && district.isNotBlank() && azla.isNotBlank() &&
        area.isNotBlank() && market.isNotBlank()

    fun isBlank(): Boolean = activity.isBlank() && shopName.isBlank() && ownerName.isBlank() &&
        shopPhone.isBlank() && governorate.isBlank() && market.isBlank()
}

/** Stores the profile per book inside the device settings store (no ledger data). */
object ShopProfileStore {
    private val fields = listOf(
        "activity", "activityType", "shopName", "ownerName", "shopPhone",
        "governorate", "district", "azla", "area", "market",
    )

    fun load(books: DeviceBooks?, scope: String): ShopProfile {
        if (books == null || scope.isBlank()) return ShopProfile()
        fun read(key: String): String = runCatching { books.setting("profile.$scope.$key") }.getOrNull().orEmpty()
        return ShopProfile(
            activity = read("activity"), activityType = read("activityType"), shopName = read("shopName"),
            ownerName = read("ownerName"), shopPhone = read("shopPhone"), governorate = read("governorate"),
            district = read("district"), azla = read("azla"), area = read("area"), market = read("market"),
        )
    }

    fun save(books: DeviceBooks?, scope: String, profile: ShopProfile): Boolean {
        if (books == null || scope.isBlank()) return false
        val values = listOf(
            profile.activity, profile.activityType, profile.shopName, profile.ownerName, profile.shopPhone,
            profile.governorate, profile.district, profile.azla, profile.area, profile.market,
        )
        var ok = true
        fields.zip(values).forEach { (key, value) ->
            val clean = value.replace('\n', ' ').trim()
            ok = runCatching { books.saveSetting("profile.$scope.$key", clean) }.getOrDefault(false) && ok
        }
        return ok
    }
}
