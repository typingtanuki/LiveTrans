package org.livetrans

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.livetrans.ui.LiveTransActions
import org.livetrans.ui.LiveTransApp
import org.livetrans.ui.LiveTransCommand

class MainActivity : ComponentActivity() {
    private lateinit var controller: AndroidAppController
    private val microphonePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) controller.startRecording()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = AndroidAppController(applicationContext)
        setContent {
            val state by controller.state.collectAsState()
            LiveTransApp(
                state = state,
                actions = LiveTransActions(
                    toggleRecording = {
                        if (state.isRecording || hasMicrophonePermission()) {
                            controller.toggleRecording()
                        } else {
                            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    installModel = controller::installModel,
                    removeModel = controller::removeModel,
                    copyText = ::copyTranscript,
                    shareText = ::shareTranscript,
                    clearTranscripts = { controller.dispatch(LiveTransCommand.ClearHistory) },
                    dispatch = controller::dispatch,
                ),
            )
        }
    }

    override fun onDestroy() {
        if (::controller.isInitialized) {
            controller.close()
        }
        super.onDestroy()
    }

    private fun hasMicrophonePermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun copyTranscript(text: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Transcript", text))
    }

    private fun shareTranscript(text: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(share, "Share transcript"))
    }
}
