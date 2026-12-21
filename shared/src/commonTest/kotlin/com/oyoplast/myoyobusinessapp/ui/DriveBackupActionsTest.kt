package com.oyoplast.myoyobusinessapp.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DriveBackupActionsTest {
    private val fresh = DriveBackupActions(
        permitted = true, linked = false, protectionReady = false,
        hasUploadableData = false, emptyForRestore = true, busy = false,
    )

    @Test fun newEmptyAccountCanConnectGoogleBeforeAnyDataOrRecoverySecret() {
        assertTrue(fresh.canLink)
        assertTrue(fresh.canRestore)
        assertFalse(fresh.canBackup)
    }

    @Test fun connectedAccountNeedsProtectionBeforeUpload() {
        val linked = fresh.copy(linked = true, hasUploadableData = true, emptyForRestore = false)
        assertTrue(linked.canProtect)
        assertFalse(linked.canBackup)
        assertTrue(linked.copy(protectionReady = true).canBackup)
        assertFalse(linked.copy(protectionReady = true).canRestore)
    }

    @Test fun restoreEntryNeverOffersNewBackup() {
        val restoring = fresh.copy(restoreOnly = true)
        assertFalse(restoring.canLink)
        assertFalse(restoring.canProtect)
        assertFalse(restoring.canBackup)
        assertTrue(restoring.canRestore)
    }

    @Test fun permissionBusyAndInvalidLinkPreventOperations() {
        listOf(fresh.copy(permitted = false), fresh.copy(busy = true), fresh.copy(unreadableLink = true)).forEach {
            assertFalse(it.canLink)
            assertFalse(it.canProtect)
            assertFalse(it.canBackup)
            assertFalse(it.canRestore)
        }
    }
}
