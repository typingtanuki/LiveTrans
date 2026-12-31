package org.livetrans.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModelCatalogTest {
    @Test
    fun catalogHasUniquePackagesAndOnlyNonemptyLanguageTags() {
        assertEquals(ASR_MODEL_CATALOG.size, ASR_MODEL_CATALOG.map(AsrModelPackage::id).toSet().size)
        assertTrue(ASR_MODEL_CATALOG.all { it.languageTags.isNotEmpty() && it.languageTags.none(String::isBlank) })
        assertTrue(ASR_MODEL_CATALOG.all { it.assetName == "${it.id}.tzf.gz" })
        assertTrue(ASR_MODEL_CATALOG.any { "en" in it.languageTags })
        assertTrue(ASR_MODEL_CATALOG.any { "uk" in it.languageTags })
        assertFalse(ASR_MODEL_CATALOG.any { it.id == "silero_vad" || it.id == "tinylid" })
    }
}
