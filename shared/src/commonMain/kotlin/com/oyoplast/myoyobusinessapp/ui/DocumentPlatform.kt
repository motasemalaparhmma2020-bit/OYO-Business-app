package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.DocCard

/** Provides the active [DeviceBooks] store for reading letterhead settings without changing call sites. */
internal val LocalDeviceBooks = staticCompositionLocalOf<DeviceBooks?> { null }

/**
 * OYO-SHARE-02: sends notifications and documents from the user's own phone apps — no API, no
 * SMS provider, and no SEND_SMS permission.
 */
internal interface DocShareActions {
    fun sendSms(phone: String, message: String)
    fun sendWhatsApp(phone: String, message: String, card: DocCard)
    fun sharePdf(card: DocCard)
    fun print(card: DocCard)
}

/** The document is a copy of recorded accounting data, never proof of an external payment. */
@Composable internal expect fun platformDocumentAction(): ((String,String,String)->Unit)?
@Composable internal expect fun platformDocShareActions(): DocShareActions?
@Composable internal expect fun platformProofPicker(): (((String)->Unit)->Unit)?
@Composable internal expect fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)?
