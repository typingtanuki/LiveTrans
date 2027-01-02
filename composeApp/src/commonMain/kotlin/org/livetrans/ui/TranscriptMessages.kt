package org.livetrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.livetrans.core.RECENT_AUDIO_RETENTION_MILLIS
import org.livetrans.core.TranscriptSegment
import org.livetrans.core.exportConversationText
import org.livetrans.core.speakerColorIndex
import org.livetrans.core.translationLanguageName

private const val MILLIS_PER_SECOND = 1_000L
private const val CORRECTION_RING_SIZE_DP = 40
private const val CORRECTION_RING_STROKE_DP = 2
private const val CORRECTION_SPINNER_SIZE_DP = 20
private const val CORRECTION_SPINNER_STROKE_DP = 2
private const val SPEAKER_DOT_SIZE_DP = 8
private const val SPEAKER_COLOR_BLUE = 0xFF1565C0
private const val SPEAKER_COLOR_TEAL = 0xFF00897B
private const val SPEAKER_COLOR_RED = 0xFFC62828
private const val SPEAKER_COLOR_PURPLE = 0xFF6A1B9A
private const val SPEAKER_COLOR_ORANGE = 0xFFEF6C00
private const val SPEAKER_COLOR_GREEN = 0xFF2E7D32
private const val SPEAKER_COLOR_PINK = 0xFFAD1457
private const val SPEAKER_COLOR_CYAN = 0xFF00838F

private val SPEAKER_COLORS = listOf(
    Color(SPEAKER_COLOR_BLUE),
    Color(SPEAKER_COLOR_TEAL),
    Color(SPEAKER_COLOR_RED),
    Color(SPEAKER_COLOR_PURPLE),
    Color(SPEAKER_COLOR_ORANGE),
    Color(SPEAKER_COLOR_GREEN),
    Color(SPEAKER_COLOR_PINK),
    Color(SPEAKER_COLOR_CYAN),
)

private data class TranscriptLanguageStatus(
    val retainedMillis: Long?,
    val isCorrecting: Boolean,
    val isTranslationPending: Boolean,
)

@Composable
internal fun ColumnScope.TranscriptList(state: LiveTransState, actions: LiveTransActions) {
    Text("Transcript", style = MaterialTheme.typography.titleMedium)
    if (state.transcripts.isEmpty()) {
        Text("No transcript segments yet.")
        return
    }
    val conversationText = remember(state.transcripts) { exportConversationText(state.transcripts) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = { actions.copyText(conversationText) }) { Text("Copy conversation") }
        OutlinedButton(onClick = { actions.shareText(conversationText) }) { Text("Share conversation") }
    }
    val languageChoices = remember(state.models) { correctionLanguageOptions(state.models) }
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        reverseLayout = true,
    ) {
        itemsIndexed(
            state.transcripts,
            key = { _, segment -> segment.id },
        ) { index, segment ->
            TranscriptMessage(
                segment = segment,
                status = TranscriptLanguageStatus(
                    retainedMillis = state.recentAudioRemainingMillis[segment.id],
                    isCorrecting = segment.id in state.correctingSegmentIds,
                    isTranslationPending = segment.id in state.pendingTranslationSegmentIds,
                ),
                showSeparator = index < state.transcripts.lastIndex,
                languageChoices = languageChoices,
                actions = actions,
            )
        }
    }
}

@Composable
private fun TranscriptMessage(
    segment: TranscriptSegment,
    status: TranscriptLanguageStatus,
    showSeparator: Boolean,
    languageChoices: List<ModelLanguageEntry>,
    actions: LiveTransActions,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showSeparator) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                segment.speakerId?.let { speakerId ->
                    val paletteIndex = speakerColorIndex(speakerId, SPEAKER_COLORS.size)
                    val speakerNumber = speakerId.substringAfterLast('-').toIntOrNull()
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(SPEAKER_DOT_SIZE_DP.dp)
                                .background(SPEAKER_COLORS[paletteIndex], CircleShape),
                        )
                        Text(
                            speakerNumber?.let { "Speaker $it" } ?: "Speaker",
                            style = MaterialTheme.typography.labelSmall,
                            color = SPEAKER_COLORS[paletteIndex],
                        )
                    }
                }
                Text(segment.text)
                val translation = segment.translationText?.takeIf(String::isNotBlank)
                if (translation != null) {
                    val targetLanguage =
                        translationLanguageName(segment.translationLanguageTag ?: "Translation")
                    Text(
                        "$targetLanguage: $translation",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                } else if (status.isTranslationPending) {
                    Text("Translating…", style = MaterialTheme.typography.bodySmall)
                }
            }
            TranscriptLanguageControl(
                segment = segment,
                status = status,
                languageChoices = languageChoices,
                actions = actions,
            )
        }
    }
}

@Composable
private fun TranscriptLanguageControl(
    segment: TranscriptSegment,
    status: TranscriptLanguageStatus,
    languageChoices: List<ModelLanguageEntry>,
    actions: LiveTransActions,
) {
    var menuExpanded by remember(segment.id) { mutableStateOf(false) }
    val remainingMillis = status.retainedMillis
    val otherLanguages = languageChoices.filter { it.languageTag != segment.languageTag }
    val canCorrect = remainingMillis != null && otherLanguages.isNotEmpty() && !status.isCorrecting
    Box {
        TranscriptLanguageButton(
            segment = segment,
            status = status,
            languageName = translationLanguageName(segment.languageTag),
            canCorrect = canCorrect,
            onClick = { menuExpanded = true },
        )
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

@Composable
private fun TranscriptLanguageButton(
    segment: TranscriptSegment,
    status: TranscriptLanguageStatus,
    languageName: String,
    canCorrect: Boolean,
    onClick: () -> Unit,
) {
    val remainingMillis = status.retainedMillis
    val remainingSeconds = remainingMillis?.let {
        (it + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    }
    val accessibilityText = if (remainingSeconds != null) {
        "$languageName. Audio retained for $remainingSeconds seconds. Tap to change language."
    } else {
        languageName
    }

    Row(
        modifier = Modifier
            .semantics { contentDescription = accessibilityText }
            .clickable(enabled = canCorrect, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (remainingMillis != null) {
            LanguageRetentionIndicator(segment.languageTag, remainingMillis, status.isCorrecting)
        } else {
            Text(
                segment.languageTag.substringBefore('-').uppercase(),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun LanguageRetentionIndicator(
    languageTag: String,
    remainingMillis: Long,
    isCorrecting: Boolean,
) {
    Box(
        modifier = Modifier.size(CORRECTION_RING_SIZE_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = {
                (remainingMillis.toFloat() / RECENT_AUDIO_RETENTION_MILLIS).coerceIn(0f, 1f)
            },
            modifier = Modifier.fillMaxSize(),
            strokeWidth = CORRECTION_RING_STROKE_DP.dp,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        if (isCorrecting) {
            CircularProgressIndicator(
                modifier = Modifier.size(CORRECTION_SPINNER_SIZE_DP.dp),
                strokeWidth = CORRECTION_SPINNER_STROKE_DP.dp,
            )
        } else {
            Text(
                languageTag.substringBefore('-').uppercase(),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
