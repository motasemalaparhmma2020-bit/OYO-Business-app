package com.oyoplast.myoyobusinessapp

import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import com.oyoplast.myoyobusinessapp.data.platformBusinessStore
import com.oyoplast.myoyobusinessapp.data.openPersonalBrowserStore
import com.oyoplast.myoyobusinessapp.data.PersonalStoreSession
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val store = platformBusinessStore()
    ComposeViewport {
        var result by remember { mutableStateOf<Result<PersonalStoreSession>?>(null) }
        LaunchedEffect(Unit) {
            result = runCatching { openPersonalBrowserStore() }
        }
        val current = result
        if (current != null) App(store, null, current.getOrNull(), current.isFailure)
    }
}
