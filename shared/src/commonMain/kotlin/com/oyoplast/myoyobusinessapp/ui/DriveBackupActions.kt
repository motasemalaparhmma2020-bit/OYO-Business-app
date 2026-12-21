package com.oyoplast.myoyobusinessapp.ui

/** One source of truth for actions; Google permission is not a backup or sync result. */
internal data class DriveBackupActions(
    val permitted: Boolean,
    val linked: Boolean,
    val protectionReady: Boolean,
    val hasUploadableData: Boolean,
    val emptyForRestore: Boolean,
    val busy: Boolean,
    val restoreOnly: Boolean = false,
    val unreadableLink: Boolean = false,
) {
    private val available get() = permitted && !busy && !unreadableLink
    val canLink get() = available && !restoreOnly && !linked
    val canProtect get() = available && !restoreOnly && linked && !protectionReady
    val canBackup get() = available && !restoreOnly && linked && protectionReady && hasUploadableData
    val canRestore get() = available && emptyForRestore
}
