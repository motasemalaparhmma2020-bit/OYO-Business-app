package com.oyoplast.myoyobusinessapp

import androidx.compose.ui.ExperimentalComposeUiApi
import com.oyoplast.myoyobusinessapp.data.platformBusinessStore
import com.oyoplast.myoyobusinessapp.data.platformPersonalStore
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val store = platformBusinessStore()
    val personalStore = platformPersonalStore()
    ComposeViewport {
        App(store, personalStore)
    }
}
