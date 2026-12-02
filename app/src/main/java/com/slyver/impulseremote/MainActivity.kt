package com.slyver.impulseremote

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import coil.Coil
import coil.ImageLoader
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.slyver.impulseremote.ui.ImpulseRemoteScreen
import com.slyver.impulseremote.ui.theme.ImpulseRemoteTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ImpulseViewModel by viewModels()

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            viewModel.client.pairFromQrOrUrl(contents)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        // Share ImpulseClient's authenticated OkHttpClient with Coil for /art/<game>
        Coil.setImageLoader(
            ImageLoader.Builder(this)
                .okHttpClient(viewModel.client.httpClient)
                .crossfade(true)
                .build()
        )

        setContent {
            val state by viewModel.uiState.collectAsState()

            LaunchedEffect(state.keepScreenAwake) {
                if (state.keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            ImpulseRemoteTheme(accentHex = state.hello?.accent) {
                ImpulseRemoteScreen(
                    state = state,
                    client = viewModel.client,
                    onScanQr = { launchQrScanner() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    private fun launchQrScanner() {
        val opts = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Scan the QR code in Impulse (Phone icon in title bar)")
            setBeepEnabled(false)
            setOrientationLocked(false)
        }
        qrLauncher.launch(opts)
    }
}
