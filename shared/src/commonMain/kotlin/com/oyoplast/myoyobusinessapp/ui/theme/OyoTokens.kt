package com.oyoplast.myoyobusinessapp.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Central OYO design tokens.
 *
 * Values are extracted from the approved Lovable reference design
 * (src/styles.css): oklch colors converted to sRGB, the 0.875rem radius
 * scale, the elevation set and the spacing rhythm. Every screen must use
 * these tokens instead of local literals so the identity stays unified.
 */

// --- Brand and surface colors (Lovable tokens: primary, primary-strong, ...) ---
val OyoPrimaryStrong = Color(0xFF0958D9)
val OyoPrimaryDeep = Color(0xFF0B2A6B)
val OyoPrimarySoft = Color(0xFFE0EDFF)
val OyoMuted = Color(0xFFEEF2F7)
val OyoMutedInk = Color(0xFF6B7280)
val OyoSuccessSoft = Color(0xFFDCFCE7)
val OyoWarning = Color(0xFFED990E)
val OyoWarningSoft = Color(0xFFFFF0CC)
val OyoBorder = Color(0xFFE5E9F0)
val OyoDangerSoft = Color(0xFFFDE8EA)
/** Neutral backdrop behind the centered phone column on wide screens. */
val OyoBackdrop = Color(0xFFE9EEF6)

// --- Radius scale (Lovable: --radius 0.875rem = 14px; measured in the live app) ---
object OyoRadius {
    val sm: Dp = 10.dp
    val md: Dp = 12.dp
    val lg: Dp = 14.dp
    val xl: Dp = 18.dp
    val card: Dp = 22.dp
    val hero: Dp = 26.dp
    val sheet: Dp = 26.dp

    val cardShape = RoundedCornerShape(card)
    val heroShape = RoundedCornerShape(hero)
    val sheetShape = RoundedCornerShape(topStart = sheet, topEnd = sheet)
    val pillShape = RoundedCornerShape(percent = 50)
    val buttonShape = RoundedCornerShape(card)
}

// --- Spacing rhythm (Tailwind 1/2/3/4/5/6 units used by the reference) ---
object OyoSpace {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
}

// --- Elevation (Lovable --elev-card and --elev-fab) ---
object OyoElevation {
    val card: Dp = 3.dp
    val nav: Dp = 3.dp
    val fab: Dp = 8.dp
}

// --- Type scale used by the reference (screen titles, section titles, body, captions) ---
object OyoType {
    val screenTitle = 24.sp
    val sectionTitle = 18.sp
    val cardTitle = 16.sp
    val heroAmount = 34.sp
    val amount = 18.sp
    val body = 14.sp
    val caption = 12.sp
    val micro = 11.sp
    val navLabel = 11.sp
}

// --- Primary gradient (135deg, primary -> primary-strong) ---
val OyoGradientColors = listOf(OyoPrimary, OyoPrimaryStrong)

/** Diagonal primary gradient matching the CSS 135deg direction. */
fun oyoGradient(width: Float, height: Float): Brush =
    Brush.linearGradient(OyoGradientColors, start = Offset.Zero, end = Offset(width, height))

val OyoGradientBrush: Brush = Brush.linearGradient(OyoGradientColors)
