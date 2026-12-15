package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private fun launchConnect() { js("globalThis.oyoOpenConnect()") }
@Composable internal actual fun connectLauncher(): (() -> Unit)? = { launchConnect() }

private fun redeemCode(code: String, done: (String) -> Unit) { js("globalThis.oyoRedeem(code,done)") }

@Composable
internal actual fun postingReader(): suspend (String) -> String = { code ->
    suspendCoroutine { continuation -> redeemCode(code) { continuation.resume(it) } }
}
