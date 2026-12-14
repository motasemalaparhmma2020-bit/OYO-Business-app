package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import kotlin.test.*
import kotlin.coroutines.*

class PersonalDurabilityTest {
    // Synchronous fake callback for unit testing the asynchronous publication boundary.
    private class Store(var payload:String?=null):PersonalAsyncStore {
        var fail=false
        override suspend fun compareAndSet(expected:String?,next:String):Boolean {
            if(fail||payload!=expected)return false
            payload=next
            return true
        }
    }
    private fun run(block:suspend ()->Unit) {
        var result:Result<Unit>?=null
        block.startCoroutine(object:Continuation<Unit>{
            override val context=EmptyCoroutineContext
            override fun resumeWith(value:Result<Unit>){result=value}
        })
        checkNotNull(result).getOrThrow()
    }
    @Test fun asyncStorePublishesOnlyAfterCommitAndRejectsStaleWriter()=run {
        val store=Store()
        val first=PersonalRepository.openAsync(PersonalStoreSession(store,null))
        val stale=PersonalRepository.openAsync(PersonalStoreSession(store,null))
        assertTrue(first.durable)
        assertFalse(first.post("direct",PersonalKind.INCOME,50,"bypass"))
        assertTrue(first.perform{post("1",PersonalKind.INCOME,500,"salary")})
        assertFalse(stale.perform{post("2",PersonalKind.INCOME,100,"stale")})
        assertEquals(0L,stale.totals.cash)
        store.fail=true
        assertFalse(first.perform{post("3",PersonalKind.EXPENSE,100,"failure")})
        assertEquals(500L,first.totals.cash)
        assertEquals(500L,PersonalRepository.openAsync(PersonalStoreSession(store,store.payload)).totals.cash)
    }
    @Test fun monthlyInstallmentClampsMonthEndAndKeepsPartialPayment() {
        val repo=PersonalRepository()
        assertTrue(repo.post("1",PersonalKind.INCOME,1000,"income"))
        assertTrue(repo.addDebt("2","متجر","",true,350,"2028-01-31","",100,false))
        assertEquals(PersonalInstallment("2028-01-31",100),repo.nextInstallment("2"))
        assertTrue(repo.settleDebt("3","2",40))
        assertEquals(PersonalInstallment("2028-01-31",60),repo.nextInstallment("2"))
        assertTrue(repo.settleDebt("4","2",60))
        assertEquals(PersonalInstallment("2028-02-29",100),repo.nextInstallment("2"))
        assertTrue(repo.settleDebt("5","2",200))
        assertEquals(PersonalInstallment("2028-04-30",50),repo.nextInstallment("2"))
        assertTrue(repo.settleDebt("6","2",50))
        assertNull(repo.nextInstallment("2"))
    }
    @Test fun asyncRestoreDoesNotOverwriteExistingState()=run {
        val origin=PersonalRepository()
        assertTrue(origin.post("1",PersonalKind.INCOME,300,"income"))
        val store=Store()
        val target=PersonalRepository.openAsync(PersonalStoreSession(store,null))
        assertTrue(target.perform{restoreEmpty(origin.exportBackup())})
        assertFalse(target.perform{restoreEmpty(origin.exportBackup())})
        assertEquals(300L,target.totals.cash)
    }
}
