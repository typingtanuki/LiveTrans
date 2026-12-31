package org.livetrans.core

import androidx.annotation.Keep

@Keep
class TinyAsrNative {
    external fun nativeCreateLid(lidPath: String, vadPath: String): Long
    external fun nativeCreateAsr(asrPath: String, vadPath: String): Long
    external fun nativeLanguages(handle: Long): String?
    external fun nativeHasSpeech(handle: Long, audio: FloatArray): Boolean
    external fun nativeDetectLanguage(handle: Long, audio: FloatArray, candidates: String): String?
    external fun nativeTranscribe(handle: Long, language: String, audio: FloatArray): String?
    external fun nativeCloseAsr(handle: Long)
    external fun nativeCloseLid(handle: Long)

    companion object {
        init {
            System.loadLibrary("livetrans_native")
        }
    }
}
