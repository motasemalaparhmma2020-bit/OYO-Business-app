package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.Composable

/** Password-protected, authenticated export. Never silently export plaintext. */
expect suspend fun encryptPersonalBackup(payload: String, password: String): String?
expect suspend fun decryptPersonalBackup(payload: String, password: String): String?

interface PersonalBackupFiles {
    fun save(encrypted: String, completed: (Boolean) -> Unit)
    fun pick(completed: (String?) -> Unit)
}
@Composable expect fun rememberPersonalBackupFiles(): PersonalBackupFiles
