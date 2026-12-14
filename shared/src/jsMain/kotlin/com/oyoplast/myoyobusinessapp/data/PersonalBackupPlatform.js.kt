package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private fun bridgeCrypt(encrypt:Boolean,payload:String,password:String,callback:(String)->Unit):Unit { js("globalThis.oyoPersonalBackup.crypt(encrypt,payload,password,callback)") }
private fun bridgeSave(payload:String,callback:(Boolean)->Unit):Unit { js("globalThis.oyoPersonalBackup.save(payload,callback)") }
private fun bridgePick(callback:(String)->Unit):Unit { js("globalThis.oyoPersonalBackup.pick(callback)") }
actual suspend fun encryptPersonalBackup(payload: String,password: String): String? =
    suspendCoroutine { c -> bridgeCrypt(true,payload,password) { result -> c.resume(result.takeIf{it.startsWith("V")}?.drop(1)) } }
actual suspend fun decryptPersonalBackup(payload: String,password: String): String? =
    suspendCoroutine { c -> bridgeCrypt(false,payload,password) { result -> c.resume(result.takeIf{it.startsWith("V")}?.drop(1)) } }
@Composable actual fun rememberPersonalBackupFiles(): PersonalBackupFiles = remember {
    object:PersonalBackupFiles {
        override fun save(encrypted:String,completed:(Boolean)->Unit) = bridgeSave(encrypted,completed)
        override fun pick(completed:(String?)->Unit) = bridgePick { result -> completed(result.takeIf{it.startsWith("V")}?.drop(1)) }
    }
}
