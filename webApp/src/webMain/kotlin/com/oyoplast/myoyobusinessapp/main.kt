package com.oyoplast.myoyobusinessapp

import androidx.compose.ui.ExperimentalComposeUiApi
import com.oyoplast.myoyobusinessapp.data.platformBusinessStore
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val store = platformBusinessStore()
    ComposeViewport {
        App(store)
    }
}
