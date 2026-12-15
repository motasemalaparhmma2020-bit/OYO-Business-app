package com.oyoplast.myoyobusinessapp.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun connectLauncher(): (() -> Unit)? {
    val context = LocalContext.current
    val info = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
    val url = info.metaData?.getString("oyo.connect.origin") ?: return null
    if (!Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(url)) return null
    return { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url + "/connect/"))) }
}
