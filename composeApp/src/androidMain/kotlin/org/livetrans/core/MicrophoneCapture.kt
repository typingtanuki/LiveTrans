package org.livetrans.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val SAMPLE_RATE_HZ = 16_000
private const val WINDOW_SAMPLES = SAMPLE_RATE_HZ
private const val PCM16_SCALE = 32_768.0f

class MicrophoneCapture(private val context: Context) {
    suspend fun capture(onAudio: suspend (FloatArray) -> Unit) = withContext(Dispatchers.IO) {
        if (
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Microphone permission is not granted")
        }
        val minimumBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minimumBuffer > 0) { "This device does not support 16 kHz mono recording" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimumBuffer, WINDOW_SAMPLES * 2),
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("Microphone could not be initialized")
        }

        val buffer = ShortArray(WINDOW_SAMPLES)
        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                var offset = 0
                while (offset < buffer.size && currentCoroutineContext().isActive) {
                    val count = recorder.read(buffer, offset, buffer.size - offset)
                    check(count > 0) { "Microphone read failed: $count" }
                    offset += count
                }
                if (offset == buffer.size) {
                    onAudio(FloatArray(buffer.size) { index -> buffer[index] / PCM16_SCALE })
                }
            }
        } finally {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
            recorder.release()
        }
    }
}
