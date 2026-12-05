package com.epochiya.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        setContent {
            val p = Store.palette
            LaunchedEffect(p) {
                val c = p.rail.toArgb()
                val bar = if (p.light) SystemBarStyle.light(c, c) else SystemBarStyle.dark(c)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            ReaderTheme { androidx.compose.runtime.key(Store.profileId) { App() } }
        }
    }
}
