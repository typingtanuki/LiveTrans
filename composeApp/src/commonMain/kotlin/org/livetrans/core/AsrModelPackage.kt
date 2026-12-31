package org.livetrans.core

data class AsrModelPackage(
    val id: String,
    val displayName: String,
    val languageTags: List<String>,
) {
    val assetName: String = "$id.tzf.gz"
    val languageChoices: List<String>
        get() {
            val names = when (id) {
                "ku" -> listOf("Kurdish (Kurmanji)", "Kurdish (Sorani)")
                "uz" -> listOf("Uzbek (Latin)", "Uzbek (Cyrillic)")
                else -> displayName.split(", ")
            }
            require(names.size == languageTags.size) { "Language names must match model language tags" }
            return names.mapIndexed { index, name ->
                val alternatives = names.filterIndexed { otherIndex, _ -> index != otherIndex }
                if (alternatives.isEmpty()) name else "$name (also ${alternatives.joinToString(", ")})"
            }
        }
}

/** Model package names and codes match the upstream tinyasr model directory at the pinned source revision. */
val ASR_MODEL_CATALOG = listOf(
    AsrModelPackage("am", "Amharic", listOf("am")),
    AsrModelPackage("ar", "Arabic", listOf("ar")),
    AsrModelPackage("be", "Belarusian", listOf("be")),
    AsrModelPackage(
        "bg-sr-hr-bs-sl-mk",
        "Bulgarian, Serbian, Croatian, Bosnian, Slovenian, Macedonian",
        listOf("bg", "sr", "hr", "bs", "sl", "mk"),
    ),
    AsrModelPackage("bn", "Bengali", listOf("bn")),
    AsrModelPackage("el", "Greek", listOf("el")),
    AsrModelPackage("en-es-it-pt", "English, Spanish, Italian, Portuguese", listOf("en", "es", "it", "pt")),
    AsrModelPackage("en-fa", "English, Persian", listOf("en", "fa")),
    AsrModelPackage("en-km", "English, Khmer", listOf("en", "km")),
    AsrModelPackage("en-ru-uk", "English, Russian, Ukrainian", listOf("en", "ru", "uk")),
    AsrModelPackage("fr-de", "French, German", listOf("fr", "de")),
    AsrModelPackage(
        "gu-bn-pa-si-or-as",
        "Gujarati, Bengali, Punjabi, Sinhala, Odia, Assamese",
        listOf("gu", "bn", "pa", "si", "or", "as"),
    ),
    AsrModelPackage("he", "Hebrew", listOf("he")),
    AsrModelPackage("hi-mr-ur", "Hindi, Marathi, Urdu", listOf("hi", "mr", "ur")),
    AsrModelPackage("hu-fi-et", "Hungarian, Finnish, Estonian", listOf("hu", "fi", "et")),
    AsrModelPackage("id-ms", "Indonesian, Malay", listOf("id", "ms")),
    AsrModelPackage("ja", "Japanese", listOf("ja")),
    AsrModelPackage("ka-hy", "Georgian, Armenian", listOf("ka", "hy")),
    AsrModelPackage("kk-ky", "Kazakh, Kyrgyz", listOf("kk", "ky")),
    AsrModelPackage("ko", "Korean", listOf("ko")),
    AsrModelPackage("ku", "Kurdish", listOf("ku-Kurmanji", "ku-Sorani")),
    AsrModelPackage("lt-lv", "Lithuanian, Latvian", listOf("lt", "lv")),
    AsrModelPackage("mn", "Mongolian", listOf("mn")),
    AsrModelPackage("my", "Burmese", listOf("my")),
    AsrModelPackage(
        "nl-sv-no-da-is-af",
        "Dutch, Swedish, Norwegian, Danish, Icelandic, Afrikaans",
        listOf("nl", "sv", "no", "da", "is", "af"),
    ),
    AsrModelPackage("pl-cs-sk", "Polish, Czech, Slovak", listOf("pl", "cs", "sk")),
    AsrModelPackage("ro-sq", "Romanian, Albanian", listOf("ro", "sq")),
    AsrModelPackage("ta-te-kn-ml", "Tamil, Telugu, Kannada, Malayalam", listOf("ta", "te", "kn", "ml")),
    AsrModelPackage("tg", "Tajik", listOf("tg")),
    AsrModelPackage("th-lo", "Thai, Lao", listOf("th", "lo")),
    AsrModelPackage("tk", "Turkmen", listOf("tk")),
    AsrModelPackage("tr-az", "Turkish, Azerbaijani", listOf("tr", "az")),
    AsrModelPackage("tt-ba", "Tatar, Bashkir", listOf("tt", "ba")),
    AsrModelPackage("uz", "Uzbek", listOf("uz-Latn", "uz-Cyrl")),
    AsrModelPackage("vi", "Vietnamese", listOf("vi")),
    AsrModelPackage("yue", "Cantonese", listOf("yue")),
    AsrModelPackage("zh", "Chinese", listOf("zh")),
)
