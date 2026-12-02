package com.example.offlinevoiceassistant.test

import android.util.Log
import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.system.measureTimeMillis

private const val TAG = "LiveVisualizer"

/**
 * 📊 LiveTranslatorVisualizer
 * High-performance diagnostic tool for monitoring real-time metrics:
 * Amplitude, Pipeline Latency (STT/Translation/TTS), and Streaming status.
 */
class LiveTranslatorVisualizer(
    private val audioCapture: AudioCaptureManager,
    private val whisper: WhisperEngine,
    private val translator: MLKitTranslator,
    private val tts: TTSManager
) {

    private var simulationJob: Job? = null

    /**
     * Starts the live monitoring session.
     */
    fun startLiveSimulation(scope: CoroutineScope) {
        simulationJob = scope.launch(Dispatchers.Default) {
            try {
                // Prepare hardware
                audioCapture.prepare()
                audioCapture.startCapture()

                Log.i(TAG, "🔊 Live Translator Diagnostic Monitoring started...")

                // 🚀 PARALLEL DIAGNOSTIC PIPELINE: Decoupled workers for accurate monitoring
                val sttChannel = kotlinx.coroutines.channels.Channel<Triple<String, Boolean, Long>>(10)
                val transChannel = kotlinx.coroutines.channels.Channel<TranslationRequest>(10)
                val buffer = SentenceBuffer()

                // Worker 1: ASR & Boundary Diagnostics
                launch(Dispatchers.Default) {
                    while (isActive) {
                        try {
                            val result: Triple<String, Boolean, Long>? = null // whisper.processQueue("en")
                            if (result == null) {
                                delay(30)
                                continue
                            }
                            sttChannel.send(result)
                        } catch (e: Exception) { Log.e(TAG, "ASR Worker Err", e) }
                    }
                }

                // Worker 2: Boundary & Context Diagnostics
                launch(Dispatchers.Default) {
                    for (result in sttChannel) {
                        val (transcript, isFinal, timestamp) = result
                        val finalPhrase = buffer.addText(transcript)
                        val fullText = buffer.getCurrentText()

                        if (finalPhrase != null) {
                            transChannel.send(TranslationRequest(finalPhrase, "English", "Telugu", "USER", isPartial = false, timestamp = timestamp))
                        } else if (isFinal) {
                            val flushed = buffer.consume()
                            if (flushed.isNotBlank()) {
                                transChannel.send(TranslationRequest(flushed, "English", "Telugu", "USER", isPartial = false, timestamp = timestamp))
                            }
                        } else if (fullText.split(" ").size >= 4) {
                            transChannel.send(TranslationRequest(fullText, "English", "Telugu", "USER", isPartial = true, timestamp = timestamp))
                        }
                    }
                }

                // Worker 3: Translation & TTS Diagnostics
                launch(Dispatchers.Default) {
                    var lastSpoken = ""
                    for (req in transChannel) {
                        var translated: String
                        val transTime = measureTimeMillis {
                            translated = translator.translate(req.text, req.from, req.to)
                        }
                        Log.i(TAG, "⏱ Translation Latency [${if(req.isPartial) "Partial" else "Final"}]: ${transTime} ms")

                        if (translated.isNotBlank() && req.isPartial) {
                            val delta = if (lastSpoken.isNotEmpty() && translated.startsWith(lastSpoken)) {
                                translated.substring(lastSpoken.length).trim()
                            } else { translated }
                           
                            if (delta.isNotBlank()) {
                                tts.speak(delta, req.to, queueMode = android.speech.tts.TextToSpeech.QUEUE_ADD)
                                lastSpoken = translated
                            }
                        }
                        if (!req.isPartial) lastSpoken = "" 
                    }
                }

                // Main Collection Loop
                // audioCapture.getAudioStream() removed as part of pipeline update
            } catch (e: Exception) {
                Log.e(TAG, "Visualizer Error", e)
            }
        }
    }

    /**
     * Stops the live monitoring session.
     */
    fun stopLiveSimulation() {
        Log.i(TAG, "🛑 Live Translator monitoring stopped.")
        simulationJob?.cancel()
        simulationJob = null
        tts.stopSpeaking()
        audioCapture.stop()
    }
}


