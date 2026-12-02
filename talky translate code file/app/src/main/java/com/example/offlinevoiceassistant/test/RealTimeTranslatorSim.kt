package com.example.offlinevoiceassistant.test

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.data.*

import android.util.Log
import com.example.offlinevoiceassistant.audio.AudioCaptureManager
import com.example.offlinevoiceassistant.pipeline.TranslationTestManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter

private const val TAG = "RealTimeTranslatorSim"

/**
 * 🏁 REAL-TIME Translator Simulation
 * Connects live audio capture to the test pipeline.
 */
fun CoroutineScope.runRealTimeTranslatorSimulation(
    audioCapture: AudioCaptureManager,
    translator: TranslationTestManager,
    sourceLang: String = "English",
    targetLang: String = "Telugu"
) = launch {

    Log.i(TAG, "🏁 Starting REAL-TIME Translator Simulation ($sourceLang -> $targetLang)...")

    // 🚀 PRODUCTION-LEVEL PIPELINE: Decouple stages with parallel workers
    val audioChannel = kotlinx.coroutines.channels.Channel<AudioEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    val textChannel = kotlinx.coroutines.channels.Channel<String>(kotlinx.coroutines.channels.Channel.UNLIMITED)

    try {
        // 1️⃣ Worker: Audio Producer (Runs on a background thread)
        launch(Dispatchers.IO) {
            audioCapture.prepare()
            audioCapture.startCapture() 
            // audioCapture.getAudioStream() removed as part of pipeline update
        }

        // 2️⃣ Worker: Whisper STT (Parallel heavy lifting)
        launch(Dispatchers.Default) {
            val whisperLang = when(sourceLang.lowercase()) {
                "english" -> "en"
                "telugu" -> "te"
                "hindi" -> "hi"
                else -> "en"
            }
            
            for (event in audioChannel) {
                // withContext(Dispatchers.Default) is already handled by launch
                val transcription = translator.whisper.transcribe(event.samples, whisperLang)
                val text = transcription.text
                if (text.isNotBlank()) {
                    Log.d(TAG, "🎙 STT Output: $text (final=${event.isFinal})")
                    textChannel.send(text)
                }
            }
        }

        // 3️⃣ Worker: Translation + TTS (Streaming Output)
        launch(Dispatchers.Default) {
            for (text in textChannel) {
                val translated = translator.testTranslation(sourceLang, targetLang, text)
                if (translated.isNotBlank()) {
                    Log.d(TAG, "🌍 Translated: $translated")
                    
                    // We use the underlying tts.speak with QUEUE_ADD for continuous playback
                    translator.tts.speak(translated, targetLang, android.speech.tts.TextToSpeech.QUEUE_ADD)
                }
            }
        }

    } catch (e: Exception) {
        Log.e(TAG, "Simulation failed", e)
    } finally {
        Log.i(TAG, "✅ Real-Time Translator Simulation Loop Finished")
    }
}


