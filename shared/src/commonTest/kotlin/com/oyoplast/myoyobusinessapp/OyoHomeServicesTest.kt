package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.ui.screens.DefaultHomeServiceIds
import com.oyoplast.myoyobusinessapp.ui.screens.MaxHomeServices
import com.oyoplast.myoyobusinessapp.ui.screens.OyoHomeServiceCatalog
import com.oyoplast.myoyobusinessapp.ui.screens.parseHomeServiceIds
import kotlin.test.Test
import kotlin.test.assertEquals

class OyoHomeServicesTest {
    @Test fun fallsBackToDefaultForMissingInvalidOrShortLists() {
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds(null))
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds(""))
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds("unknown,pos"))
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds("pos"))
    }

    @Test fun keepsValidUniqueIdsAndDropsUnknownOnes() {
        assertEquals(listOf("pos", "reports", "inventory"),
            parseHomeServiceIds("pos,reports,pos,unknown,inventory"))
    }

    @Test fun replacesThePreviousDefaultShortcutsWithTheApprovedHomeSet() {
        assertEquals(listOf("pos", "sales", "purchase", "inventory", "contacts", "reports"), DefaultHomeServiceIds)
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds("pos,purchase,receipt,payment,inventory,reports"))
        assertEquals(listOf(1, 11, 3, 2, 4, 5),
            DefaultHomeServiceIds.map { id -> OyoHomeServiceCatalog.first { it.id == id }.tab })
    }

    @Test fun limitsToTheMaximum() {
        val all = OyoHomeServiceCatalog.map { it.id }.joinToString(",")
        assertEquals(MaxHomeServices, parseHomeServiceIds(all).size)
    }

    @Test fun catalogHasUniqueIdsAndRealTabs() {
        assertEquals(OyoHomeServiceCatalog.size, OyoHomeServiceCatalog.map { it.id }.distinct().size)
        assertEquals(OyoHomeServiceCatalog.size, OyoHomeServiceCatalog.map { it.label }.distinct().size)
    }
}
