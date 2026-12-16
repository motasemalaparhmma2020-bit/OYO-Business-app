package com.oyoplast.myoyobusinessapp

internal actual fun readBookValue(key: String): String? =
    js("globalThis.localStorage.getItem(key)")
internal actual fun writeBookValue(key: String, value: String): Unit =
    js("globalThis.localStorage.setItem(key, value)")
