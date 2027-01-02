package com.oyoplast.myoyobusinessapp

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.ExperimentalComposeUiApi
import com.oyoplast.myoyobusinessapp.data.platformBusinessStore
import com.oyoplast.myoyobusinessapp.data.openPersonalBrowserStore
import com.oyoplast.myoyobusinessapp.data.PersonalStoreSession
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // OYO-PREVIEW-01: static screenshots of one screen (?preview=purchase). Removal before merge.
    if (oyoPreviewName() == "purchase") {
        ComposeViewport { PurchaseInvoicePreview() }
        return
    }
    val store = platformBusinessStore()
    val books = com.oyoplast.myoyobusinessapp.data.DeviceBooks { id ->
        object : com.oyoplast.myoyobusinessapp.data.BusinessStore {
            private val key = "oyo.local.v1.$id"
            override fun load(): String? = readBookValue(key)
            override fun compareAndSet(expected: String?, next: String): Boolean {
                if (load() != expected) return false
                writeBookValue(key,next)
                return true
            }
        }
    }
    ComposeViewport {
        var result by remember { mutableStateOf<Result<PersonalStoreSession>?>(null) }
        var attempt by remember { mutableStateOf(0) }
        LaunchedEffect(attempt) {
            result = runCatching { openPersonalBrowserStore() }
        }
        val current = result
        if (current != null) com.oyoplast.myoyobusinessapp.ui.WebGoogleProviders {
            App(store, null, current.getOrNull(), current.isFailure, books) { attempt++ }
        }
        else Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            BasicText("جاري فتح بيانات أويو المحلية…")
        }
    }
}

internal expect fun oyoPreviewName(): String?
internal expect fun readBookValue(key: String): String?
internal expect fun writeBookValue(key: String, value: String)
