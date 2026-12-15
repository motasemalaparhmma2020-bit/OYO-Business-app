package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable

private fun launchConnect() { js("globalThis.oyoOpenConnect()") }
@Composable internal actual fun connectLauncher(): (() -> Unit)? = { launchConnect() }
