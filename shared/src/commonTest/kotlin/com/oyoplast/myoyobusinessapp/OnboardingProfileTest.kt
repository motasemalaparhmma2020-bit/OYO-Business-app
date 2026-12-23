package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.ShopProfile
import com.oyoplast.myoyobusinessapp.data.ShopProfileStore
import com.oyoplast.myoyobusinessapp.data.YemenRegions
import kotlin.test.*

class OnboardingProfileTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    @Test fun yemenDirectoryResolvesGovernorateDistrictAzla() {
        assertEquals(22, YemenRegions.governorates.size)
        assertTrue("صنعاء" in YemenRegions.governorateNames())
        assertTrue("همدان" in YemenRegions.districtNames("صنعاء"))
        assertTrue(YemenRegions.azlas("صنعاء", "همدان").isNotEmpty())
        assertTrue(YemenRegions.districtNames("غير موجود").isEmpty())
        assertTrue(YemenRegions.azlas("صنعاء", "غير موجود").isEmpty())
    }

    @Test fun profileRoundTripAndCompleteness() {
        val stores = mutableMapOf<String, Store>()
        val books = DeviceBooks { key -> stores.getOrPut(key) { Store() } }
        val profile = ShopProfile(
            activity = "مؤسسة النور للتجارة", activityType = ShopProfile.TYPE_BOTH,
            shopName = "محل النور", ownerName = "محمد عبدالله السالمي", shopPhone = "+967777123456",
            governorate = "صنعاء", district = "همدان", azla = "ربع همدان",
            area = "شارع الستين", market = "سوق شملان",
        )
        assertTrue(profile.isComplete())
        assertTrue(ShopProfileStore.save(books, "business", profile))
        assertEquals(profile, ShopProfileStore.load(books, "business"))
        assertFalse(profile.copy(shopPhone = "").isComplete())
        assertFalse(profile.copy(azla = "").isComplete())
        assertTrue(ShopProfileStore.load(books, "other").isBlank())
        assertEquals("جملة وتجزئة", profile.activityTypeLabel)
        assertEquals("صنعاء · همدان · ربع همدان · شارع الستين · سوق شملان", profile.addressLine)
    }
}
