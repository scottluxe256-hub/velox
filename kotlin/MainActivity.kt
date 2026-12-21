package com.scott.aeroshi

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.scott.aeroshi.ui.AeroshiShell
import com.scott.aeroshi.ui.AeroshiTheme

class MainActivity : ComponentActivity() {

    private var nativeInitError: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Cegah scrim abu-abu otomatis pada navigation bar di Android 10+
        window.isNavigationBarContrastEnforced = false

        try {
            RustBridge.init()
        } catch (t: Throwable) {
            nativeInitError = t.message ?: t::class.java.simpleName
        }

        setContent {
            AeroshiTheme {
                AeroshiShell()
            }
        }
    }
}
