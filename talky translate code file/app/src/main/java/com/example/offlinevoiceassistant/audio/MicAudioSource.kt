package com.example.offlinevoiceassistant.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import android.util.Log

import javax.inject.Inject
import javax.inject.Singleton

/**
 * 🎤 MicAudioSource
 * Provides a low-latency stream of raw PCM-16 audio data from the microphone.
 */
@Singleton
class MicAudioSource @Inject constructor() {

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    /**
     * Starts the microphone and emits audio chunks indefinitely until the flow is cancelled.
     * 🚀 Optimized for Ultra-Low Latency: 100ms chunks with precise accumulation.
     */
    @SuppressLint("MissingPermission")
    fun startStream(): Flow<ShortArray> = flow {
        val chunkSize = 1600 // 🚀 Latency Fix: 100ms (1600 samples @ 16kHz)
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, // High-fidelity STT capture
            sampleRate,
            channelConfig,
            audioFormat,
            maxOf(minBufferSize, chunkSize * 4) // 🛡️ Safety: Larger hardware buffer
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            Log.e("MIC_SOURCE", "AudioRecord failed to initialize")
            return@flow
        }

        // readBuffer: Temporary holder for whatever the hardware provides
        val readBuffer = ShortArray(chunkSize)
        // chunkBuffer: Fixed-size container for exact 100ms segments
        val chunkBuffer = ShortArray(chunkSize)
        var accumulated = 0
        
        try {
            recorder.startRecording()
            Log.i("MIC_SOURCE", "Microphone recording started (100ms accumulations)")

            while (currentCoroutineContext().isActive) {
                val read = recorder.read(readBuffer, 0, readBuffer.size)
                
                if (read > 0) {
                    var offset = 0
                    while (offset < read) {
                        val remainingSpace = chunkSize - accumulated
                        val toCopy = minOf(remainingSpace, read - offset)

                        System.arraycopy(readBuffer, offset, chunkBuffer, accumulated, toCopy)

                        accumulated += toCopy
                        offset += toCopy

                        // 📦 Emit only when we have a full 100ms chunk
                        if (accumulated == chunkSize) {
                            emit(chunkBuffer.copyOf())
                            accumulated = 0
                        }
                    }
                } else if (read < 0) {
                    Log.e("MIC_SOURCE", "AudioRecord error: $read")
                    break
                } else {
                    // read == 0: Just wait for next cycle to avoid CPU pegging
                    delay(10)
                }
            }
        } finally {
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
                recorder.release()
            } catch (e: Exception) {
                Log.e("MIC_SOURCE", "Cleanup error", e)
            }
            Log.i("MIC_SOURCE", "Microphone released")
        }
    }
}




