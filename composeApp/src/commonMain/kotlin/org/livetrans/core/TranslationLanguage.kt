package org.livetrans.core

/** A target language supported by the app's TranslateGemma 4B mobile model. */
data class TranslationLanguage(val tag: String, val name: String)

private val TRANSLATE_GEMMA_LANGUAGE_CODES = setOf(
    "ar", "bg", "bn", "cs", "da", "de", "el", "en", "es", "et", "fa", "fi", "fr", "gu", "he",
    "hi", "hr", "hu", "id", "is", "it", "ja", "kn", "ko", "lt", "lv", "ml", "mr", "nl", "no",
    "pa", "pl", "pt", "ro", "ru", "sk", "sl", "sr", "sv", "sw", "ta", "te", "th", "tr", "uk",
    "ur", "vi", "zh",
)

/** Targets are limited to languages evaluated by TranslateGemma and offered by the ASR catalog. */
val TRANSLATION_TARGET_LANGUAGES: List<TranslationLanguage> = ASR_MODEL_CATALOG
    .flatMap { model ->
        model.languageTags.zip(model.languageChoices).map { (tag, choice) ->
            TranslationLanguage(tag.substringBefore('-'), choice.substringBefore(" (also "))
        }
    }
    .filter { it.tag in TRANSLATE_GEMMA_LANGUAGE_CODES }
    .distinctBy(TranslationLanguage::tag)
    .sortedBy { it.name.lowercase() }

fun shouldTranslate(sourceLanguageTag: String, targetLanguageTag: String): Boolean {
    val sourceCode = sourceLanguageTag.substringBefore('-').lowercase()
    val targetCode = targetLanguageTag.substringBefore('-').lowercase()
    return sourceCode in TRANSLATE_GEMMA_LANGUAGE_CODES &&
        targetCode in TRANSLATE_GEMMA_LANGUAGE_CODES &&
        sourceCode != targetCode
}

fun translateGemmaPrompt(sourceLanguageTag: String, targetLanguageTag: String, text: String): String =
    "<src>${sourceLanguageTag.substringBefore('-')}</src>" +
        "<dst>${targetLanguageTag.substringBefore('-')}</dst>" +
        "<text>$text</text>"

fun translationLanguageName(languageTag: String): String =
    TRANSLATION_TARGET_LANGUAGES.firstOrNull { it.tag == languageTag.substringBefore('-') }?.name ?: languageTag

fun TranscriptSegment.exportText(): String = buildString {
    append(text)
    translationText?.takeIf(String::isNotBlank)?.let { translation ->
        append("\n\n")
        append(translationLanguageName(translationLanguageTag ?: "Translation"))
        append(": ")
        append(translation)
    }
}
