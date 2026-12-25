package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.mirrorOfSenderReceipt
import com.oyoplast.myoyobusinessapp.data.phoneKey
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Voucher
import kotlin.test.*

/** OYO-NOTICE-05: a notice is the sender's side of a voucher; the receiver books the mirror side. */
class NoticeMirrorTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    @Test fun aReceiptByTheSenderIsAPaymentByTheReceiver() {
        val mirror = mirrorOfSenderReceipt(true)
        assertEquals(Voucher.VoucherType.PAYMENT, mirror.voucher)
        assertEquals(Contact.ContactType.SUPPLIER, mirror.party)
        assertEquals("سند صرف", mirror.title)
    }

    @Test fun aPaymentByTheSenderIsAReceiptByTheReceiver() {
        val mirror = mirrorOfSenderReceipt(false)
        assertEquals(Voucher.VoucherType.RECEIPT, mirror.voucher)
        assertEquals(Contact.ContactType.CUSTOMER, mirror.party)
        assertEquals("سند قبض", mirror.title)
    }

    @Test fun phoneKeysMatchOnTheLastNineDigits() {
        assertEquals("700000511", phoneKey("+967 700 000 511"))
        assertEquals("700000511", phoneKey("700000511"))
        assertEquals("", phoneKey(""))
    }

    /** Accepting a sender's receipt must take money out of the receiver's fund, not add to it. */
    @Test fun acceptingASendersReceiptPaysOutOfTheReceiversFund() {
        val repo = BusinessRepository(Store())
        assertTrue(repo.postCash("cap", BusinessRepository.CashKind.CAPITAL_DEPOSIT, 10_000_000, "تمويل"))
        val mirror = mirrorOfSenderReceipt(true)
        assertTrue(repo.addContact(Contact("s1", "تاجر أ", "700000511", mirror.party, 0)))
        val before = repo.fundsBalance(BusinessRepository.FundsAccount.CASH)
        assertTrue(repo.addVoucher(
            Voucher("NV-1", mirror.voucher, "s1", "تاجر أ", 50_000, 1L, "قبول إشعار"),
            BusinessRepository.FundsAccount.CASH))
        assertEquals(before - 50_000, repo.fundsBalance(BusinessRepository.FundsAccount.CASH))
        // The same id can never post twice, whichever screen retries the tap.
        assertFalse(repo.addVoucher(
            Voucher("NV-1", mirror.voucher, "s1", "تاجر أ", 50_000, 1L, "قبول إشعار"),
            BusinessRepository.FundsAccount.CASH))
    }
}
