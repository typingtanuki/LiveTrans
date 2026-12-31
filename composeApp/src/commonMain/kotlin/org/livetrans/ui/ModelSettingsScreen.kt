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

fun filterModelsByLanguage(models: List<ModelOption>, query: String): List<ModelOption> {
    if (query.isBlank()) return models
    return models.filter { model ->
        model.languages.any { language -> language.contains(query, ignoreCase = true) }
    }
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
        val visibleModels = filterModelsByLanguage(state.models, state.languageFilter)
        if (visibleModels.isEmpty()) {
            Text("No languages match this filter.")
        } else {
            ModelList(visibleModels, actions)
        }
    }
}

@Composable
private fun ColumnScope.ModelList(models: List<ModelOption>, actions: LiveTransActions) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(models, key = ModelOption::id) { model -> ModelRow(model, actions) }
    }
}

@Composable
private fun ModelRow(model: ModelOption, actions: LiveTransActions) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(model.languages.joinToString("\n"), style = MaterialTheme.typography.bodyMedium)
            Text(if (model.installed) "Available offline" else "Download for offline use")
        }
        if (model.installed) {
            OutlinedButton(onClick = { actions.removeModel(model.id) }) { Text("Remove") }
        } else {
            Button(
                onClick = { actions.installModel(model.id) },
                enabled = !model.isDownloading,
            ) {
                if (model.isDownloading) {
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
