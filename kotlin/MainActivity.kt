package com.scott.aeroshi

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.scott.aeroshi.ui.AeroshiShell
import com.scott.aeroshi.ui.AeroshiTheme
import java.io.File

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Penangkap crash sementara -> simpan stack trace ke aeroshi_crash.txt
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val logFile = File(getExternalFilesDir(null), "aeroshi_crash.txt")
                logFile.writeText(android.util.Log.getStackTraceString(throwable))
            } catch (_: Throwable) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Cegah scrim abu-abu otomatis pada navigation bar di Android 10+
        window.isNavigationBarContrastEnforced = false

        setContent {
            AeroshiTheme {
                AeroshiShell()
            }
        }
    }
}
