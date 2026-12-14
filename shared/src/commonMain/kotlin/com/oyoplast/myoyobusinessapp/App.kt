package com.oyoplast.myoyobusinessapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.oyoplast.myoyobusinessapp.ui.MainAppScreen
import com.oyoplast.myoyobusinessapp.data.BusinessStore

@Composable
fun App(storage: BusinessStore? = null, personalStorage: BusinessStore? = null) {
    MainAppScreen(storage, personalStorage)
}

@Preview
@Composable
fun OyoPreview() { App() }
