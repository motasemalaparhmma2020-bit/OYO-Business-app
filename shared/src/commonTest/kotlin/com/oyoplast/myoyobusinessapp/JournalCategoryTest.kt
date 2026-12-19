package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.ui.screens.JournalCategory
import com.oyoplast.myoyobusinessapp.ui.screens.journalCategory
import kotlin.test.Test
import kotlin.test.assertEquals

class JournalCategoryTest {
    @Test fun classifiesRealLedgerDescriptionsForHomeFilters() {
        assertEquals(JournalCategory.SALES, journalCategory("فاتورة مبيعات رقم 10458"))
        assertEquals(JournalCategory.PURCHASES, journalCategory("فاتورة مشريات رقم 7782"))
        assertEquals(JournalCategory.RECEIPTS, journalCategory("سند قبض"))
        assertEquals(JournalCategory.PAYMENTS, journalCategory("سند صرف"))
        assertEquals(JournalCategory.OTHER, journalCategory("رصيد افتتاحي"))
    }
}
