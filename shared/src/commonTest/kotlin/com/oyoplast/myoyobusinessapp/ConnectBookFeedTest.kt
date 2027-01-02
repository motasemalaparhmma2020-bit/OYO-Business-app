package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ConnectBookFeedTest {
    private class Store : BusinessStore {
        var saved:String?=null
        override fun load()=saved
        override fun compareAndSet(expected:String?,next:String):Boolean {
            if(saved!=expected)return false
            saved=next
            return true
        }
    }
    private val owner="00000000-0000-4000-8000-000000000001"
    private val document="00000000-0000-4000-8000-000000000002"
    private val phone="+967700000001"
    private fun row(account:String=owner)=listOf("OYO1",account,document,phone,"shop","+967700000002","عميل","sale","1000","YER","1700000000000","credit","","1","أكياس","2","500").joinToString("\t")
    private fun page(r:String=row())=assertNotNull(ConnectBookPage.parse("OYOBOOK1\t$owner\t$phone\tshop\t1\t0\n$r"))
    @Test fun matchesOnRetryAndPostsExactlyOnce()=runTest {
        val store=Store()
        val repo=BusinessRepository(store)
        val feed=page()
        assertTrue(feed.eligible(repo,null))
        assertEquals(-1,feed.post(row(),repo,null))
        assertTrue(repo.addContact(Contact("c","عميل","700000002",Contact.ContactType.CUSTOMER,0)))
        assertTrue(repo.addProduct(Product("p","أكياس","001",30000,50000,4.0,"عام","كيس")))
        assertEquals(1,feed.post(row(),repo,null))
        assertEquals(100000L,repo.contacts.single().balance)
        assertEquals(2.0,repo.products.single().stockQuantity)
        val restored=BusinessRepository(store)
        assertEquals(0,feed.post(row(),restored,null))
        assertEquals(1,restored.invoices.size)
        assertEquals(-1,feed.post(row("00000000-0000-4000-8000-000000000005"),restored,null))
        assertEquals(1,restored.invoices.size)
    }
    @Test fun syncActivationKeepsSeparateBooksAndRejectsOtherOwner() {
        val stores=mutableMapOf<String,Store>()
        val books=DeviceBooks{key->stores.getOrPut(key){Store()}}
        val other="00000000-0000-4000-8000-000000000005"
        assertTrue(books.activateSync("personal",owner))
        assertTrue(books.activateSync("business",owner))
        assertFalse(books.activateSync("personal",other))
        assertEquals(owner,books.setting("connect.book.personal"))
        assertEquals(owner,books.setting("connect.book.business"))
        assertEquals("yes",books.setting("sync.enabled.personal"))
        assertTrue(books.saveSetting("sync.enabled.personal","no"))
        assertEquals("yes",books.setting("sync.enabled.business"))
        assertEquals("no",books.setting("sync.enabled.personal"))
    }
    @Test fun identityAndMalformedPage() {
        assertNull(ConnectBookPage.parse("OYOBOOK1\t$owner\t123\tshop\t1\t0"))
        assertTrue(ConnectBookPage.matchesPhone("٧٠٠٠٠٠٠٠١",phone))
        assertFalse(ConnectBookPage.matchesPhone("700000002",phone))
        assertFalse(page().eligible(BusinessRepository(),null))
    }
}
