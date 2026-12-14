package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

@JsFun("(encrypt,payload,password,callback) => globalThis.oyoPersonalBackup.crypt(encrypt,payload,password,callback)")
private external fun bridgeCrypt(encrypt:Boolean,payload:String,password:String,callback:(String)->Unit)
@JsFun("(payload,callback) => globalThis.oyoPersonalBackup.save(payload,callback)")
private external fun bridgeSave(payload:String,callback:(Boolean)->Unit)
@JsFun("(callback) => globalThis.oyoPersonalBackup.pick(callback)")
private external fun bridgePick(callback:(String)->Unit)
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
