package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable

/** The document is a copy of recorded accounting data, never proof of an external payment. */
@Composable internal expect fun platformDocumentAction(): ((String,String,String)->Unit)?
@Composable internal expect fun platformProofPicker(): (((String)->Unit)->Unit)?
@Composable internal expect fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)?
