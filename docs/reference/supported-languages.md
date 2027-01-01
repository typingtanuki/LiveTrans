---

id: "supported-languages"
title: "Supported speech and translation languages"
revision: 3
trailingNewlines: 0
description: "Lists the current app-level ASR and Hy-MT2 language intersection."
quadrant: reference
---

# Supported speech and translation languages

This reference describes the language entries bundled in LiveTrans. It is based on the app's `ASR_MODEL_CATALOG` and `TRANSLATION_TARGET_LANGUAGES`, not the full upstream tinyasr or Hy-MT2 catalogues. Settings remains the live source of download and installed status.

## Speech recognition and automatic detection

The app can transcribe the languages below when a supporting ASR model package is installed. Automatic language detection considers installed language tags only. Some languages share one model package; Settings lists each language separately, while downloading an entry installs its supporting package.

| Spoken language | Model language tag |
| --- | --- |
| Afrikaans | `af` |
| Albanian | `sq` |
| Amharic | `am` |
| Arabic | `ar` |
| Armenian | `hy` |
| Assamese | `as` |
| Azerbaijani | `az` |
| Bashkir | `ba` |
| Belarusian | `be` |
| Bengali | `bn` |
| Bosnian | `bs` |
| Bulgarian | `bg` |
| Burmese | `my` |
| Cantonese | `yue` |
| Chinese | `zh` |
| Croatian | `hr` |
| Czech | `cs` |
| Danish | `da` |
| Dutch | `nl` |
| English | `en` |
| Estonian | `et` |
| Finnish | `fi` |
| French | `fr` |
| Georgian | `ka` |
| German | `de` |
| Greek | `el` |
| Gujarati | `gu` |
| Hebrew | `he` |
| Hindi | `hi` |
| Hungarian | `hu` |
| Icelandic | `is` |
| Indonesian | `id` |
| Italian | `it` |
| Japanese | `ja` |
| Kannada | `kn` |
| Kazakh | `kk` |
| Khmer | `km` |
| Korean | `ko` |
| Kurdish (Kurmanji) | `ku-Kurmanji` |
| Kurdish (Sorani) | `ku-Sorani` |
| Kyrgyz | `ky` |
| Lao | `lo` |
| Latvian | `lv` |
| Lithuanian | `lt` |
| Macedonian | `mk` |
| Malay | `ms` |
| Malayalam | `ml` |
| Marathi | `mr` |
| Mongolian | `mn` |
| Norwegian | `no` |
| Odia | `or` |
| Persian | `fa` |
| Polish | `pl` |
| Portuguese | `pt` |
| Punjabi | `pa` |
| Romanian | `ro` |
| Russian | `ru` |
| Serbian | `sr` |
| Sinhala | `si` |
| Slovak | `sk` |
| Slovenian | `sl` |
| Spanish | `es` |
| Swedish | `sv` |
| Tajik | `tg` |
| Tamil | `ta` |
| Tatar | `tt` |
| Telugu | `te` |
| Thai | `th` |
| Turkish | `tr` |
| Turkmen | `tk` |
| Ukrainian | `uk` |
| Urdu | `ur` |
| Uzbek (Cyrillic) | `uz-Cyrl` |
| Uzbek (Latin) | `uz-Latn` |
| Vietnamese | `vi` |

## Translation source and target languages

Translation is optional. Select a target in Settings and download the separate Hy-MT2 1.8B model. The app currently enables translation only for the ASR languages below, which are the intersection of its installed-language catalogue and the Hy-MT2 language-code set:

Arabic, Bengali, Burmese, Chinese, Czech, Dutch, English, French, German, Gujarati, Hebrew, Hindi, Indonesian, Italian, Japanese, Kazakh, Khmer, Korean, Malay, Marathi, Mongolian, Persian, Polish, Portuguese, Russian, Spanish, Tamil, Telugu, Thai, Turkish, Ukrainian, Urdu, and Vietnamese.

The app accepts a translation when both the detected source and selected target are in this set and differ. Same-language segments and unsupported source languages are left untranslated. This list describes app availability, not a benchmark of translation quality.
