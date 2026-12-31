package org.livetrans.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ModelSettingsFilterTest {
    @Test
    fun filterMatchesAnySupportedLanguageCaseInsensitively() {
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
        val models = listOf(englishPackage, frenchPackage)

        assertEquals(listOf(englishPackage), filterModelsByLanguage(models, "sPaNiSh"))
        assertEquals(models, filterModelsByLanguage(models, " "))
        assertEquals(emptyList(), filterModelsByLanguage(models, "Arabic"))
    }
}
