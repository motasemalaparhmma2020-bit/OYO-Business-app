package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import kotlin.test.*
import kotlin.coroutines.*

class LedgerSyncTest {
    private class Store: BusinessStore {
        var data:String?=null
        override fun load()=data
        override fun compareAndSet(expected:String?,next:String):Boolean {
            if(expected!=data)return false
            data=next
            return true
        }
    }
    private class Network {
        var online=true
        var revision=0
        var text=""
        var prior=""
        fun device(scope:String,password:String="test-password") = LedgerSync(scope,"a".repeat(64),password,{ request ->
            val p=request.split('|',limit=5)
            when {
                !online -> ""
                p[2]=="previous" -> "data|${revision-1}|$prior"
                p[2]=="get" -> if (revision.toString()==p[3]) "same|$revision" else "data|$revision|$text"
                revision.toString()!=p[3] -> "conflict|$revision"
                else -> { prior=text;text=p[4];revision++;"saved|$revision" }
            }
        },{plain,pass->pass+plain},{sealed,pass->sealed.takeIf { it.startsWith(pass) }?.removePrefix(pass)})
    }
    private fun runTest(block:suspend ()->Unit) {
        var done:Result<Unit>?=null
        block.startCoroutine(object:Continuation<Unit>{
            override val context=EmptyCoroutineContext
            override fun resumeWith(result:Result<Unit>){done=result}
        })
        checkNotNull(done).getOrThrow()
    }
    @Test fun businessRecoveryAfterDisconnectAndDivergence()=runTest{
        val net=Network()
        val first=BusinessRepository(Store())
        val second=BusinessRepository(Store())
        val a=net.device("business")
        val b=net.device("business")
        assertTrue(first.postCash("1", BusinessRepository.CashKind.CAPITAL_DEPOSIT,100000,"رأس مال"))
        a.tick(first,null);b.tick(second,null)
        assertEquals(100000L,second.cashBalance)
        net.online=false
        assertTrue(second.postCash("2",BusinessRepository.CashKind.EXPENSE,5000,"صيانة"))
        b.tick(second,null)
        net.online=true
        b.tick(second,null);a.tick(first,null)
        assertEquals(95000L,first.cashBalance)
        assertTrue(first.postCash("3",BusinessRepository.CashKind.EXPENSE,1000,"مستلزمات"))
        assertTrue(second.postCash("4",BusinessRepository.CashKind.EXPENSE,2000,"مستلزمات"))
        a.tick(first,null);b.tick(second,null)
        assertTrue(b.stopped)
        assertEquals(93000L,second.cashBalance)
        assertEquals(94000L,first.cashBalance)
    }
    @Test fun personalSyncChecksSecretAndPreservesSavings()=runTest{
        val net=Network()
        val org=BusinessRepository()
        val first=PersonalRepository(Store())
        val second=PersonalRepository(Store())
        val a=net.device("personal")
        val b=net.device("personal")
        assertTrue(first.post("1",PersonalKind.INCOME,6000,"دخل"))
        assertTrue(first.addGoal("2","مدرسة",5000))
        a.tick(org,first)
        val wrong=net.device("personal","bad-password")
        wrong.tick(org,second)
        assertTrue(wrong.stopped)
        assertTrue(second.entries.isEmpty())
        b.tick(org,second)
        assertTrue(second.transfer("3","MAIN","GOAL-2",3000))
        b.tick(org,second);a.tick(org,first)
        assertEquals(3000L,first.walletBalance("GOAL-2"))
        assertEquals(0L,first.totals.expense)
        assertEquals(first.exportBackup(),second.exportBackup())
    }
    @Test fun rePairOnlyAdvancesAuthenticatedParent()=runTest{
        val net=Network()
        val writer=net.device("personal")
        val org=BusinessRepository()
        val original=PersonalRepository(Store())
        val saved=Store()
        val edited=PersonalRepository(Store())
        assertTrue(original.post("1",PersonalKind.INCOME,6000,"دخل"))
        writer.tick(org,original)
        net.device("personal").tick(org,PersonalRepository(saved))
        net.device("personal").tick(org,edited)
        assertTrue(edited.post("3",PersonalKind.EXPENSE,500,"مصروف"))
        assertTrue(original.post("2",PersonalKind.EXPENSE,1000,"مصروف"))
        writer.tick(org,original)
        val reopened=PersonalRepository(saved)
        net.device("personal").tick(org,reopened)
        assertEquals(original.exportBackup(),reopened.exportBackup())
        val conflict=net.device("personal")
        val before=edited.exportBackup()
        conflict.tick(org,edited)
        assertTrue(conflict.stopped)
        assertEquals(before,edited.exportBackup())
    }
    @Test fun arabicIntentAndUnknownQuery(){
        assertEquals("goal",LocalIntent.predict("كم وفرت اليوم"))
        assertEquals("profit",LocalIntent.predict("كم خسرنا اليوم"))
        assertEquals("sales",LocalIntent.predict("بكم بعنا اليوم"))
        assertEquals("income",LocalIntent.predict("وين راحت فلوسي"))
        assertNull(LocalIntent.predict("محمد"))
        assertNull(LocalIntent.predict("٧٧٠١"))
    }
}
