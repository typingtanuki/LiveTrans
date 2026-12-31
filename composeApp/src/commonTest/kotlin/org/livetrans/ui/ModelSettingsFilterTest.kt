package org.livetrans.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ModelSettingsFilterTest {
    @Test
    fun expandsAndSortsEntriesByLanguageWhileKeepingPackageTargets() {
        val englishPackage = ModelOption(
            id = "en-es",
            name = "English, Spanish",
            languages = listOf("English (also Spanish)", "Spanish (also English)"),
            languageTags = listOf("en", "es"),
            installed = false,
        )
        val frenchPackage = ModelOption(
            id = "fr-de",
            name = "French, German",
            languages = listOf("French (also German)", "German (also French)"),
            languageTags = listOf("fr", "de"),
            installed = true,
        )

        val entries = modelLanguageEntries(listOf(englishPackage, frenchPackage))

        assertEquals(
            listOf(
                "English (also Spanish)",
                "French (also German)",
                "German (also French)",
                "Spanish (also English)",
            ),
            entries.map(ModelLanguageEntry::language),
        )
        assertEquals(listOf("en-es", "fr-de", "fr-de", "en-es"), entries.map(ModelLanguageEntry::modelId))
        assertEquals(listOf("en", "fr", "de", "es"), entries.map(ModelLanguageEntry::languageTag))
        assertEquals(listOf(false, true, true, false), entries.map(ModelLanguageEntry::installed))
    }

    @Test
    fun languageFilterMatchesSingleEntriesCaseInsensitively() {
        val entries = modelLanguageEntries(
            listOf(
                ModelOption(
                    id = "en-es",
                    name = "English, Spanish",
                    languages = listOf("English (also Spanish)", "Spanish (also English)"),
                    languageTags = listOf("en", "es"),
                    installed = false,
                ),
            ),
        )

        assertEquals(listOf("Spanish (also English)"), filterLanguageEntries(entries, "sPaNiSh").map { it.language })
        assertEquals(entries, filterLanguageEntries(entries, " "))
        assertEquals(emptyList(), filterLanguageEntries(entries, "Arabic"))
    }

    @Test
    fun correctionOptionsIncludeOnlyInstalledLanguageTags() {
        val options = correctionLanguageOptions(
            listOf(
                ModelOption(
                    id = "en-es",
                    name = "English, Spanish",
                    languages = listOf("English (also Spanish)", "Spanish (also English)"),
                    languageTags = listOf("en", "es"),
                    installed = true,
                ),
                ModelOption(
                    id = "en-fa",
                    name = "English, Persian",
                    languages = listOf("English (also Persian)", "Persian (also English)"),
                    languageTags = listOf("en", "fa"),
                    installed = false,
                ),
            ),
        )

        assertEquals(listOf("en", "es"), options.map(ModelLanguageEntry::languageTag))
    }

    @Test
    fun settingsShowsInstalledLanguagesUntilExpanded() {
        val models = listOf(
            ModelOption(
                id = "en-es",
                name = "English, Spanish",
                languages = listOf("English (also Spanish)", "Spanish (also English)"),
                languageTags = listOf("en", "es"),
                installed = false,
            ),
            ModelOption(
                id = "fr-de",
                name = "French, German",
                languages = listOf("French (also German)", "German (also French)"),
                languageTags = listOf("fr", "de"),
                installed = true,
            ),
        )

        assertEquals(
            listOf("fr", "de"),
            settingsLanguageEntries(models, showAllModels = false).map(ModelLanguageEntry::languageTag),
        )
        assertEquals(
            listOf("en", "fr", "de", "es"),
            settingsLanguageEntries(models, showAllModels = true).map(ModelLanguageEntry::languageTag),
        )
    }

    @Test
    fun interruptedModelDownloadsOfferResumeAction() {
        assertEquals("Download", downloadActionLabel(hasPartialDownload = false))
        assertEquals("Resume", downloadActionLabel(hasPartialDownload = true))

        val interruptedModel = ModelOption(
            id = "en",
            name = "English",
            languages = listOf("English"),
            languageTags = listOf("en"),
            installed = false,
            hasPartialDownload = true,
        )
        assertEquals(true, modelLanguageEntries(listOf(interruptedModel)).single().hasPartialDownload)
    }
}
