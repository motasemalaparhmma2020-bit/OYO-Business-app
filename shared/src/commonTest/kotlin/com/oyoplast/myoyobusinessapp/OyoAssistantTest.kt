package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import kotlin.test.*

class OyoAssistantTest {
    private val now = 1767225600000L // 2026-01-01T00:00:00Z, deterministic day boundary

    private fun business() = BusinessRepository(nowMillis = { now }).apply {
        assertTrue(addProduct(Product("p", "أكياس", "1001", 200L, 300L, 5.0, "تغليف", "باكت")))
        assertTrue(addProduct(Product("q", "علب", "1002", 100L, 150L, 1.0, "تغليف", "قطعة", minimumStock = 3.0)))
        assertTrue(addContact(Contact("c", "أحمد", "770123456", Contact.ContactType.CUSTOMER, 0L)))
        assertTrue(addContact(Contact("s", "مورد البلاستيك", "770654321", Contact.ContactType.SUPPLIER, 0L)))
        assertTrue(processPurchase("s", "مورد البلاستيك", listOf(InvoiceItem("p", "أكياس", 10.0, 200L, 2000L)), 0))
        assertTrue(processSale("c", "أحمد", listOf(InvoiceItem("p", "أكياس", 2.0, 300L, 600L)), 0, 0))
    }

    private fun context(b: BusinessRepository? = null, p: PersonalRepository? = null) = AssistantContext(b, p, now)

    @Test fun accountantFindsStatementByNameAndPhone() {
        val b = business()
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "كشف حساب أحمد", context(b)).text.contains("أحمد"))
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "حساب 770123456", context(b)).text.contains("الرصيد"))
    }

    @Test fun accountantFindsInvoiceByNumberAndReportsProfit() {
        val b = business()
        val id = b.invoices.last().id
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "فاتورة $id", context(b)).text.contains(id))
        val profit = OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "ربح اليوم", context(b)).text
        assertTrue(profit.contains("الصافي"))
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "أرصدة الصناديق", context(b)).text.contains("الصندوق"))
    }

    @Test fun inventoryReportsLowStagnantAndProductDetails() {
        val b = business()
        assertTrue(OyoAssistant.ask(AssistantAgent.INVENTORY, "أصناف ناقصة", context(b)).text.contains("علب"))
        val stagnant = OyoAssistant.ask(AssistantAgent.INVENTORY, "أصناف راكدة", context(b)).text
        assertTrue(stagnant.contains("علب"))
        assertTrue(!stagnant.contains("أكياس"))
        assertTrue(OyoAssistant.ask(AssistantAgent.INVENTORY, "صنف أكياس", context(b)).text.contains("1001"))
    }

    @Test fun salesReportsTodayCreditAndBestSellers() {
        val b = business()
        assertTrue(OyoAssistant.ask(AssistantAgent.SALES, "مبيعات اليوم", context(b)).text.contains("مبيعات اليوم"))
        assertTrue(OyoAssistant.ask(AssistantAgent.SALES, "العملاء الآجلون", context(b)).text.contains("أحمد"))
        assertTrue(OyoAssistant.ask(AssistantAgent.SALES, "الأكثر بيعًا", context(b)).text.contains("أكياس"))
    }

    @Test fun advisorGivesPlanAnalysisAndWarnings() {
        val b = business()
        assertTrue(OyoAssistant.ask(AssistantAgent.ADVISOR, "خطة شهرية", context(b)).text.contains("خطة مقترحة"))
        assertTrue(OyoAssistant.ask(AssistantAgent.ADVISOR, "حلل الربح", context(b)).text.contains("الصافي"))
    }

    @Test fun supportExplainsBackupSyncAndPos() {
        assertTrue(OyoAssistant.ask(AssistantAgent.SUPPORT, "كيف أنسخ بياناتي", context()).text.contains("النسخ الاحتياطي"))
        assertTrue(OyoAssistant.ask(AssistantAgent.SUPPORT, "كيف تعمل المزامنة", context()).text.contains("المزامنة"))
        assertTrue(OyoAssistant.ask(AssistantAgent.SUPPORT, "مشكلة في المتجر", context()).text.contains("المتجر"))
    }

    @Test fun personalBookAnswersStayInsideDeviceData() {
        val p = PersonalRepository(nowMillis = { now })
        assertTrue(p.post("1", PersonalKind.INCOME, 5000, "راتب"))
        assertTrue(p.post("2", PersonalKind.EXPENSE, 1200, "منزل"))
        assertTrue(p.addDebt("3", "كريم", "733000000", true, 500, "2025-12-01", "", 0, false))
        assertTrue(p.addGoal("4", "تعليم", 9000))
        val ctx = context(p = p)
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "كشف حساب كريم", ctx).text.contains("كريم"))
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "مصروفاتي", ctx).text.contains("الصافي"))
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "رصيدي", ctx).text.contains("إجمالي النقد"))
        assertTrue(OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "الادخار", ctx).text.contains("تعليم"))
    }

    @Test fun conversationRoutesSuggestedQuestionsToCorrectAgent() {
        val ctx=context(business())
        assertEquals(AssistantAgent.SALES,OyoAssistant.route(AssistantAgent.ACCOUNTANT,"مبيعات اليوم",ctx))
        assertEquals(AssistantAgent.ADVISOR,OyoAssistant.route(AssistantAgent.SALES,"حلل الربح",ctx))
        assertEquals(AssistantAgent.SUPPORT,OyoAssistant.route(AssistantAgent.ADVISOR,"كيف أرسل سندًا",ctx))
        assertTrue(OyoAssistant.ask(AssistantAgent.SUPPORT,"الإبلاغ عن مشكلة",ctx).text.contains("مشاركة البلاغ"))
        assertTrue(OyoAssistant.ask(AssistantAgent.SUPPORT,"كيف تعمل المزامنة",ctx).text.contains("Google"))
    }

    @Test fun unknownQueryReturnsGuidanceInsteadOfCrash() {
        val reply = OyoAssistant.ask(AssistantAgent.ACCOUNTANT, "سؤال غير معروف تمامًا", context(business()))
        assertTrue(reply.text.isNotBlank())
        assertTrue(reply.suggestions.isNotEmpty())
    }
}
