package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

@JsFun("() => globalThis.oyoOpenConnect()")
private external fun launchConnect()
@Composable internal actual fun connectLauncher(): (() -> Unit)? = { launchConnect() }

@JsFun("(code,done) => { globalThis.oyoRedeem(code,done); }")
private external fun redeemCode(code: String, done: (String) -> Unit)

@Composable
internal actual fun postingReader(): suspend (String) -> String = { code ->
    suspendCoroutine { continuation -> redeemCode(code) { continuation.resume(it) } }
}
