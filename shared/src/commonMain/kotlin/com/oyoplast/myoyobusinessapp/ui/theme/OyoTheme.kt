package com.oyoplast.myoyobusinessapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OyoPrimary = Color(0xFF1677FF)
val OyoBackground = Color(0xFFF5F7FA)
val OyoSurface = Color(0xFFFFFFFF)
val OyoTextPrimary = Color(0xFF1F2937)
val OyoTextSecondary = Color(0xFF6B7280)
val OyoSuccess = Color(0xFF52C41A)
val OyoDanger = Color(0xFFFF4D4F)

val OyoLightColorScheme = lightColorScheme(
    primary = OyoPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F4FF),
    onPrimaryContainer = Color(0xFF003EB3),
    background = OyoBackground,
    onBackground = OyoTextPrimary,
    surface = OyoSurface,
    onSurface = OyoTextPrimary,
    error = OyoDanger
)

@Composable
fun OyoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OyoLightColorScheme,
        content = content
    )
}
