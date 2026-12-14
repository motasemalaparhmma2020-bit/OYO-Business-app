package com.oyoplast.myoyobusinessapp.data

import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private fun bridgeOpen(callback: (String) -> Unit): Unit { js("globalThis.oyoPersonalStorage.open(callback)") }
private fun bridgeCas(expected: String?, next: String, callback: (Boolean) -> Unit): Unit {
    js("globalThis.oyoPersonalStorage.cas(expected, next, callback)")
}
private suspend fun callOpen(): String = suspendCoroutine { continuation ->
    bridgeOpen { result -> continuation.resume(result) }
}
private suspend fun callCas(expected: String?, next: String): Boolean = suspendCoroutine { continuation ->
    bridgeCas(expected, next) { result -> continuation.resume(result) }
}
actual suspend fun openPersonalBrowserStore(): PersonalStoreSession {
    val result = callOpen()
    require(result == "N" || result.startsWith("V")) { "Personal IndexedDB unavailable" }
    return PersonalStoreSession(object : PersonalAsyncStore {
        override suspend fun compareAndSet(expected: String?, next: String): Boolean = callCas(expected, next)
    }, if (result == "N") null else result.drop(1))
}
