package com.oyoplast.myoyobusinessapp.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DriveBackupActionsTest {
    private val fresh = DriveBackupActions(
        permitted = true, linked = false,
        hasUploadableData = false, emptyForRestore = true, busy = false,
    )

    @Test fun newEmptyAccountCanConnectGoogleBeforeAnyData() {
        assertTrue(fresh.canLink)
        assertTrue(fresh.canRestore)
        assertFalse(fresh.canBackup)
    }

    @Test fun connectedAccountUploadsWithoutProtectionStep() {
        val linked = fresh.copy(linked = true, hasUploadableData = true, emptyForRestore = false)
        assertTrue(linked.canBackup)
        assertFalse(linked.canRestore)
    }

    @Test fun restoreEntryNeverOffersNewBackup() {
        val restoring = fresh.copy(restoreOnly = true)
        assertFalse(restoring.canLink)
        assertFalse(restoring.canBackup)
        assertTrue(restoring.canRestore)
    }

    @Test fun permissionBusyAndInvalidLinkPreventOperations() {
        listOf(fresh.copy(permitted = false), fresh.copy(busy = true), fresh.copy(unreadableLink = true)).forEach {
            assertFalse(it.canLink)
            assertFalse(it.canBackup)
            assertFalse(it.canRestore)
        }
    }
}
