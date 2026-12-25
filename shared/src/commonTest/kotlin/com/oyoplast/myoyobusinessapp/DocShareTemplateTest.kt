package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

/** OYO-SHARE-01: exact message template + bilingual document card for all 5 document types. */
class DocShareTemplateTest {
    private class MemoryStore(var value: String? = null) : BusinessStore {
        override fun load() = value
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    private fun letterhead() = ShopLetterhead(
        nameAr = "اويو بلاست للبلاستيك ومستلزمات التغليف",
        nameEn = "OYO PLAST For plastics and packaging supplies",
        addressAr = "ذمار / مدينة الشرق - صنعاء / شارع الثلاثين",
        addressEn = "Dhamar / Sana'a",
        phones = "774997589 / 772577812",
        logoText = "OYO",
    )

    @Test fun paymentVoucherMatchesReferenceMessageVerbatim() {
        val (card, msg) = DocShareTemplate.forVoucher(
            letterhead = letterhead(),
            voucherType = Voucher.VoucherType.PAYMENT,
            number = "668",
            date = "2026-12-25",
            partyName = "عبدالاله احمد قايد الابارة",
            isCustomer = false,
            fundTitle = "الصندوق",
            note = "ايداع جيب الى حسابكم",
            amountMinor = 520_000L,    // 5,200 YER
            balanceMinor = 47_323_000L, // 473,230 YER owed to supplier
            currencyName = "ريال",
        )
        assertEquals(
            """
            إشعار من اويو بلاست للبلاستيك ومستلزمات التغليف:
            عليكم 5,200 ريال
            سند صرف رقم #668
            ايداع جيب الى حسابكم
            رصيدكم الحالي: لكم 473,230 ريال
            """.trimIndent(),
            msg
        )
        assertEquals("سند صرف", card.docType)
        assertEquals("668", card.number)
        assertEquals("YR 5,200", card.totalAmountText)
        assertEquals(1, card.rows.size)
        assertEquals("YR", card.rows.single().currency)
        assertTrue(card.showSignature)
        assertTrue(card.toJson().contains("\"nameEn\":\"OYO PLAST"))
    }

    @Test fun receiptVoucherUsesCustomerDirection() {
        val (_, msg) = DocShareTemplate.forVoucher(
            letterhead = letterhead(),
            voucherType = Voucher.VoucherType.RECEIPT,
            number = "12",
            date = "2026-12-26",
            partyName = "عميل",
            isCustomer = true,
            fundTitle = "الصندوق",
            note = "دفعة من الحساب",
            amountMinor = 1_000_000L,  // 10,000 YER
            balanceMinor = 2_500_000L, // 25,000 YER owed by customer
        )
        assertTrue("لكم 10,000 ريال" in msg)
        assertTrue("سند قبض رقم #12" in msg)
        assertTrue("رصيدكم الحالي: عليكم 25,000 ريال" in msg)
    }

    @Test fun salePurchaseAndReturnsHaveCorrectDirections() {
        val sale = Invoice(
            id = "S-101", type = Invoice.InvoiceType.SALE,
            contactId = "c", contactName = "محمد",
            items = listOf(InvoiceItem("p", "شاي", 2.0, 150_000L, 300_000L)),
            totalAmount = 300_000L, discount = 0L, paidAmount = 0L,
            timestamp = 1700000000000L, status = Invoice.InvoiceStatus.COMPLETED,
        )
        val (saleCard, saleMsg) = DocShareTemplate.forInvoice(letterhead(), sale, "2026-12-26", 300_000L)
        assertEquals("فاتورة بيع", saleCard.docType)
        assertTrue("عليكم 3,000 ريال" in saleMsg)
        assertTrue("رصيدكم الحالي: عليكم 3,000 ريال" in saleMsg)

        val purchase = sale.copy(id = "P-202", type = Invoice.InvoiceType.PURCHASE, contactName = "مورد")
        val (purCard, purMsg) = DocShareTemplate.forInvoice(letterhead(), purchase, "2026-12-26", 300_000L)
        assertEquals("فاتورة شراء", purCard.docType)
        assertTrue("لكم 3,000 ريال" in purMsg)
        assertTrue("رصيدكم الحالي: لكم 3,000 ريال" in purMsg)
    }

    @Test fun statementCardFormatsLedgerAndLetterheadPersists() {
        val backing = mutableMapOf<String, MemoryStore>()
        val books = DeviceBooks { name -> backing.getOrPut(name) { MemoryStore() } }
        val lh = letterhead()
        assertTrue(ShopLetterhead.save(books, "business", lh))
        val loaded = ShopLetterhead.load(books, "business")
        assertEquals(lh.nameEn, loaded.nameEn)
        assertEquals(lh.phones, loaded.phones)

        val contact = Contact("C-1", "عميل تجريبي", "772577812", Contact.ContactType.CUSTOMER, 500_000L)
        val rows = listOf(
            ContactLedgerRow(1700000000000L, "فاتورة بيع", "S-1", "", 500_000L, 0L, 500_000L)
        )
        val (card, msg) = DocShareTemplate.forStatement(loaded, contact, rows, "2026-12-26")
        assertEquals("كشف حساب", card.docType)
        assertEquals(1, card.rows.size)
        assertTrue("كشف حساب رقم #C-1" in msg)
        assertTrue("رصيدكم الحالي: عليكم 5,000 ريال" in msg)
    }

    @Test fun cleansPhoneForSmsAndWhatsApp() {
        assertEquals("967772577812", DocShareTemplate.cleanPhoneForIntent("772577812"))
        assertEquals("967772577812", DocShareTemplate.cleanPhoneForIntent("0772577812"))
        assertEquals("967772577812", DocShareTemplate.cleanPhoneForIntent("+967 772-577-812"))
        assertEquals("967772577812", DocShareTemplate.cleanPhoneForIntent("٧٧٢٥٧٧٨١٢"))
        assertEquals("", DocShareTemplate.cleanPhoneForIntent(""))
    }
}
