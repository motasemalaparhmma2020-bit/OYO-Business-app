package com.oyoplast.myoyobusinessapp.ui.theme

import org.jetbrains.compose.resources.Font
import com.oyoplast.myoyobusinessapp.resources.Res
import com.oyoplast.myoyobusinessapp.resources.ibm_plex_sans_arabic_regular
import com.oyoplast.myoyobusinessapp.resources.ibm_plex_sans_arabic_semibold
import com.oyoplast.myoyobusinessapp.resources.ibm_plex_sans_arabic_bold
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OyoPrimary = Color(0xFF1677FF)
val OyoBackground = Color(0xFFF5F7FA)
val OyoSurface = Color(0xFFFFFFFF)
val OyoTextPrimary = Color(0xFF1F2937)
val OyoTextSecondary = Color(0xFF606D80)
val OyoSuccess = Color(0xFF128044)
val OyoDanger = Color(0xFFD81735)

val OyoLightColorScheme = lightColorScheme(
    primary = OyoPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEAF2FF),
    onPrimaryContainer = Color(0xFF003EB3),
    background = OyoBackground,
    onBackground = OyoTextPrimary,
    surface = OyoSurface,
    onSurface = OyoTextPrimary,
    secondary = OyoPrimary,
    secondaryContainer = Color(0xFFEAF2FF),
    onSecondaryContainer = OyoPrimary,
    surfaceVariant = OyoBackground,
    onSurfaceVariant = OyoTextSecondary,
    surfaceTint = OyoSurface,
    outline = Color(0xFFA0ABBE),
    outlineVariant = Color(0xFFE4E9F1),
    error = OyoDanger
)

@Composable
fun OyoTheme(content: @Composable () -> Unit) {
    val family=FontFamily(
        Font(Res.font.ibm_plex_sans_arabic_regular,FontWeight.Normal),
        Font(Res.font.ibm_plex_sans_arabic_semibold,FontWeight.SemiBold),
        Font(Res.font.ibm_plex_sans_arabic_bold,FontWeight.Bold))
    val base=MaterialTheme.typography
    val typography=base.copy(
        displayLarge=base.displayLarge.copy(fontFamily=family),displayMedium=base.displayMedium.copy(fontFamily=family),
        displaySmall=base.displaySmall.copy(fontFamily=family),headlineLarge=base.headlineLarge.copy(fontFamily=family),
        headlineMedium=base.headlineMedium.copy(fontFamily=family),headlineSmall=base.headlineSmall.copy(fontFamily=family),
        titleLarge=base.titleLarge.copy(fontFamily=family),titleMedium=base.titleMedium.copy(fontFamily=family),
        titleSmall=base.titleSmall.copy(fontFamily=family),bodyLarge=base.bodyLarge.copy(fontFamily=family),
        bodyMedium=base.bodyMedium.copy(fontFamily=family),bodySmall=base.bodySmall.copy(fontFamily=family),
        labelLarge=base.labelLarge.copy(fontFamily=family),labelMedium=base.labelMedium.copy(fontFamily=family),
        labelSmall=base.labelSmall.copy(fontFamily=family))
    MaterialTheme(
        typography = typography,
        shapes = Shapes(small=RoundedCornerShape(10.dp),medium=RoundedCornerShape(14.dp),
            large=RoundedCornerShape(18.dp), extraLarge=RoundedCornerShape(22.dp)),
        colorScheme = OyoLightColorScheme,
        content = content
    )
}
