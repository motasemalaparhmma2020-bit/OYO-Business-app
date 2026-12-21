package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessAction
import com.oyoplast.myoyobusinessapp.data.PersonalRepository
import com.oyoplast.myoyobusinessapp.data.encryptPersonalBackup
import com.oyoplast.myoyobusinessapp.data.decryptPersonalBackup

/** Native platform service. Only authenticated Drive requests receive encrypted exports. */
class DriveBook(
    val kind: String,
    val snapshot: () -> String,
    val canUpload: () -> Boolean,
    val canRestore: () -> Boolean,
    val seal: suspend (String, String) -> String?,
    val restore: suspend (String, String) -> Boolean,
)
interface GoogleDriveBackup {
    @Composable fun Controls(book: DriveBook)
    @Composable fun Auto(book: DriveBook)
}
val LocalGoogleDriveBackup = staticCompositionLocalOf<GoogleDriveBackup?> { null }

internal fun businessDriveBook(repo: BusinessRepository) = DriveBook(
    "business", { repo.exportBusinessBackup() },
    { repo.canPerform(BusinessAction.BACKUP) && !repo.emptyForSync },
    { repo.canPerform(BusinessAction.BACKUP) && repo.emptyForSync },
    { data, password -> encryptPersonalBackup(data, password) },
    { data, password -> decryptPersonalBackup(data, password)?.let { repo.restoreBusinessBackupIntoEmpty(it) } == true },
)
internal fun personalDriveBook(repo: PersonalRepository) = DriveBook(
    "personal", { repo.exportBackup() }, { !repo.emptyForSync }, { repo.emptyForSync },
    { data, password -> encryptPersonalBackup(data, password) },
    { data, password -> decryptPersonalBackup(data, password)?.let { decoded -> repo.perform { restoreEmpty(decoded) } } == true },
)
