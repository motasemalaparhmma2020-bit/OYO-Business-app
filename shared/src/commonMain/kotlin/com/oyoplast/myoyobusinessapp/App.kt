package com.oyoplast.myoyobusinessapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.oyoplast.myoyobusinessapp.ui.MainAppScreen
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.PersonalStoreSession

@Composable
fun App(storage: BusinessStore? = null, personalStorage: BusinessStore? = null,
    personalSession: PersonalStoreSession? = null, personalStorageFailed: Boolean = false,
    books: com.oyoplast.myoyobusinessapp.data.DeviceBooks? = null, retryWeb: (() -> Unit)? = null) {
    MainAppScreen(storage, personalStorage, personalSession, personalStorageFailed, books, retryWeb)
}

@Preview
@Composable
fun OyoPreview() { App() }
