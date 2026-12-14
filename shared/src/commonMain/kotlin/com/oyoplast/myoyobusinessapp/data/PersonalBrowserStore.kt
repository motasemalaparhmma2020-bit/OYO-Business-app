package com.oyoplast.myoyobusinessapp.data

/** Opens the independent personal browser database. Android uses its existing SQLite store. */
expect suspend fun openPersonalBrowserStore(): PersonalStoreSession
