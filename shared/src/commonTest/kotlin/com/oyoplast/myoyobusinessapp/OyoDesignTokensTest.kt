package com.oyoplast.myoyobusinessapp

import androidx.compose.ui.graphics.Color
import com.oyoplast.myoyobusinessapp.ui.theme.OyoBackground
import com.oyoplast.myoyobusinessapp.ui.theme.OyoBorder
import com.oyoplast.myoyobusinessapp.ui.theme.OyoDanger
import com.oyoplast.myoyobusinessapp.ui.theme.OyoElevation
import com.oyoplast.myoyobusinessapp.ui.theme.OyoGradientColors
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimaryDeep
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimaryStrong
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import com.oyoplast.myoyobusinessapp.ui.theme.OyoSuccess
import com.oyoplast.myoyobusinessapp.ui.theme.OyoTextPrimary
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Guards the central design system against visual drift.
 * Values come from the approved Lovable reference (oklch converted to sRGB).
 */
class OyoDesignTokensTest {
    private fun channel(v: Float): Double {
        val x = v.toDouble()
        return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Color): Double =
        0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun paletteMatchesReference() {
        assertEquals(Color(0xFF1677FF), OyoPrimary)
        assertEquals(Color(0xFF0958D9), OyoPrimaryStrong)
        assertEquals(Color(0xFF0B2A6B), OyoPrimaryDeep)
        assertEquals(Color(0xFFF5F7FA), OyoBackground)
        assertEquals(Color(0xFF1F2937), OyoTextPrimary)
        assertEquals(Color(0xFFE5E9F0), OyoBorder)
        assertEquals(Color(0xFF16A34A), OyoSuccess)
        assertEquals(Color(0xFFE11D2A), OyoDanger)
    }

    @Test
    fun textContrastIsAccessible() {
        // Body text on the app background must clear WCAG AAA for normal text.
        assertTrue(contrast(OyoTextPrimary, OyoBackground) >= 7.0,
            "body contrast ${contrast(OyoTextPrimary, OyoBackground)}")
        // White on the primary gradient is used for large hero numbers and UI labels.
        assertTrue(contrast(Color.White, OyoPrimary) >= 3.0,
            "white on primary ${contrast(Color.White, OyoPrimary)}")
        assertTrue(contrast(Color.White, OyoPrimaryDeep) >= 7.0,
            "white on deep ${contrast(Color.White, OyoPrimaryDeep)}")
    }

    @Test
    fun radiusAndElevationScaleIsOrdered() {
        assertTrue(OyoRadius.card < OyoRadius.hero)
        assertTrue(OyoRadius.sheet >= OyoRadius.hero)
        assertTrue(OyoElevation.card < OyoElevation.fab)
    }

    @Test
    fun gradientUsesTheTwoPrimaryStops() {
        assertEquals(listOf(OyoPrimary, OyoPrimaryStrong), OyoGradientColors)
    }
}
