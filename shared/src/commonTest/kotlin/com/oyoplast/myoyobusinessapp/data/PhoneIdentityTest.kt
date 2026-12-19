package com.oyoplast.myoyobusinessapp.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** OYO-SYNC-01: the phone number is the search identity for all account types. */
class PhoneIdentityTest {
    @Test fun yemenPhoneNormalizesToNineDigits() {
        assertEquals("771234567", localYemenPhone("+967771234567"))
        assertEquals("771234567", localYemenPhone("00967771234567"))
        assertEquals("771234567", localYemenPhone("967771234567"))
        assertEquals("771234567", localYemenPhone("٧٧١٢٣٤٥٦٧"))
        assertEquals("771234567", localYemenPhone("771 234 567"))
    }

    @Test fun rejectsNonYemenAndWrongLength() {
        assertNull(localYemenPhone("+966771234567"))
        assertNull(localYemenPhone("7712345678"))
        // A short local fragment is allowed while typing; the UI gates sends on 9 digits.
        assertEquals("12345", localYemenPhone("12345"))
    }

    @Test fun canonicalPhoneNumber() {
        assertEquals("+967771234567", "+967" + requireNotNull(localYemenPhone("771234567")))
    }
}
