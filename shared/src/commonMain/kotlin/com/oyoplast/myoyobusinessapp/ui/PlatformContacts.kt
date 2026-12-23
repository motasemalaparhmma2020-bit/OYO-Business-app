package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable

/**
 * Device phonebook picker: returns a launcher that yields (name, phone).
 * Null when the platform cannot offer one (e.g. browser without Contact Picker).
 */
@Composable
internal expect fun platformPhoneContactPicker(): (((String, String) -> Unit) -> Unit)?
