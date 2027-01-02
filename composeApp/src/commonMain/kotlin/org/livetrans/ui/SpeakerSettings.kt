package org.livetrans.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val SPEAKER_SPINNER_SIZE_DP = 20
private const val SPEAKER_SPINNER_STROKE_DP = 2
private const val PROGRESS_PERCENT_MULTIPLIER = 100

@Composable
internal fun SpeakerIdentificationSettings(state: LiveTransState, actions: LiveTransActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Speaker identification", style = MaterialTheme.typography.titleMedium)
        Text(
            "Optional on-device voice matching. The model is about 28 MB; speaker IDs and voice " +
                "embeddings stay local, and embeddings are discarded when recording stops.",
            style = MaterialTheme.typography.bodySmall,
        )
        when {
            state.speakerModelInstalled -> {
                Text("Ready for new recordings.")
                OutlinedButton(onClick = { actions.dispatch(LiveTransCommand.RemoveSpeakerModel) }) {
                    Text("Remove speaker model")
                }
            }
            state.speakerModelDownloading -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(SPEAKER_SPINNER_SIZE_DP.dp),
                        strokeWidth = SPEAKER_SPINNER_STROKE_DP.dp,
                    )
                    Text(
                        state.speakerModelDownloadProgress?.let {
                            "Downloading ${(it * PROGRESS_PERCENT_MULTIPLIER).toInt()}%"
                        } ?: "Downloading speaker model…",
                    )
                }
            }
            else -> {
                Button(onClick = { actions.dispatch(LiveTransCommand.DownloadSpeakerModel) }) {
                    val progress = state.speakerModelDownloadProgress
                    Text(
                        "${downloadActionLabel(progress != null)} speaker model (~28 MB)" +
                            (progress?.let { " (${(it * PROGRESS_PERCENT_MULTIPLIER).toInt()}%)" } ?: ""),
                    )
                }
            }
        }
    }
}
