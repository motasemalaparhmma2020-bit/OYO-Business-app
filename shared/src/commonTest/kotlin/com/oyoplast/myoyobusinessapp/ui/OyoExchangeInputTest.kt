package com.oyoplast.myoyobusinessapp.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OyoExchangeInputTest {
    @Test fun acceptsYemenNumberInThreeForms() {
        assertEquals("+967777123456",oyoPhone("777123456"))
        assertEquals("+967777123456",oyoPhone("+967 777123456"))
        assertEquals("+967777123456",oyoPhone("٠٠٩٦٧٧٧٧١٢٣٤٥٦"))
        assertEquals("",oyoPhone("123456789"))
    }
    @Test fun parsesInvoiceAndRejectsUnsafeTotals() {
        val items=invoiceLines("أرز|2|500\nسكر|1|1000")!!
        assertEquals(2000L,items.sumOf{it.qty*it.price})
        assertNull(invoiceLines("صنف|0|1000"))
        assertNull(invoiceLines("صنف|999999999999|1000"))
        assertNull(invoiceLines("صنف|2|خاطئ"))
    }
}
