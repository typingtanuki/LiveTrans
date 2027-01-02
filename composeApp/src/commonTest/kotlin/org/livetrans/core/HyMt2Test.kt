package org.livetrans.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HyMt2Test {
    @Test
    fun translatesOnlySupportedLanguagePairsThatDiffer() {
        assertTrue(shouldTranslate("fr", "en"))
        assertTrue(shouldTranslate("zh-Hant", "en"))
        assertFalse(shouldTranslate("en", "en"))
        assertFalse(shouldTranslate("ku-Kurmanji", "en"))
        assertFalse(shouldTranslate("fr", "ku"))
    }

    @Test
    fun targetLanguagesAreUniqueAlphabeticalAndModelSupported() {
        val tags = TRANSLATION_TARGET_LANGUAGES.map(TranslationLanguage::tag)
        assertEquals(tags.size, tags.distinct().size)
        assertEquals(
            TRANSLATION_TARGET_LANGUAGES.map { it.name.lowercase() }.sorted(),
            TRANSLATION_TARGET_LANGUAGES.map { it.name.lowercase() },
        )
        assertTrue("en" in tags)
        assertTrue("fr" in tags)
    }

    @Test
    fun buildsHyMt2PromptAndExportsBothTranscriptTexts() {
        assertEquals(
            "Translate the following text into English. " +
                "Note that you should **only output the translated result " +
                "without any additional explanation**:\n\nBonjour",
            hyMt2Prompt("en", "Bonjour"),
        )
        val segment = TranscriptSegment(
            id = "segment-1",
            languageTag = "fr",
            text = "Bonjour",
            startedAtMillis = 10,
            endedAtMillis = 20,
            translationText = "Hello",
            translationLanguageTag = "en",
        )
        assertEquals("Bonjour\n\nEnglish: Hello", segment.exportText())
        assertEquals("Bonjour", segment.copy(translationText = null).exportText())
    }

    @Test
    fun exportsSpeakerLabelsWithTheirTranscriptText() {
        val segment = TranscriptSegment(
            id = "speaker-segment",
            languageTag = "fr",
            text = "Bonjour",
            startedAtMillis = 10,
            endedAtMillis = 20,
            speakerId = "session-speaker-2",
        )

        assertEquals("Speaker 2: Bonjour", segment.exportText())
    }

    @Test
    fun exportsConversationInChronologicalOrderWithAvailableTranslations() {
        val newest = TranscriptSegment(
            id = "newest",
            languageTag = "en",
            text = "Good morning",
            startedAtMillis = 20,
            endedAtMillis = 30,
        )
        val oldest = TranscriptSegment(
            id = "oldest",
            languageTag = "fr",
            text = "Bonjour",
            startedAtMillis = 10,
            endedAtMillis = 20,
            translationText = "Hello",
            translationLanguageTag = "en",
        )

        assertEquals(
            "Bonjour\n\nEnglish: Hello\n\nGood morning",
            exportConversationText(listOf(newest, oldest)),
        )
    }
}
