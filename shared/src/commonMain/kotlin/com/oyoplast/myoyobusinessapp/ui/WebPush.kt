package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Non-null only on the web build: asks the browser for notification permission and
 * registers the Web Push subscription. Android uses native FCM instead.
 */
internal val LocalWebPushEnabler = staticCompositionLocalOf<(() -> Unit)?> { null }
