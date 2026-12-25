package com.oyoplast.myoyobusinessapp.data

/** Navigation metadata and extra shops never replace either legacy database. */
class DeviceBooks(private val open: (String) -> BusinessStore) {
    companion object {
        const val PERSONAL = "personal"
        const val BUSINESS = "business"
    }

    private val index by lazy { open("shops") }
    private val recent by lazy { open("recent") }
    private val settings by lazy { open("settings") }

    /** Small per-device preferences (UI choices only, never financial data). */
    fun setting(key: String): String? {
        require(key.isNotBlank() && key.none { it == '=' || it == '\n' })
        return settings.load()?.lineSequence()?.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')
    }

    fun saveSetting(key: String, value: String): Boolean {
        require(key.isNotBlank() && key.none { it == '=' || it == '\n' })
        require(value.none { it == '\n' })
        val old = settings.load()
        val rows = old?.split('\n').orEmpty().filter { it.isNotEmpty() && !it.startsWith("$key=") }
        val next = (rows + "$key=$value").joinToString("\n")
        return settings.compareAndSet(old, next)
    }

    /** Atomically bind the same verified identity and opt in to independent snapshot sync. */
    fun activateSync(scope: String, owner: String): Boolean {
        require(scope==PERSONAL || scope==BUSINESS || Regex("shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}").matches(scope))
        require(Regex("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}").matches(owner))
        val old=settings.load()
        val rows=old?.split('\n').orEmpty().filter { it.isNotEmpty() }
        val boundKey="connect.book.$scope="
        val syncKey="sync.enabled.$scope="
        val previous=rows.firstOrNull { it.startsWith(boundKey) }?.substringAfter('=').orEmpty()
        if(previous.isNotBlank() && previous!=owner)return false
        val next=(rows.filterNot { it.startsWith(boundKey)||it.startsWith(syncKey) }+
            listOf("$boundKey$owner","$syncKey"+"yes")).joinToString("\n")
        return settings.compareAndSet(old,next)
    }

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

    /** Import only the identity of a server-owned branch. Never replace its local ledger. */
    fun importShop(id: String, label: String): Boolean {
        require(Regex("shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}").matches(id))
        val name=label.trim()
        require(name.length in 1..48 && name.none { it.isISOControl() })
        val old=index.load()
        val rows=old?.split('\n').orEmpty().filter { it.isNotBlank() }
        if(rows.any { it.substringBefore(':')==id })return true
        return index.compareAndSet(old,(rows+"$id:$name").joinToString("\n"))
    }

    /** OYO-DEL-01: delete one extra shop: drop it from the list, clear its stored book and its
     *  recent pointer. Other shops and the main book are untouched. Returns false if it is missing. */
    fun removeShop(id: String): Boolean {
        require(Regex("shop_[a-f0-9]+_[a-f0-9]+").matches(id))
        val old = index.load()
        val rows = old?.split('\n').orEmpty().filter { it.isNotBlank() }
        if (rows.none { it.substringBefore(':') == id }) return false
        val next = rows.filterNot { it.substringBefore(':') == id }.joinToString("\n")
        if (!index.compareAndSet(old, next)) return false
        if (recent.load() == id) recent.compareAndSet(id, "")
        runCatching { val store = open(id); store.compareAndSet(store.load(), "") }
        return true
    }

    fun shop(id: String): BusinessStore {
        require(Regex("shop_[a-f0-9]+_[a-f0-9]+").matches(id))
        require(names().any { it.substringBefore(':') == id })
        return open(id)
    }
}
