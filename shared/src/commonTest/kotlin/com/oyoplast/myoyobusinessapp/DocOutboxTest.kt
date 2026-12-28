package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** OYO-SYNC-03: helpers + offline outbox for sending vouchers via the documents path. */
class DocOutboxTest {
    private class MemoryStore(var value: String? = null) : BusinessStore {
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    private fun memoryBooks(): Pair<MutableMap<String, MemoryStore>, DeviceBooks> {
        val backing = mutableMapOf<String, MemoryStore>()
        return backing to DeviceBooks { name -> backing.getOrPut(name) { MemoryStore() } }
    }

    @Test fun normalizesYemeniPhonesAndRejectsInvalid() {
        assertEquals("+967772577812", normalizeYemeniPhone("772577812"))
        assertEquals("+967772577812", normalizeYemeniPhone("967772577812"))
        assertEquals("+967772577812", normalizeYemeniPhone("00967772577812"))
        assertEquals("+967772577812", normalizeYemeniPhone("+967 772-577-812"))
        assertEquals("+967772577812", normalizeYemeniPhone("٧٧٢٥٧٧٨١٢"))
        assertNull(normalizeYemeniPhone("12345"))
        assertNull(normalizeYemeniPhone("+966501234567"))
    }

    @Test fun mapsMethodsReferencesAndUuids() {
        assertEquals("cash", voucherDocMethod(BusinessRepository.FundsAccount.CASH))
        assertEquals("jaib", voucherDocMethod(BusinessRepository.FundsAccount.WALLET))
        assertEquals("bank", voucherDocMethod(BusinessRepository.FundsAccount.BANK))
        assertEquals("AB-12345", cleanDocReference("ab-12345$#"))
        val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
        val a = newDocUuid()
        val b = newDocUuid()
        assertTrue(uuid.matches(a))
        assertTrue(uuid.matches(b))
        assertNotEquals(a, b)
    }

    @Test fun outboxPersistsDeduplicatesRetriesOfflineAndFlushesIdempotently() = runTest {
        val (backing, books) = memoryBooks()
        val outbox = DocOutbox(books)
        val id = "11111111-1111-4111-8111-111111111111"
        val doc = QueuedDoc(
            id = id, toPhone = "+967700000002", kind = "receive", amount = 5000L,
            method = "jaib", reference = "JB-12345", note = "دفعة", createdAt = 1700000000000L
        )
        assertTrue(outbox.enqueue(doc))
        assertTrue(outbox.enqueue(doc)) // duplicate id is ignored
        assertEquals(1, outbox.list().size)

        // Simulate app restart reading from the same backing store.
        val restarted = DocOutbox(DeviceBooks { name -> backing.getOrPut(name) { MemoryStore() } })
        assertEquals(listOf(doc), restarted.list())

        // Offline: stays queued for retry without setting a permanent error.
        val offline = restarted.flush { "503\n{\"error\":\"offline\"}" }
        assertEquals(OutboxFlushResult(sent = 0, failedPermanent = 0, retryLater = 1), offline)
        assertEquals(1, restarted.list().size)
        assertEquals("", restarted.list().single().lastError)

        // Back online: sends with exact same UUID + beneficiary for jaib receive (= sender phone).
        var sentBody = ""
        val online = restarted.flush { raw ->
            val req = raw.removePrefix("api|")
            when {
                "\"op\":\"me\"" in req -> "200\n{\"id\":\"u-a\",\"phone\":\"+967700000001\"}"
                "\"op\":\"lookup\"" in req -> "200\n{\"id\":\"u-b\",\"name\":\"مشتري\"}"
                "\"op\":\"send\"" in req -> { sentBody = req; "200\n{\"id\":\"$id\",\"status\":\"pending\"}" }
                else -> "400\n{}"
            }
        }
        assertEquals(OutboxFlushResult(sent = 1, failedPermanent = 0, retryLater = 0), online)
        assertTrue(restarted.list().isEmpty())
        assertTrue("\"id\":\"$id\"" in sentBody)
        assertTrue("\"beneficiary\":\"+967700000001\"" in sentBody)
        assertTrue("\"amount\":5000" in sentBody)
    }

    @Test fun permanentErrorStopsRetryingUntilReset() = runTest {
        val (_, books) = memoryBooks()
        val outbox = DocOutbox(books)
        val id = "22222222-2222-4222-8222-222222222222"
        outbox.enqueue(QueuedDoc(id, "+967700000099", "pay", 1000L, "cash", "", "صرف"))
        val res = outbox.flush { raw ->
            if ("\"op\":\"me\"" in raw) "200\n{\"id\":\"u-a\",\"phone\":\"+967700000001\"}"
            else "404\n{\"error\":\"لا يوجد حساب مطابق\"}"
        }
        assertEquals(1, res.failedPermanent)
        assertEquals("لا يوجد حساب مطابق", outbox.list().single().lastError)
        // Second flush skips permanently failed item.
        var calls = 0
        outbox.flush { calls++; "200\n{}" }
        assertEquals(0, calls)
        // Reset allows retry.
        assertTrue(outbox.resetError(id))
        assertEquals("", outbox.list().single().lastError)
    }

    @Test fun queuedDocExposesSyncStatus() {
        val id = "33333333-3333-4333-8333-333333333333"
        val waiting = QueuedDoc(id, "+967700000099", "pay", 1000L, "cash", "", "صرف")
        assertEquals("PENDING_SEND", waiting.status)
        assertEquals("FAILED", waiting.copy(lastError = "لا يوجد حساب مطابق").status)
    }
}
