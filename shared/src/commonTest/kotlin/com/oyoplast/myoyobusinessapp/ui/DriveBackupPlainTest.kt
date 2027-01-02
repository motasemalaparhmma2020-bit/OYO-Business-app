package com.oyoplast.myoyobusinessapp.ui

import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessStore
import com.oyoplast.myoyobusinessapp.data.PersonalRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * OYO-BACKUP-PLAIN: the Google Drive backup stays plain text and automatic.
 * No password, no key, no transformation — for either book.
 */
class DriveBackupPlainTest {
    private class Store : BusinessStore {
        var saved: String? = null
        override fun load() = saved
        override fun compareAndSet(expected: String?, next: String): Boolean {
            if (saved != expected) return false
            saved = next
            return true
        }
    }

    @Test fun driveBackupSendsTheLedgerAsIs() = runTest {
        val payload = "15:OYO-BUSINESS-24::plain-backup-check"
        assertEquals(payload, businessDriveBook(BusinessRepository(Store())).seal(payload))
        assertEquals(payload, personalDriveBook(PersonalRepository(Store())).seal(payload))
    }
}
