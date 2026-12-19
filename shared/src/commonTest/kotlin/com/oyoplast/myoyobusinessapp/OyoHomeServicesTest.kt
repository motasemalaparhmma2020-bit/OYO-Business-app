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

    @Test fun limitsToTheMaximum() {
        val all = OyoHomeServiceCatalog.map { it.id }.joinToString(",")
        assertEquals(MaxHomeServices, parseHomeServiceIds(all).size)
    }

    @Test fun catalogHasUniqueIdsAndRealTabs() {
        assertEquals(OyoHomeServiceCatalog.size, OyoHomeServiceCatalog.map { it.id }.distinct().size)
        assertEquals(OyoHomeServiceCatalog.size, OyoHomeServiceCatalog.map { it.label }.distinct().size)
    }
}
