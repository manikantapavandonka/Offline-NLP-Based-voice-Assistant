package com.example.offlinevoiceassistant.test

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.data.*

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.random.Random
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

@Singleton
class FakeAudioCapture @Inject constructor(
    @ApplicationContext private val context: android.content.Context
) {
    private val _audioChunks = MutableSharedFlow<AudioEvent>(replay = 0, extraBufferCapacity = 16)
    fun getAudioStream() = _audioChunks.asSharedFlow()

    /**
     * Starts a simulation using real PCM samples from assets for authentic STT testing.
     * Falls back to high-quality synthetic structure if file is missing.
     */
    fun startSimulation(scope: CoroutineScope, assetName: String = "test_speech.pcm") {
        scope.launch(Dispatchers.Default) {
            val audioData = loadPcmFromAssets(assetName) ?: generateSyntheticWaveform()
            
            val chunkSize = 6400 // 400ms @ 16kHz (Standard Pipeline Chunk)
            var index = 0

            while (isActive && index < audioData.size) {
                val end = (index + chunkSize).coerceAtMost(audioData.size)
                val chunk = audioData.copyOfRange(index, end)
                val isFinal = end == audioData.size

                _audioChunks.emit(AudioEvent(chunk, isFinal))
                
                index = end
                // Simulate real-time 400ms pace
                delay(400) 
            }
        }
    }

    private fun loadPcmFromAssets(fileName: String): ShortArray? {
        return try {
            context.assets.open(fileName).use { input ->
                val bytes = input.readBytes()
                val shorts = ShortArray(bytes.size / 2)
                java.nio.ByteBuffer.wrap(bytes)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                    .get(shorts)
                shorts
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun generateSyntheticWaveform(): ShortArray {
        // Generate 3 seconds of "structured" data (simplified sine variation)
        // This is better than random noise as it has a pattern whisper might not totally ignore
        val sampleRate = 16000
        val seconds = 3
        return ShortArray(sampleRate * seconds) { i ->
            (kotlin.math.sin(i * 0.1) * 2000).toInt().toShort()
        }
    }
}

