package com.oyoplast.myoyobusinessapp.data

/** Navigation metadata and extra shops never replace either legacy database. */
class DeviceBooks(private val open: (String) -> BusinessStore) {
    companion object {
        const val PERSONAL = "personal"
        const val BUSINESS = "business"
    }

    private val index by lazy { open("shops") }
    private val recent by lazy { open("recent") }

    fun names(): List<String> = index.load()?.split('\n').orEmpty()
    fun last(): String? = recent.load()
    fun select(id: String) {
        val old = recent.load()
        if (old != id) check(recent.compareAndSet(old, id))
    }

    // Names are display-only. Immutable random IDs keep books separate even across tabs.
    fun addShop(label: String): String {
        val name = label.trim()
        require(name.length in 1..48 && name.none { it.isISOControl() })
        val old = index.load()
        val rows = old?.split('\n').orEmpty()
        require(rows.none { it.substringAfter(':') == name })
        val id = "shop_" + kotlin.random.Random.nextLong().toULong().toString(16) +
            "_" + kotlin.random.Random.nextLong().toULong().toString(16)
        check(index.compareAndSet(old, (rows + "$id:$name").joinToString("\n")))
        return id
    }

    fun shop(id: String): BusinessStore {
        require(Regex("shop_[a-f0-9]+_[a-f0-9]+").matches(id))
        require(names().any { it.substringBefore(':') == id })
        return open(id)
    }
}
