package com.aircontrol.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.aircontrol.app.ui.AirControlApp
import com.aircontrol.app.ui.AirControlViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: AirControlViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#070A11")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0E1420"))
        )
        super.onCreate(savedInstanceState)

        handleIncomingAudioIntent(intent)

        setContent {
            AirControlApp(viewModel = viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingAudioIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDeviceInfo()
    }

    private fun handleIncomingAudioIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            viewModel.addAudioUris(listOf(uri), autoPlayFirstNew = true)
            intent.data = null
        }
    }
}
