package org.livetrans.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import org.livetrans.core.TRANSLATION_TARGET_LANGUAGES
import org.livetrans.core.translationLanguageName

private const val SPINNER_SIZE_DP = 20
private const val SPINNER_STROKE_DP = 2
private const val PROGRESS_PERCENT_MULTIPLIER = 100

data class ModelLanguageEntry(
    val id: String,
    val modelId: String,
    val language: String,
    val languageTag: String,
    val searchName: String,
    val installed: Boolean,
    val isDownloading: Boolean,
    val hasPartialDownload: Boolean,
)

fun modelLanguageEntries(models: List<ModelOption>): List<ModelLanguageEntry> =
    models.flatMap { model ->
        require(model.languages.size == model.languageTags.size)
        model.languages.mapIndexed { index, language ->
            ModelLanguageEntry(
                id = "${model.id}:$index",
                modelId = model.id,
                language = language,
                languageTag = model.languageTags[index],
                searchName = language.substringBefore(" (also "),
                installed = model.installed,
                isDownloading = model.isDownloading,
                hasPartialDownload = model.hasPartialDownload,
            )
        }
    }.sortedWith(compareBy<ModelLanguageEntry> { it.language.lowercase() }.thenBy { it.modelId })

fun correctionLanguageOptions(models: List<ModelOption>): List<ModelLanguageEntry> =
    modelLanguageEntries(models.filter(ModelOption::installed))
        .distinctBy(ModelLanguageEntry::languageTag)

fun filterLanguageEntries(
    entries: List<ModelLanguageEntry>,
    query: String,
): List<ModelLanguageEntry> {
    if (query.isBlank()) return entries
    return entries.filter { entry -> entry.searchName.contains(query, ignoreCase = true) }
}

@Composable
fun SettingsScreen(state: LiveTransState, actions: LiveTransActions) {
    var showAllModels by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = { actions.dispatch(LiveTransCommand.CloseSettings) }) {
                Text("Done")
            }
        }
        SpeakerIdentificationSettings(state, actions)
        TranslationSettings(state, actions)
        Text("Language models", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.languageFilter,
            onValueChange = { actions.dispatch(LiveTransCommand.FilterLanguages(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Filter languages") },
            singleLine = true,
        )
        val availableLanguages = settingsLanguageEntries(state.models, showAllModels)
        val visibleLanguages = filterLanguageEntries(availableLanguages, state.languageFilter)
        OutlinedButton(onClick = { showAllModels = !showAllModels }) {
            Text(
                when {
                    showAllModels -> "Show installed only"
                    state.models.any(ModelOption::hasPartialDownload) -> "Resume or add language models"
                    else -> "Add more language models"
                },
            )
        }
        if (visibleLanguages.isEmpty()) {
            Text(
                if (showAllModels || state.languageFilter.isNotBlank()) {
                    "No languages match this filter."
                } else {
                    "No models installed yet. Add a language model to begin."
                },
            )
        } else {
            ModelList(visibleLanguages, actions)
        }
    }
}

@Composable
private fun TranslationSettings(state: LiveTransState, actions: LiveTransActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Live translation", style = MaterialTheme.typography.titleMedium)
        TargetLanguagePicker(state, actions)
        TranslationModelControls(state, actions)
    }
}

@Composable
private fun TargetLanguagePicker(state: LiveTransState, actions: LiveTransActions) {
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menuExpanded = true }) {
            Text("Target language: ${state.targetLanguageTag?.let(::translationLanguageName) ?: "Off"}")
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            DropdownMenuItem(
                text = { Text("Off") },
                onClick = {
                    menuExpanded = false
                    actions.dispatch(LiveTransCommand.SetTranslationTarget(null))
                },
            )
            TRANSLATION_TARGET_LANGUAGES.forEach { language ->
                DropdownMenuItem(
                    text = { Text(language.name) },
                    onClick = {
                        menuExpanded = false
                        actions.dispatch(LiveTransCommand.SetTranslationTarget(language.tag))
                    },
                )
            }
        }
    }
}

@Composable
private fun TranslationModelControls(state: LiveTransState, actions: LiveTransActions) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Hy-MT2 1.8B runs on-device. Download is about 1.83 GB; translation can use several GB of device memory.",
        )
        Text(
            "Unsupported source languages and matching source/target languages remain untranslated.",
        )
        Text(
            "Tencent Hy-MT2 LiteRT-LM conversion, Apache-2.0. Transcript text stays on-device.",
            style = MaterialTheme.typography.bodySmall,
        )
        val uriHandler = LocalUriHandler.current
        Text(
            "Hy-MT2 model card and Apache-2.0 license",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.clickable {
                uriHandler.openUri("https://huggingface.co/litert-community/Hy-MT2-1.8B")
            },
        )
        TranslationModelStatus(state, actions)
    }
}

@Composable
private fun TranslationModelStatus(state: LiveTransState, actions: LiveTransActions) {
    if (state.targetLanguageTag == null) return
    when {
        state.translationModelInstalled -> Text("Translation model ready for offline use.")
        state.translationModelDownloading -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(SPINNER_SIZE_DP.dp),
                    strokeWidth = SPINNER_STROKE_DP.dp,
                )
                Text(
                    state.translationModelDownloadProgress?.let {
                        "Downloading ${(it * PROGRESS_PERCENT_MULTIPLIER).toInt()}%"
                    } ?: "Downloading Hy-MT2 1.8B…",
                )
            }
        }
        else -> {
            Button(onClick = { actions.dispatch(LiveTransCommand.DownloadTranslationModel) }) {
                val progress = state.translationModelDownloadProgress
                Text(
                    "${downloadActionLabel(progress != null)} Hy-MT2 1.8B (~1.83 GB)" +
                        (progress?.let { " (${(it * PROGRESS_PERCENT_MULTIPLIER).toInt()}%)" } ?: ""),
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ModelList(entries: List<ModelLanguageEntry>, actions: LiveTransActions) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(entries, key = ModelLanguageEntry::id) { entry -> ModelRow(entry, actions) }
    }
}

@Composable
private fun ModelRow(entry: ModelLanguageEntry, actions: LiveTransActions) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(entry.language, style = MaterialTheme.typography.bodyMedium)
            Text(
                when {
                    entry.installed && !entry.hasPartialDownload -> "Available offline"
                    entry.hasPartialDownload -> "Interrupted download can be resumed"
                    else -> "Download for offline use"
                },
            )
        }
        if (entry.installed && !entry.hasPartialDownload) {
            OutlinedButton(onClick = { actions.removeModel(entry.modelId) }) { Text("Remove") }
        } else {
            Button(
                onClick = { actions.installModel(entry.modelId) },
                enabled = !entry.isDownloading,
            ) {
                if (entry.isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(SPINNER_SIZE_DP.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = SPINNER_STROKE_DP.dp,
                    )
                } else {
                    Text(downloadActionLabel(entry.hasPartialDownload))
                }
            }
        }
    }
}
