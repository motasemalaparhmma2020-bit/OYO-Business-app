package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable

@JsFun("() => globalThis.oyoOpenConnect()")
private external fun launchConnect()
@Composable internal actual fun connectLauncher(): (() -> Unit)? = { launchConnect() }
