package org.livetrans.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import org.livetrans.core.TranscriptSegment
import org.livetrans.core.exportText
import org.livetrans.core.translationLanguageName

private const val BLUE_700 = 0xFF1565C0
private const val BLUE_900 = 0xFF0D47A1
private const val BLUE_200 = 0xFF90CAF9
private const val LIGHT_SURFACE = 0xFFF6FAFF
private const val DARK_SURFACE = 0xFF101C2B
private const val DARK_PRIMARY = 0xFF90CAF9
private const val DARK_SECONDARY = 0xFF64B5F6
private const val DARK_TERTIARY = 0xFF42A5F5
private const val MILLIS_PER_SECOND = 1_000L
private const val CORRECTION_SPINNER_SIZE_DP = 20
private const val CORRECTION_SPINNER_STROKE_DP = 2

private val LightBlueScheme = lightColorScheme(
    primary = Color(BLUE_700),
    onPrimary = Color.White,
    secondary = Color(BLUE_900),
    tertiary = Color(BLUE_200),
    surface = Color(LIGHT_SURFACE),
    background = Color(LIGHT_SURFACE),
)

private val DarkBlueScheme = darkColorScheme(
    primary = Color(DARK_PRIMARY),
    secondary = Color(DARK_SECONDARY),
    tertiary = Color(DARK_TERTIARY),
    surface = Color(DARK_SURFACE),
    background = Color(DARK_SURFACE),
)

data class ModelOption(
    val id: String,
    val name: String,
    val languages: List<String>,
    val languageTags: List<String>,
    val installed: Boolean,
    val isDownloading: Boolean = false,
    val hasPartialDownload: Boolean = false,
)

data class LiveTransState(
    val models: List<ModelOption>,
    val transcripts: List<TranscriptSegment>,
    val isRecording: Boolean,
    val status: String,
    val showSettings: Boolean = false,
    val languageFilter: String = "",
    val activeLanguageTag: String? = null,
    val languageSwitchRemainingMillis: Long? = null,
    val recentAudioRemainingMillis: Map<String, Long> = emptyMap(),
    val correctingSegmentIds: Set<String> = emptySet(),
    val targetLanguageTag: String? = null,
    val translationModelInstalled: Boolean = false,
    val translationModelDownloading: Boolean = false,
    val translationModelDownloadProgress: Float? = null,
    val pendingTranslationSegmentIds: Set<String> = emptySet(),
)

sealed interface LiveTransCommand {
    data object OpenSettings : LiveTransCommand
    data object CloseSettings : LiveTransCommand
    data object ForceRedetection : LiveTransCommand
    data object ClearHistory : LiveTransCommand
    data class FilterLanguages(val query: String) : LiveTransCommand
    data class CorrectTranscript(val segmentId: String, val languageTag: String) : LiveTransCommand
    data class SetTranslationTarget(val languageTag: String?) : LiveTransCommand
    data object DownloadTranslationModel : LiveTransCommand
}

data class LiveTransActions(
    val toggleRecording: () -> Unit,
    val installModel: (String) -> Unit,
    val removeModel: (String) -> Unit,
    val copyText: (String) -> Unit,
    val shareText: (String) -> Unit,
    val clearTranscripts: () -> Unit,
    val dispatch: (LiveTransCommand) -> Unit,
)

private data class TranscriptCardStatus(
    val retainedMillis: Long?,
    val isCorrecting: Boolean,
    val isTranslationPending: Boolean,
)

@Composable
fun LiveTransApp(state: LiveTransState, actions: LiveTransActions) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkBlueScheme else LightBlueScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (state.showSettings) {
                SettingsScreen(state, actions)
            } else {
                MainScreen(state, actions)
            }
        }
    }
}

@Composable
private fun MainScreen(state: LiveTransState, actions: LiveTransActions) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppHeader(actions)
        RecordingControls(state, actions)
        if (state.isRecording) LanguageSessionPanel(state, actions)
        Text(state.status, style = MaterialTheme.typography.bodyMedium)
        if (state.models.none(ModelOption::installed)) NoModelsNotice(actions)
        TranscriptList(state, actions)
    }
}

