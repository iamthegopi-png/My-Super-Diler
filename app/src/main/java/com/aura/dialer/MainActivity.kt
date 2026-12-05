package com.aura.dialer

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.aura.dialer.data.AuraPreferences
import com.aura.dialer.ui.AuraDialerApp
import com.aura.dialer.ui.theme.AuraStudioTheme

class MainActivity : ComponentActivity() {
    private val initialDialNumber = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AuraPreferences.init(applicationContext)
        extractTelIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            val settings by AuraPreferences.settings.collectAsState()
            AuraStudioTheme(glassTint = settings.glassTint) {
                AuraDialerApp(
                    externalDialNumber = initialDialNumber.value,
                    onConsumeExternalDial = { initialDialNumber.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractTelIntent(intent)
    }

    private fun extractTelIntent(intent: Intent?) {
        val data = intent?.data
        if (data?.scheme == "tel") {
            initialDialNumber.value = data.schemeSpecificPart
        }
    }
}
