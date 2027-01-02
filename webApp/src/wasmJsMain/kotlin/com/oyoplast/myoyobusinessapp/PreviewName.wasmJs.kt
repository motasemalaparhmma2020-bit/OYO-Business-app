package com.oyoplast.myoyobusinessapp

// OYO-PREVIEW-01: temporary preview hook for static screenshots.
internal actual fun oyoPreviewName(): String? =
    js("(globalThis.location && globalThis.location.search || '').indexOf('preview=purchase') >= 0 ? 'purchase' : null")
