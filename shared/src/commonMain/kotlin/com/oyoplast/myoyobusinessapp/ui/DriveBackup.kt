package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessAction
import com.oyoplast.myoyobusinessapp.data.PersonalRepository

/** Native platform service. Drive receives the plain ledger export; no password or encryption. */
class DriveBook(
    val kind: String,
    val canManage: () -> Boolean,
    val snapshot: () -> String,
    val canUpload: () -> Boolean,
    val canRestore: () -> Boolean,
    val seal: suspend (String) -> String?,
    val restore: suspend (String) -> Boolean,
)
interface GoogleDriveBackup {
    @Composable fun Controls(book: DriveBook, restoreOnly: Boolean = false)
    @Composable fun Auto(book: DriveBook)
}
val LocalGoogleDriveBackup = staticCompositionLocalOf<GoogleDriveBackup?> { null }

internal fun businessDriveBook(repo: BusinessRepository) = DriveBook(
    "business", { repo.canPerform(BusinessAction.BACKUP) }, { repo.exportBusinessBackup() },
    { repo.canPerform(BusinessAction.BACKUP) && !repo.emptyForSync },
    { repo.canPerform(BusinessAction.BACKUP) && repo.emptyForSync },
    { data -> data },
    { data -> repo.restoreBusinessBackupIntoEmpty(data) },
)
internal fun personalDriveBook(repo: PersonalRepository) = DriveBook(
    "personal", { true }, { repo.exportBackup() }, { !repo.emptyForSync }, { repo.emptyForSync },
    { data -> data },
    { data -> repo.perform { restoreEmpty(data) } },
)

/** Yemen calendar day index (UTC+3) used to guarantee one backup per day. */
internal fun driveDayKey(now: Long): Long = ((now + 10_800_000L) / 86_400_000L)
