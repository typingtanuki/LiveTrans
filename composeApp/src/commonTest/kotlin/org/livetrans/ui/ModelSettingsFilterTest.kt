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
            installed = false,
        )
        val frenchPackage = ModelOption(
            id = "fr-de",
            name = "French, German",
            languages = listOf("French (also German)", "German (also French)"),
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
                    installed = false,
                ),
            ),
        )

        assertEquals(listOf("Spanish (also English)"), filterLanguageEntries(entries, "sPaNiSh").map { it.language })
        assertEquals(entries, filterLanguageEntries(entries, " "))
        assertEquals(emptyList(), filterLanguageEntries(entries, "Arabic"))
    }
}
