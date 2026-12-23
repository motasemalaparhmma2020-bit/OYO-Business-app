package com.oyoplast.myoyobusinessapp

import com.oyoplast.myoyobusinessapp.ui.*
import kotlinx.serialization.json.*
import kotlin.test.*

class OyoInboxTest {
    private fun row(id:String, author:String="sender", peer:String="owner", status:String="pending") =
        buildJsonObject { put("id",id);put("author",author);put("peer",peer);put("status",status);put("digest","v1") }

    @Test fun keepsIncomingHistoryAndOutgoingUpdatesButNeverAnotherAccountsMessages() {
        val incoming=row("one",status="accepted")
        val outgoing=row("two",author="owner",peer="other",status="rejected")
        val unrelated=row("three",peer="other")
        assertEquals(listOf(incoming,outgoing),notificationRows(listOf(incoming,outgoing,unrelated,incoming),"owner"))
    }

    @Test fun readingDoesNotApproveAMessageAndChangedStatusBecomesUnread() {
        val state=OyoInboxState()
        val pending=row("one")
        state.rows=listOf(pending)
        state.persist={true}
        assertEquals(1,state.unreadCount)
        state.markRead(pending)
        assertEquals(0,state.unreadCount)
        assertEquals("pending",state.rows.single()["status"]?.jsonPrimitive?.content)
        state.rows=listOf(row("one",status="accepted"))
        assertEquals(1,state.unreadCount)
    }

    @Test fun failedReadPersistenceKeepsUnreadIndicator() {
        val state=OyoInboxState()
        state.rows=listOf(row("one"));state.persist={false}
        state.markAllRead()
        assertEquals(1,state.unreadCount)
        assertTrue(state.error.isNotBlank())
    }

    @Test fun normalizesYemeniNumbersAndRejectsIncompleteNumbers() {
        assertEquals("+967771234567",oyoPhone("٧٧١٢٣٤٥٦٧"))
        assertEquals("+967771234567",oyoPhone("00967 771234567"))
        assertEquals("",oyoPhone("77123456"))
        assertEquals("",oyoPhone("671234567"))
    }
}
