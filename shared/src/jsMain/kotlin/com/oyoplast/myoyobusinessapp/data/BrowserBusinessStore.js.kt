package com.oyoplast.myoyobusinessapp.data

private fun readLocal(): String? = js("globalThis.localStorage.getItem('oyo.business.v1')")
private fun writeLocal(value: String): Unit { js("globalThis.localStorage.setItem('oyo.business.v1', value)") }

actual fun platformBusinessStore(): BusinessStore? = object : BusinessStore {
    override fun load(): String? = readLocal()
    override fun compareAndSet(expected: String?, next: String): Boolean {
        if (readLocal() != expected) return false
        writeLocal(next)
        return true
    }
}

private fun readPersonal(): String? = js("globalThis.localStorage.getItem('oyo.personal.v1')")
private fun writePersonal(value: String): Unit { js("globalThis.localStorage.setItem('oyo.personal.v1', value)") }
actual fun platformPersonalStore(): BusinessStore? = object : BusinessStore {
    override fun load(): String? = readPersonal()
    override fun compareAndSet(expected: String?, next: String): Boolean {
        if (readPersonal() != expected) return false
        writePersonal(next)
        return true
    }
}
