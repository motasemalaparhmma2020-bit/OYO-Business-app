package com.oyoplast.myoyobusinessapp.data

@JsFun("() => globalThis.localStorage.getItem('oyo.business.v1')")
private external fun readLocal(): String?

@JsFun("(value) => globalThis.localStorage.setItem('oyo.business.v1', value)")
private external fun writeLocal(value: String): Unit

actual fun platformBusinessStore(): BusinessStore? = object : BusinessStore {
    override fun load(): String? = readLocal()
    override fun compareAndSet(expected: String?, next: String): Boolean {
        if (readLocal() != expected) return false
        writeLocal(next)
        return true
    }
}
