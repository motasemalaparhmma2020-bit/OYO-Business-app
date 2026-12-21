package com.oyoplast.myoyobusinessapp

import android.os.Bundle
import com.oyoplast.myoyobusinessapp.data.SqliteBusinessStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.oyoplast.myoyobusinessapp.ui.LocalGoogleDriveBackup
import androidx.compose.ui.tooling.preview.Preview

class MainActivity : ComponentActivity() {
    private val googleDrive by lazy { AndroidGoogleDriveBackup(this) }
    private val businessStore by lazy { SqliteBusinessStore(applicationContext) }
    private val personalStore by lazy { SqliteBusinessStore(applicationContext, personal = true) }
    private val stores = mutableMapOf<String, SqliteBusinessStore>()
    private val books = com.oyoplast.myoyobusinessapp.data.DeviceBooks { key ->
        stores.getOrPut(key) { SqliteBusinessStore(applicationContext, privateKey = key) }
    }

    override fun onDestroy() {
        super.onDestroy()
        stores.values.forEach { it.close() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            CompositionLocalProvider(LocalGoogleDriveBackup provides googleDrive) {
                App(businessStore, personalStore, books = books)
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
