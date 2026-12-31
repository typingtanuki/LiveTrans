package org.livetrans.ui

fun settingsLanguageEntries(
    models: List<ModelOption>,
    showAllModels: Boolean,
): List<ModelLanguageEntry> =
    modelLanguageEntries(if (showAllModels) models else models.filter(ModelOption::installed))

fun downloadActionLabel(hasPartialDownload: Boolean): String =
    if (hasPartialDownload) "Resume" else "Download"
