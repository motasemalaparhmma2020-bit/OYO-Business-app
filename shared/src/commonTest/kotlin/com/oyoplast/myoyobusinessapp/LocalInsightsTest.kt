package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.Contact
import kotlin.test.*

class LocalInsightsTest {
    @Test fun keepsPersonalSavingsSeparateFromExpenses() {
        val repo = PersonalRepository()
        assertTrue(repo.post("1", PersonalKind.INCOME, 6000, ""))
        assertTrue(repo.addGoal("2", "تعليم", 9000))
        assertTrue(repo.transfer("3","MAIN","GOAL-2",2000))
        val before = repo.exportBackup()
        assertTrue(LocalInsights.personal(repo,"مصروفاتي").contains("الصافي 6,000"))
        assertTrue(LocalInsights.personal(repo,"الادخار").contains("2,000 ر.ي من 9,000 ر.ي"))
        assertEquals(before,repo.exportBackup())
    }
    @Test fun respectsBusinessScaleAndLocalRole() {
        val repo = BusinessRepository()
        assertTrue(repo.postCash("1", BusinessRepository.CashKind.OTHER_INCOME, 600000, "دخل"))
        assertTrue(repo.addContact(Contact("c","أحمد","770123456",Contact.ContactType.CUSTOMER,0)))
        assertTrue(LocalInsights.business(repo,"ربح اليوم").contains("6000 ر.ي"))
        assertTrue(LocalInsights.business(repo,"٧٧٠١").contains("أحمد"))
        repo.selectDemoRole(DemoRole.CASHIER)
        assertFalse(LocalInsights.business(repo,"احمد").contains("أحمد"))
    }
}
