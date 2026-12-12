package com.davoa.mysteam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.davoa.mysteam.ui.nav.AppRoot
import com.davoa.mysteam.ui.theme.MySteamTheme
import com.davoa.mysteam.ui.theme.paletteFor

class MainActivity : ComponentActivity() {
    /** Where an app-icon shortcut asked us to go (search / deals / wishlist). */
    private val shortcut = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        shortcut.value = intent.data?.host
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Graph.init(this)
        super.onCreate(savedInstanceState)
        com.davoa.mysteam.work.DealsWorker.schedule(this)
        shortcut.value = intent?.data?.host
        enableEdgeToEdge()
        setContent {
            val themeId by Graph.prefs.theme.collectAsState()
            val custom by Graph.prefs.custom.collectAsState()
            val dark = paletteFor(themeId, custom).isDark
            DisposableEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (dark) {
                    SystemBarStyle.dark(transparent)
                } else {
                    SystemBarStyle.light(transparent, transparent)
                }
                this@MainActivity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            MySteamTheme(themeId, custom) {
                AppRoot(shortcut.value) { shortcut.value = null }
            }
        }
    }
}
