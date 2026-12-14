package com.oyoplast.myoyobusinessapp

import android.os.Bundle
import com.oyoplast.myoyobusinessapp.data.SqliteBusinessStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

class MainActivity : ComponentActivity() {
    private val businessStore by lazy { SqliteBusinessStore(applicationContext) }
    private val personalStore by lazy { SqliteBusinessStore(applicationContext, personal = true) }
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            App(businessStore, personalStore)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