@Composable
private fun AppHeader(actions: LiveTransActions) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("LiveTrans", style = MaterialTheme.typography.headlineMedium)
            Text("Offline multilingual conversation transcripts")
        }
        IconButton(
            onClick = { actions.dispatch(LiveTransCommand.OpenSettings) },
            modifier = Modifier.semantics { contentDescription = "Settings" },
        ) {
            Text("⚙", style = MaterialTheme.typography.titleLarge)
        }
    }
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
private fun LanguageSessionPanel(state: LiveTransState, actions: LiveTransActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val remaining = state.languageSwitchRemainingMillis
            if (state.activeLanguageTag == null || remaining == null) {
                Text("Waiting for speech to detect a language.")
            } else {
                val seconds = remaining / MILLIS_PER_SECOND +
                    if (remaining % MILLIS_PER_SECOND == 0L) 0 else 1
                Text("Transcribing ${state.activeLanguageTag}")
                Text("Language redetection in ${seconds}s of silence")
            }
            OutlinedButton(
                onClick = { actions.dispatch(LiveTransCommand.ForceRedetection) },
                enabled = state.activeLanguageTag != null,
            ) {
                Text("Force redetection")
            }
        }
    }
}

@Composable
private fun NoModelsNotice(actions: LiveTransActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No language models are installed.")
            Button(onClick = { actions.dispatch(LiveTransCommand.OpenSettings) }) {
                Text("Open settings to download")
            }
        }
    }
}

@Composable
private fun ColumnScope.TranscriptList(state: LiveTransState, actions: LiveTransActions) {
    Text("Transcript", style = MaterialTheme.typography.titleMedium)
    if (state.transcripts.isEmpty()) {
        Text("No transcript segments yet.")
        return
    }
    val languageChoices = remember(state.models) { correctionLanguageOptions(state.models) }
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(state.transcripts, key = TranscriptSegment::id) { segment ->
            TranscriptCard(
                segment = segment,
                status = TranscriptCardStatus(
                    retainedMillis = state.recentAudioRemainingMillis[segment.id],
                    isCorrecting = segment.id in state.correctingSegmentIds,
                    isTranslationPending = segment.id in state.pendingTranslationSegmentIds,
                ),
                languageChoices = languageChoices,
                actions = actions,
            )
        }
    }
}

@Composable
private fun TranscriptCard(
    segment: TranscriptSegment,
    status: TranscriptCardStatus,
    languageChoices: List<ModelLanguageEntry>,
    actions: LiveTransActions,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(segment.languageTag, style = MaterialTheme.typography.labelMedium)
            Text(segment.text)
            val translation = segment.translationText?.takeIf(String::isNotBlank)
            if (translation != null) {
                Text(
                    "${translationLanguageName(segment.translationLanguageTag ?: "Translation")}: $translation",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else if (status.isTranslationPending) {
                Text("Translating…", style = MaterialTheme.typography.bodySmall)
            }
            if (status.retainedMillis != null) {
                TranscriptCorrectionControls(
                    segment = segment,
                    remainingMillis = status.retainedMillis,
                    isCorrecting = status.isCorrecting,
                    languageChoices = languageChoices,
                    actions = actions,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.copyText(segment.exportText()) }) { Text("Copy") }
                OutlinedButton(onClick = { actions.shareText(segment.exportText()) }) { Text("Share") }
            }
        }
    }
}

@Composable
private fun TranscriptCorrectionControls(
    segment: TranscriptSegment,
    remainingMillis: Long,
    isCorrecting: Boolean,
    languageChoices: List<ModelLanguageEntry>,
    actions: LiveTransActions,
) {
    var menuExpanded by remember(segment.id) { mutableStateOf(false) }
    val remainingSeconds = remainingMillis / MILLIS_PER_SECOND +
        if (remainingMillis % MILLIS_PER_SECOND == 0L) 0 else 1
    val otherLanguages = languageChoices.filter { it.languageTag != segment.languageTag }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Audio retained for ${remainingSeconds}s", style = MaterialTheme.typography.bodySmall)
        if (otherLanguages.isNotEmpty()) {
            Box {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    enabled = !isCorrecting,
                ) {
                    if (isCorrecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(CORRECTION_SPINNER_SIZE_DP.dp),
                            strokeWidth = CORRECTION_SPINNER_STROKE_DP.dp,
                        )
                    } else {
                        Text("Change language")
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    otherLanguages.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(choice.language) },
                            onClick = {
                                menuExpanded = false
                                actions.dispatch(LiveTransCommand.CorrectTranscript(segment.id, choice.languageTag))
                            },
                        )
                    }
                }
            }
        }
    }
}
