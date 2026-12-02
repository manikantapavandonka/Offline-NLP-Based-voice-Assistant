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
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LiveTranslatorSimulator"

/**
 * 🏁 LiveTranslatorSimulator
 * Orchestrates a full simulation of the translation pipeline:
 * Input (Real Mic or Fake) -> STT (Whisper) -> Translation (MLKit) -> TTS (Speaker)
 */
@Singleton
class LiveTranslatorSimulator @Inject constructor(
    private val audioCapture: AudioCaptureManager,
    private val fakeCapture: FakeAudioCapture,
    private val whisper: WhisperEngine,
    private val translator: TranslatorEngine,
    private val tts: TTSManager
) {

    private var simulationJob: Job? = null

    /**
     * Starts the simulation.
     * @param scope The CoroutineScope to run the simulation in.
     * @param useMic If true, uses the real Microphone; if false, uses FakeAudioCapture.
     */
    fun startSimulation(scope: CoroutineScope, useMic: Boolean = false) {
        simulationJob = scope.launch(Dispatchers.Default) {
            Log.i(TAG, "🏁 Starting simulation (useMic=$useMic)...")



            try {
                if (useMic) {
                    audioCapture.prepare()
                    audioCapture.startCapture()
                } else {
                    fakeCapture.startSimulation(this)
                }

                // 🚀 PARALLEL PIPELINE: Connecting components with Channels for zero-lag
                val sttChannel = kotlinx.coroutines.channels.Channel<AudioEvent>(20)
                val transChannel = kotlinx.coroutines.channels.Channel<String>(10)

                // Worker 1: STT
                launch(Dispatchers.Default) {
                    for (event in sttChannel) {
                        val transcription = whisper.transcribe(event.samples, "en")
                        val text = transcription.text
                        if (text.isNotBlank()) {
                            Log.d(TAG, "🎤 STT Output: $text")
                            transChannel.send(text)
                        }
                    }
                }

                // Worker 2: Translation
                launch(Dispatchers.Default) {
                    for (text in transChannel) {
                        val translated = translator.translate(text, "English", "Telugu")
                        Log.d(TAG, "📝 Translated: $translated")
                        tts.speak(translated, "Telugu", queueMode = android.speech.tts.TextToSpeech.QUEUE_ADD)
                    }
                }

                // MAIN COLLECTION LOOP: Zero blocking
                // audioFlow removed as part of pipeline update

            } catch (e: Exception) {
                Log.e(TAG, "Simulation Error", e)
            } finally {
                Log.i(TAG, "Simulation Job Ended")
            }
        }
    }

    /**
     * Force stops the simulation and releases resources.
     */
    fun stopSimulation() {
        Log.i(TAG, "Stopping simulation...")
        simulationJob?.cancel()
        simulationJob = null
        tts.stopSpeaking()
        audioCapture.stop()
    }

    /**
     * Diagnostic entry point for MainViewModel.
     */
    fun runFullDiagnostics() {
        Log.i(TAG, "Running pipeline diagnostics...")
        // For now, this just logs a heartbeat. We can add actual noise tests later.
    }
}


