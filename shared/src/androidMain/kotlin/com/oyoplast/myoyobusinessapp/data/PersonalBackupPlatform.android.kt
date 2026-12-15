package com.oyoplast.myoyobusinessapp.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private const val VERSION = "OYO-ENC-1"
private const val LIMIT = 8 * 1024 * 1024
private fun ByteArray.hex(): String = joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }
private fun String.unhex(): ByteArray {
    require(length % 2 == 0 && all { it in '0'..'9' || it in 'a'..'f' })
    return ByteArray(length/2) { substring(it*2,it*2+2).toInt(16).toByte() }
}
private fun key(password: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(password.toCharArray(), salt, 600000, 256)
    try {
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    } finally { spec.clearPassword() }
}
actual suspend fun encryptPersonalBackup(payload: String, password: String): String? = withContext(Dispatchers.Default) {
    runCatching {
        require(password.length in 12..128)
        val plain = payload.encodeToByteArray()
        require(plain.size <= LIMIT)
        val rng = SecureRandom()
        val salt = ByteArray(16).also(rng::nextBytes)
        val iv = ByteArray(12).also(rng::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password,salt), GCMParameterSpec(128,iv))
        cipher.updateAAD(VERSION.encodeToByteArray())
        listOf(VERSION,salt.hex(),iv.hex(),cipher.doFinal(plain).hex()).joinToString(":")
    }.getOrNull()
}
actual suspend fun decryptPersonalBackup(payload: String, password: String): String? = withContext(Dispatchers.Default) {
    runCatching {
        require(password.length in 12..128 && payload.length <= 2*LIMIT+128)
        val parts=payload.split(':');require(parts.size==4&&parts[0]==VERSION&&parts[1].length==32&&parts[2].length==24)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(password,parts[1].unhex()),GCMParameterSpec(128,parts[2].unhex()))
        cipher.updateAAD(VERSION.encodeToByteArray())
        cipher.doFinal(parts[3].unhex()).decodeToString(throwOnInvalidSequence=true)
    }.getOrNull()
}
@Composable actual fun rememberPersonalBackupFiles(): PersonalBackupFiles {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<String,(Boolean)->Unit>?>(null) }
    var reader by remember { mutableStateOf<((String?)->Unit)?>(null) }
    val saveLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val job=pending;pending=null
        if(job!=null)scope.launch {
            val ok=withContext(Dispatchers.IO) {
                runCatching { require(uri!=null); context.contentResolver.openOutputStream(uri,"w")!!.use { it.write(job.first.encodeToByteArray()) } }.isSuccess
            }
            job.second(ok)
        }
    }
    val pickLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback=reader;reader=null
        if(callback!=null)scope.launch {
            val value=withContext(Dispatchers.IO) {
                runCatching {
                    require(uri!=null)
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        val output=java.io.ByteArrayOutputStream()
                        val buffer=ByteArray(8192)
                        while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=2*LIMIT+128);output.write(buffer,0,n)}
                        output.toByteArray().decodeToString(throwOnInvalidSequence=true)
                    }
                }.getOrNull()
            }
            callback(value)
        }
    }
    return remember(saveLauncher,pickLauncher) { object:PersonalBackupFiles {
        override fun save(encrypted:String,completed:(Boolean)->Unit) {
            if(pending!=null){completed(false);return}
            pending=encrypted to completed
            try{saveLauncher.launch("OYO-Encrypted.oyobak")}catch(_:Exception){pending=null;completed(false)}
        }
        override fun pick(completed:(String?)->Unit) {
            if(reader!=null){completed(null);return}
            reader=completed
            try{pickLauncher.launch(arrayOf("application/octet-stream","text/plain","*/*"))}catch(_:Exception){reader=null;completed(null)}
        }
    } }
}
