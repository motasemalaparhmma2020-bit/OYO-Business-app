package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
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
        var catalog=""
        fun device(scope:String,password:String="test-password") = LedgerSync(scope,"a".repeat(64),password,{ request ->
            val p=request.split('|',limit=5)
            when {
                !online -> ""
                p[2]=="store-publish" -> { catalog=p[4];"store|1" }
                p[2]=="store-status" -> "status|"
                p[2]=="store-feed" -> "store\n0"
                p[2]=="previous" -> "data|${revision-1}|$prior"
                p[2]=="get" -> if (revision.toString()==p[3]) "same|$revision" else "data|$revision|$text"
                revision.toString()!=p[3] -> "conflict|$revision"
                else -> { prior=text;text=p[4];revision++;"saved|$revision" }
            }
        },{plain,pass->pass+plain},{sealed,pass->sealed.takeIf { it.startsWith(pass) }?.removePrefix(pass)})
    }

    @Test fun expiredSessionIsDistinguishedFromConflict()=runTest {
        val sync=LedgerSync("business","a".repeat(64),"test-password",{ "expired" },
            {plain,_->plain},{sealed,_->sealed},automatic=false)
        sync.tick(BusinessRepository(Store()),null)
        assertTrue(sync.stopped)
        assertTrue(sync.authenticationExpired)
    }

    @Test fun publicCatalogAndRemoteOrderImportOnlyOnce()=runTest {
        val store=Store();val repo=BusinessRepository(store)
        assertTrue(repo.addProduct(Product("p","أكياس","",200,300,10.0,"تغليف","باكت",published=true)))
        var revision=0;var snapshot="";var feed="store\n1\nSO2\t1\t00000000-0000-4000-8000-000000000009\tأحمد\t777123456\tتوصيل\tp:2:300\tpending"
        val sync=LedgerSync("business","a".repeat(64),"demo-password",{ request ->
            val p=request.split('|',limit=5)
            when(p[2]){
                "get"->if(revision.toString()==p[3])"same|$revision" else "data|$revision|$snapshot"
                "put"->{snapshot=p[4];revision++;"saved|$revision"}
                "feed"->"feed\n0"
                "store-publish"->{assertTrue(p[4].contains("P\tp\tأكياس"));"store|1"}
                "store-status"->"status|"
                "store-feed"->feed
                else->error("unexpected ${p[2]}")
            }
        },{plain,_->plain},{cipher,_->cipher})
        repeat(3){sync.tick(repo,null)}
        assertEquals(1,repo.storeOrders.size)
        assertEquals(10.0,repo.products.single().stockQuantity)
        feed="store\n1"
        sync.tick(repo,null)
        assertEquals(1,repo.storeOrders.size)
        assertTrue(repo.approveStoreOrder(repo.storeOrders.single().id))
        assertEquals(8.0,repo.products.single().stockQuantity)
        assertEquals(1,repo.invoices.size)
        assertTrue(repo.deliverStoreOrder(repo.storeOrders.single().id))
        assertFalse(repo.deliverStoreOrder(repo.storeOrders.single().id))
        assertEquals(StoreOrder.Status.DELIVERED,repo.storeOrders.single().status)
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

    @Test fun concurrentEntriesConvergeOrStopOnIdCollision()=runTest{
        for(collision in listOf(false,true)){
            val org=BusinessRepository()
            val first=PersonalRepository(Store())
            val second=PersonalRepository(Store())
            val net=Network()
            val a=net.device("personal");val b=net.device("personal")
            assertTrue(first.post("1",PersonalKind.INCOME,10000,"أجر"))
            a.tick(org,first);b.tick(org,second)
            assertTrue(first.post("2",PersonalKind.EXPENSE,200,"نقل"))
            assertTrue(second.post(if(collision)"2" else "3",PersonalKind.EXPENSE,400,"طعام"))
            a.tick(org,first);b.tick(org,second)
            assertEquals(collision,b.stopped)
            if(!collision){
                b.tick(org,second);a.tick(org,first)
                assertEquals(9400L,first.totals.cash)
                assertEquals(first.exportBackup(),second.exportBackup())
            }else assertEquals(9600L,second.totals.cash)
        }
    }
    @Test fun automaticArchiveIsScopedAndEmptyOnly(){
        val original=PersonalRepository(Store())
        assertTrue(original.post("1",PersonalKind.INCOME,6000,"أجر"))
        val file="OYO-SYNC-1|personal|3|"+original.exportBackup()
        val fresh=PersonalRepository(Store())
        assertFalse(fresh.restoreEmpty(file.replace("personal","business")))
        assertTrue(fresh.restoreEmpty(file))
        assertEquals(6000L,fresh.totals.cash)
        assertFalse(fresh.restoreEmpty(file))
    }
    @Test fun approvalFeedAppliesOnceAndReturnsToOriginalDebt()=runTest {
        val data=Store()
        val p=PersonalRepository(data)
        val org=BusinessRepository()
        val user="00000000-0000-4000-8000-000000000001"
        val id="00000000-0000-4000-8000-000000000002"
        val rv="00000000-0000-4000-8000-000000000003"
        assertTrue(p.post("income",PersonalKind.INCOME,60000,"دخل"))
        assertTrue(p.addDebt("debt","أحمد","700000002",true,100000,"","",0,false))
        var revision=0
        var record=""
        val row=listOf("OYO1",user,id,"+967700000001","personal","+967700000002","أحمد","pay",25000,"YER",1700000000000L,"cash","",0).joinToString("\t")
        var feed="feed\n1\n$row"
        val sync=LedgerSync("personal","a".repeat(64),"demo-password",{request->
            val params=request.split('|',limit=5)
            when(params[2]){
                "get"->"same|$revision"
                "put"->{record=params[4];revision++;"saved|$revision"}
                "feed"->feed
                else -> error("unexpected")
            }
        },{plain,_->plain},{cipher,_->cipher})
        repeat(3){sync.tick(org,p)}
        assertEquals(75000L,p.debtBalance("debt"))
        assertEquals(35000L,p.totals.cash)
        feed="feed\n2\nRV1\t$user\t$id\t$rv\t25000"
        repeat(2){sync.tick(org,p)}
        assertEquals(100000L,p.debtBalance("debt"))
        assertEquals(60000L,p.totals.cash)
        assertEquals(4,p.entries.size)
        assertEquals(p.exportBackup(),unboxArchive(record,"personal"))
    }
}


