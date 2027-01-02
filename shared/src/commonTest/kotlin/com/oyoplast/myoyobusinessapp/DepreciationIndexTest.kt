package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.CashKind
import com.oyoplast.myoyobusinessapp.model.FixedAsset
import kotlin.test.*

/** OYO-STORE-03 (B14 step 2c): one pass indexes every asset's depreciation and stays correct as the journal grows. */
class DepreciationIndexTest {
    @Test fun indexFollowsTheJournalAsItGrows() {
        val repo = BusinessRepository().apply { assertTrue(postCash("cap", CashKind.CAPITAL_DEPOSIT, 5_000_000, "رأس المال")) }
        assertTrue(repo.addFixedAsset(FixedAsset("a1", "مكيف", 1_200_000, 1L, 24, 0), BusinessRepository.FundsAccount.CASH))
        assertTrue(repo.addFixedAsset(FixedAsset("a2", "ثلاجة", 600_000, 1L, 12, 0), BusinessRepository.FundsAccount.CASH))
        assertTrue(repo.depreciateAsset("a1", "2026-01"))
        assertTrue(repo.depreciateAsset("a1", "2026-02"))
        assertEquals(100_000L, repo.assetAccumulated("a1"))
        assertEquals(0L, repo.assetAccumulated("a2"))
        assertEquals(100_000L, repo.assetAccumulated("a1"))
        assertTrue(repo.depreciateAsset("a2", "2026-01"))
        assertEquals(100_000L, repo.assetAccumulated("a1"))
        assertEquals(50_000L, repo.assetAccumulated("a2"))
        assertFalse(repo.depreciateAsset("a1", "2026-02"))
        assertEquals(100_000L, repo.assetAccumulated("a1"))
    }
}
