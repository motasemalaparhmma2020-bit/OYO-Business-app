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

// Core palette shared by every OYO surface. Values match the approved
// Lovable reference design; see OyoTokens.kt for the full token set.
val OyoPrimary = Color(0xFF1677FF)
val OyoBackground = Color(0xFFF5F7FA)
val OyoSurface = Color(0xFFFFFFFF)
val OyoTextPrimary = Color(0xFF1F2937)
val OyoTextSecondary = Color(0xFF6B7280)
val OyoSuccess = Color(0xFF16A34A)
val OyoDanger = Color(0xFFE11D2A)

val OyoLightColorScheme = lightColorScheme(
    primary = OyoPrimary,
    onPrimary = Color.White,
    primaryContainer = OyoPrimarySoft,
    onPrimaryContainer = OyoPrimaryDeep,
    secondary = OyoMuted,
    onSecondary = OyoTextPrimary,
    secondaryContainer = OyoPrimarySoft,
    onSecondaryContainer = OyoPrimary,
    tertiary = OyoSuccess,
    onTertiary = Color.White,
    background = OyoBackground,
    onBackground = OyoTextPrimary,
    surface = OyoSurface,
    onSurface = OyoTextPrimary,
    surfaceVariant = OyoMuted,
    onSurfaceVariant = OyoTextSecondary,
    surfaceTint = OyoSurface,
    outline = Color(0xFFA0ABBE),
    outlineVariant = OyoBorder,
    error = OyoDanger,
    errorContainer = OyoDangerSoft,
    onErrorContainer = OyoDanger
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
        titleLarge=base.titleLarge.copy(fontFamily=family,fontWeight=FontWeight.Bold),
        titleMedium=base.titleMedium.copy(fontFamily=family,fontWeight=FontWeight.SemiBold),
        titleSmall=base.titleSmall.copy(fontFamily=family,fontWeight=FontWeight.SemiBold),
        bodyLarge=base.bodyLarge.copy(fontFamily=family),bodyMedium=base.bodyMedium.copy(fontFamily=family),
        bodySmall=base.bodySmall.copy(fontFamily=family),labelLarge=base.labelLarge.copy(fontFamily=family),
        labelMedium=base.labelMedium.copy(fontFamily=family),labelSmall=base.labelSmall.copy(fontFamily=family))
    MaterialTheme(
        typography = typography,
        shapes = Shapes(small=RoundedCornerShape(10.dp),medium=RoundedCornerShape(14.dp),
            large=RoundedCornerShape(18.dp), extraLarge=RoundedCornerShape(24.dp)),
        colorScheme = OyoLightColorScheme,
        content = content
    )
}
