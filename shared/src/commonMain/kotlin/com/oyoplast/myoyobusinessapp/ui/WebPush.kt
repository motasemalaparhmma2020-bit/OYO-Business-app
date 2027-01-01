package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.staticCompositionLocalOf

/** Browser push permission and server registration are separate, observable states. */
internal enum class WebPushState {
    PermissionRequired, Blocked, Unavailable, AwaitingRegistration, Registering, Registered
}

internal val LocalWebPushState = staticCompositionLocalOf<WebPushState?> { null }

/** Non-null on web: explicit permission gesture or manual registration retry. */
internal val LocalWebPushEnabler = staticCompositionLocalOf<(() -> Unit)?> { null }
