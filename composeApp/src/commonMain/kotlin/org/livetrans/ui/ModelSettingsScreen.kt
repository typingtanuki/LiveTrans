package org.livetrans.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val SPINNER_SIZE_DP = 20
private const val SPINNER_STROKE_DP = 2

data class ModelLanguageEntry(
    val id: String,
    val modelId: String,
    val language: String,
    val languageTag: String,
    val searchName: String,
    val installed: Boolean,
    val isDownloading: Boolean,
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
        Text("Language models", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.languageFilter,
            onValueChange = { actions.dispatch(LiveTransCommand.FilterLanguages(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Filter languages") },
            singleLine = true,
        )
        val visibleLanguages = filterLanguageEntries(
            modelLanguageEntries(state.models),
            state.languageFilter,
        )
        if (visibleLanguages.isEmpty()) {
            Text("No languages match this filter.")
        } else {
            ModelList(visibleLanguages, actions)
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
            Text(if (entry.installed) "Available offline" else "Download for offline use")
        }
        if (entry.installed) {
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
                    Text("Download")
                }
            }
        }
    }
}
