package com.oyoplast.myoyobusinessapp.ui.screens

import com.oyoplast.myoyobusinessapp.data.ContactLedgerRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PartyPresentationTest {
    @Test fun balanceDirectionComesFromTypeAndSign() {
        assertEquals("لك على العميل", partyBalanceLabel(true, 450_000L))
        assertEquals("عليك للمورد", partyBalanceLabel(false, 24_000_000L))
        assertEquals("عليك للعميل", partyBalanceLabel(true, -450_000L))
        assertEquals("لك على المورد", partyBalanceLabel(false, -24_000_000L))
        assertEquals("لا مستحقات", partyBalanceLabel(true, 0L))
        assertEquals("صافي حساب الموردين", partyBalanceLabel(false, null, plural = true))
        assertEquals("صافي لك على العملاء", partyBalanceLabel(true, 450_000L, plural = true))
    }

    @Test fun statementFilterKeepsDocumentTypeAndPeriod() {
        val now = 40L * 86_400_000L
        val voucher = ContactLedgerRow(now, "سند قبض", "V1", "", 0L, 500L, 4_500L)
        val invoice = ContactLedgerRow(now - 8L * 86_400_000L, "فاتورة بيع", "S1", "", 5_000L, 0L, 5_000L)
        val payment = invoice.copy(label = "دفعة مع الفاتورة")
        assertTrue(partyLedgerRowMatches(voucher, 2, 7, now))
        assertFalse(partyLedgerRowMatches(invoice, 2, 0, now))
        assertFalse(partyLedgerRowMatches(invoice, 1, 7, now))
        assertTrue(partyLedgerRowMatches(invoice, 1, 30, now))
        assertTrue(partyLedgerRowMatches(payment, 1, 0, now))
        assertTrue(partyLedgerRowMatches(invoice, 0, 0, now))
        assertFalse(partyLedgerRowMatches(voucher.copy(timestamp = now + 1), 0, 7, now))
    }
}
