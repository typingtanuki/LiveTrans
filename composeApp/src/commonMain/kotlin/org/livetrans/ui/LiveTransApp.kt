package org.livetrans.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun LiveTransApp() {
    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("LiveTrans", style = MaterialTheme.typography.headlineMedium)
            Text("Offline multilingual conversation transcription")
            Text(
                "The Android audio and tinyasr/tinylid native runtime is not integrated yet. " +
                    "No recording is started and no audio leaves this device.",
            )
        }
    }
}
