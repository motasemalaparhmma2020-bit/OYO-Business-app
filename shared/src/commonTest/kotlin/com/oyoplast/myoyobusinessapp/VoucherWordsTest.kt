package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.ui.screens.arabicAmount
import kotlin.test.*

/** OYO-VCH-05: the amount hint under the amount field, in words. */
class VoucherWordsTest {
    @Test fun readsCommonAmounts() {
        assertEquals("", arabicAmount(0))
        assertEquals("خمسة", arabicAmount(5))
        assertEquals("خمسة عشر", arabicAmount(15))
        assertEquals("خمسون ألف", arabicAmount(50_000))
        assertEquals("ألف وخمسمئة", arabicAmount(1_500))
        assertEquals("ألفان", arabicAmount(2_000))
        assertEquals("ثلاثة آلاف", arabicAmount(3_000))
        assertEquals("مليون ومئتان", arabicAmount(1_000_200))
        assertEquals("اثنان وعشرون ألف وخمسمئة", arabicAmount(22_500))
    }
}
