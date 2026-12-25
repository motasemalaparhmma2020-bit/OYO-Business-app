package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.voucherAmountMinor
import kotlin.test.*

/** OYO-VCH-07: a typed amount posts as the same amount in Money (1 rial = 100 minor). */
class VoucherAmountTest {
    @Test fun typedRialsPostUnchanged() {
        assertEquals(5_000_000L, voucherAmountMinor("50000"))
        assertEquals(1_500L, voucherAmountMinor("15.5"))
        assertNull(voucherAmountMinor(""))
        assertNull(voucherAmountMinor("abc"))
    }

    @Test fun foreignAmountIsConvertedToRials() {
        // 100 × 2.5 = 250 rials = 25,000 minor
        assertEquals(25_000L, voucherAmountMinor("100", rate = 2.5, foreign = true))
    }
}
