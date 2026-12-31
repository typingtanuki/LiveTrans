package org.livetrans.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.livetrans.core.TranscriptSegment

private const val MODEL_LIST_WEIGHT = 0.8f

data class ModelOption(val id: String, val name: String, val installed: Boolean)

data class LiveTransState(
    val models: List<ModelOption>,
    val transcripts: List<TranscriptSegment>,
    val isRecording: Boolean,
    val status: String,
)

data class LiveTransActions(
    val toggleRecording: () -> Unit,
    val installModel: (String) -> Unit,
    val removeModel: (String) -> Unit,
    val copyText: (String) -> Unit,
    val shareText: (String) -> Unit,
    val clearTranscripts: () -> Unit,
)

@Composable
fun LiveTransApp(state: LiveTransState, actions: LiveTransActions) {
    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppHeader()
            RecordingControls(state, actions)
            Text(state.status, style = MaterialTheme.typography.bodyMedium)
            ModelList(state.models, actions)
            TranscriptList(state.transcripts, actions)
        }
    }
}

@Composable
private fun AppHeader() {
    Text("LiveTrans", style = MaterialTheme.typography.headlineMedium)
    Text("Offline multilingual conversation transcripts")
}

@Composable
private fun RecordingControls(state: LiveTransState, actions: LiveTransActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = actions.toggleRecording, enabled = state.models.any(ModelOption::installed)) {
            Text(if (state.isRecording) "Stop recording" else "Start recording")
        }
        OutlinedButton(onClick = actions.clearTranscripts, enabled = state.transcripts.isNotEmpty()) {
            Text("Clear history")
        }
    }
}

@Composable
private fun ColumnScope.ModelList(models: List<ModelOption>, actions: LiveTransActions) {
    Text("Language models", style = MaterialTheme.typography.titleMedium)
    LazyColumn(
        modifier = Modifier.weight(MODEL_LIST_WEIGHT).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(models, key = ModelOption::id) { model -> ModelRow(model, actions) }
    }
}

@Composable
private fun ModelRow(model: ModelOption, actions: LiveTransActions) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(model.name, style = MaterialTheme.typography.bodyMedium)
            Text(if (model.installed) "Available offline" else "Download for offline use")
        }
        if (model.installed) {
            OutlinedButton(onClick = { actions.removeModel(model.id) }) { Text("Remove") }
        } else {
            Button(onClick = { actions.installModel(model.id) }) { Text("Download") }
        }
    }
}

@Composable
private fun ColumnScope.TranscriptList(segments: List<TranscriptSegment>, actions: LiveTransActions) {
    Text("Transcript", style = MaterialTheme.typography.titleMedium)
    if (segments.isEmpty()) {
        Text("No transcript segments yet.")
        return
    }
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(segments, key = TranscriptSegment::id) { segment -> TranscriptCard(segment, actions) }
    }
}

@Composable
private fun TranscriptCard(segment: TranscriptSegment, actions: LiveTransActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(segment.languageTag, style = MaterialTheme.typography.labelMedium)
            Text(segment.text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.copyText(segment.text) }) { Text("Copy") }
                OutlinedButton(onClick = { actions.shareText(segment.text) }) { Text("Share") }
            }
        }
    }
}
