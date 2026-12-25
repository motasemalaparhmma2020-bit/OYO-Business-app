package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.runtime.Composable

/** OYO-VCH-07: opens the phone gallery so the user can attach a receipt photo.
 *  Returns the picked image reference (empty string when cancelled), stored locally only. */
@Composable
internal expect fun rememberVoucherAttachmentPicker(onPicked: (String) -> Unit): () -> Unit
