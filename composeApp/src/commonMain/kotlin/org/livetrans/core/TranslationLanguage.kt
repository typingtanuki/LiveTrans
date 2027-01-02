package org.livetrans.core

/** A target language supported by Tencent Hy-MT2-1.8B. */
data class TranslationLanguage(val tag: String, val name: String)

private val HY_MT2_LANGUAGE_CODES = setOf(
    "ar", "bn", "bo", "cs", "de", "en", "es", "fa", "fr", "gu", "he", "hi", "id", "it", "ja",
    "kk", "km", "ko", "mn", "mr", "ms", "my", "nl", "pl", "pt", "ru", "ta", "te", "th", "tl",
    "tr", "uk", "ur", "vi", "zh", "ug",
)

/** Target and source languages are limited to Hy-MT2 support and the installed ASR catalog. */
val TRANSLATION_TARGET_LANGUAGES: List<TranslationLanguage> = ASR_MODEL_CATALOG
    .flatMap { model ->
        model.languageTags.zip(model.languageChoices).map { (tag, choice) ->
            TranslationLanguage(tag.substringBefore('-'), choice.substringBefore(" (also "))
        }
    }
    .filter { it.tag in HY_MT2_LANGUAGE_CODES }
    .distinctBy(TranslationLanguage::tag)
    .sortedBy { it.name.lowercase() }

fun shouldTranslate(sourceLanguageTag: String, targetLanguageTag: String): Boolean {
    val sourceCode = sourceLanguageTag.substringBefore('-').lowercase()
    val targetCode = targetLanguageTag.substringBefore('-').lowercase()
    return sourceCode in HY_MT2_LANGUAGE_CODES &&
        targetCode in HY_MT2_LANGUAGE_CODES &&
        sourceCode != targetCode
}

fun hyMt2Prompt(targetLanguageTag: String, text: String): String =
    "Translate the following text into ${translationLanguageName(targetLanguageTag)}. " +
        "Note that you should **only output the translated result without any additional explanation**:\n\n$text"

fun translationLanguageName(languageTag: String): String =
    TRANSLATION_TARGET_LANGUAGES.firstOrNull { it.tag == languageTag.substringBefore('-') }?.name ?: languageTag

fun exportConversationText(segments: List<TranscriptSegment>): String =
    segments.asReversed().joinToString("\n\n") { it.exportText() }

fun TranscriptSegment.exportText(): String = buildString {
    speakerId?.substringAfterLast('-')?.toIntOrNull()?.let { append("Speaker $it: ") }
    append(text)
    translationText?.takeIf(String::isNotBlank)?.let { translation ->
        append("\n\n")
        append(translationLanguageName(translationLanguageTag ?: "Translation"))
        append(": ")
        append(translation)
    }
}
