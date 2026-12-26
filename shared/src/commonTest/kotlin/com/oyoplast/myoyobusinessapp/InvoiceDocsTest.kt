package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** OYO-SYNC-04: credit invoices through the single documents path (`docs` → `journal` → `book-feed`). */
class InvoiceDocsTest {
    private class MemoryStore(var value: String? = null) : BusinessStore {
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    private fun memoryBooks(): DeviceBooks {
        val backing = mutableMapOf<String, MemoryStore>()
        return DeviceBooks { name -> backing.getOrPut(name) { MemoryStore() } }
    }

    /** Two-line OYO2 invoice: 3×1200 − 100 + 2×2500 = 8500 whole riyal. */
    private fun invoiceRecord(kind: String, scope: String = "shop", owner: String = "9"): String {
        val base = "00000000-0000-4000-8000-00000000000"
        return listOf("OYO2", base + owner, base + "2", "+967700000001", scope, "+967700000002", "مورد أ", kind,
            "8500", "YER", "1700000000000").joinToString("\t") +
            "\tcredit\t\t2\tأكياس\t3\t1200\t0\t100\tكيس كبير\t2\t2500\t0\t0"
    }

    @Test fun invoiceDocumentLinesObeyTheServerArithmetic() {
        val items = listOf(
            InvoiceItem("p1", "أكياس", 3.0, 120_000L, 360_000L),
            InvoiceItem("p2", "كيس كبير", 2.0, 250_000L, 500_000L),
        )
        // Invoice-level discount 10 YER (1000 minor) is spread over the lines without rounding loss.
        val doc = assertNotNull(buildInvoiceDoc(items, 1_000L))
        assertEquals(850L, doc.amount)
        assertEquals(2, doc.lines.size)
        assertEquals(doc.amount, doc.lines.sumOf { it.qty * it.price - it.discount })
        assertEquals(10L, doc.lines.sumOf { it.discount })
        doc.lines.forEach { assertTrue(it.discount < it.qty * it.price) }
        // No discount: lines add up to the invoice total as entered.
        assertEquals(860L, assertNotNull(buildInvoiceDoc(items)).amount)
        // Anything that would need rounding stays local instead of going on the wire.
        assertNull(buildInvoiceDoc(listOf(InvoiceItem("p1", "أكياس", 1.5, 100_000L, 150_000L)), 0L))
        assertNull(buildInvoiceDoc(listOf(InvoiceItem("p1", "أكياس", 1.0, 100_050L, 100_050L)), 0L))
        assertNull(buildInvoiceDoc(listOf(InvoiceItem("p1", "أكياس", 1.0, 100_000L, 100_000L)), 50L))
        assertNull(buildInvoiceDoc(emptyList(), 0L))
    }

    @Test fun receiverCreatesMissingContactAndProductsThenPostsOnce() {
        val store = MemoryStore()
        val repo = BusinessRepository(store)
        val doc = assertNotNull(ConnectPosting.parse(invoiceRecord("buy")))
        assertEquals("9", doc.account)
        val party = assertNotNull(doc.prepareInvoice(repo))
        assertEquals("مورد أ", repo.contacts.single().name)
        assertEquals("+967700000002", repo.contacts.single().phone)
        assertEquals(Contact.ContactType.SUPPLIER, repo.contacts.single().type)
        assertEquals(setOf("أكياس", "كيس كبير"), repo.products.map { it.name }.toSet())
        assertTrue(doc.postBusiness(repo, BusinessRepository.FundsAccount.CASH, party))
        assertEquals(1, repo.invoices.size)
        assertEquals(850_000L, repo.contacts.single().balance)
        assertEquals(3.0, repo.products.first { it.name == "أكياس" }.stockQuantity)
        assertEquals(2.0, repo.products.first { it.name == "كيس كبير" }.stockQuantity)
        // The same document never posts twice — even after reopening the book.
        val copy = BusinessRepository(store)
        assertFalse(doc.postBusiness(copy, BusinessRepository.FundsAccount.CASH, party))
        assertEquals(1, copy.invoices.size)
    }

    @Test fun unknownDocumentIsNotInventedOnASaleLine() {
        // Receiver is the seller: it must own the goods, a missing product is never created.
        val repo = BusinessRepository(MemoryStore())
        val doc = assertNotNull(ConnectPosting.parse(invoiceRecord("sale")))
        val party = assertNotNull(doc.prepareInvoice(repo))
        assertTrue(repo.products.isEmpty())
        assertFalse(doc.postBusiness(repo, BusinessRepository.FundsAccount.CASH, party))
        assertTrue(repo.invoices.isEmpty())
    }

    @Test fun outboxKeepsInvoiceLinesAcrossRestartAndSendsThem() = runTest {
        val books = memoryBooks()
        val outbox = DocOutbox(books)
        val id = "33333333-3333-4333-8333-333333333333"
        val lines = listOf(DocInvoiceLine("أكياس", 3, 1200), DocInvoiceLine("كيس كبير", 2, 2500, 100))
        val doc = QueuedDoc(id = id, toPhone = "+967700000002", kind = "sale", amount = 8500L,
            method = "credit", reference = "", note = "فاتورة بيع", items = lines)
        assertTrue(outbox.enqueue(doc))
        // Survives a restart with its lines intact.
        assertEquals(listOf(doc), DocOutbox(books).list())
        // A total that does not match the lines is rejected instead of being sent wrong.
        val broken = doc.copy(amount = 9000L)
        assertNull(QueuedDoc.fromJson(broken.toJson()))
        var sentBody = ""
        val result = outbox.flush { raw ->
            val req = raw.removePrefix("api|")
            when {
                "\"op\":\"me\"" in req -> "200\n{\"id\":\"u-a\",\"phone\":\"+967700000001\"}"
                "\"op\":\"lookup\"" in req -> "200\n{\"id\":\"u-b\",\"name\":\"مشتري\"}"
                "\"op\":\"send\"" in req -> { sentBody = req; "200\n{\"id\":\"$id\",\"status\":\"pending\"}" }
                else -> "400\n{}"
            }
        }
        assertEquals(OutboxFlushResult(sent = 1, failedPermanent = 0, retryLater = 0), result)
        assertTrue(outbox.list().isEmpty())
        assertTrue("\"kind\":\"sale\"" in sentBody)
        assertTrue("\"method\":\"credit\"" in sentBody)
        assertTrue("\"amount\":8500" in sentBody)
        assertTrue("\"items\":[" in sentBody)
        assertTrue("\"name\":\"أكياس\"" in sentBody && "\"qty\":3" in sentBody && "\"price\":1200" in sentBody)
        assertTrue("\"discount\":100" in sentBody)
        assertTrue("\"beneficiary\"" !in sentBody)
    }
}
