package com.oyoplast.myoyobusinessapp.ui

import android.content.ContentResolver
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun platformPhoneContactPicker(): (((String, String) -> Unit) -> Unit)? {
    val context = LocalContext.current
    var callback by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        val result = if (uri == null) null else readContact(context.contentResolver, uri)
        val deliver = callback
        callback = null
        if (result != null) deliver?.invoke(result.first, result.second)
    }
    return remember(launcher) {
        { cb: (String, String) -> Unit ->
            callback = cb
            runCatching { launcher.launch(null) }.onFailure { callback = null }
        }
    }
}

private fun readContact(resolver: ContentResolver, uri: android.net.Uri): Pair<String, String>? {
    var name = ""
    var number = ""
    var contactId = ""
    runCatching {
        resolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts._ID), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0)?.trim().orEmpty()
                    contactId = cursor.getString(1)?.trim().orEmpty()
                }
            }
    }
    if (contactId.isNotBlank()) {
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
                arrayOf(contactId), null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) number = cursor.getString(0)?.trim().orEmpty()
            }
        }
    }
    return if (name.isBlank() && number.isBlank()) null else name to number
}
