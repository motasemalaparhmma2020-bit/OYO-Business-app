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

    @Test fun defaultHomeSetIsTheRequestedTiles() {
        assertEquals(listOf("sales", "purchase", "vouchers", "contacts", "items", "journal", "subscription", "services"), DefaultHomeServiceIds)
        assertEquals(listOf("المبيعات", "المشتريات", "سند قبض/صرف", "العملاء والموردون", "الأصناف", "قيد يومي", "الاشتراك", "الخدمات"),
            DefaultHomeServiceIds.map { id -> OyoHomeServiceCatalog.first { it.id == id }.label })
        assertEquals(listOf(11, 3, 45, 4, 26, 9, 47, 15),
            DefaultHomeServiceIds.map { id -> OyoHomeServiceCatalog.first { it.id == id }.tab })
        // Both older default grids are migrated to the new default set.
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds("pos,purchase,receipt,payment,inventory,reports"))
        assertEquals(DefaultHomeServiceIds, parseHomeServiceIds("pos,sales,purchase,inventory,contacts,reports"))
    }

    @Test fun everyCatalogTileCanBeSelected() {
        val all = OyoHomeServiceCatalog.map { it.id }.joinToString(",")
        assertEquals(OyoHomeServiceCatalog.size, parseHomeServiceIds(all).size)
        assertEquals(OyoHomeServiceCatalog.size, MaxHomeServices)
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
