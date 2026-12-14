package com.oyoplast.myoyobusinessapp.data

actual suspend fun openPersonalBrowserStore(): PersonalStoreSession = error("Android uses SQLite")
