package com.example.offlinevoiceassistant.test

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.data.*

import android.util.Log
import com.example.offlinevoiceassistant.pipeline.TranslationTestManager
import kotlinx.coroutines.*

private const val TAG = "LiveTranslatorSim"

/**
 * 🏁 LIVE TRANSLATOR Simulation
 * Tests the Translation -> TTS pipeline using mock STT text.
 */
fun CoroutineScope.runTranslatorSimulation(manager: TranslationTestManager) = launch {
    Log.i(TAG, "🏁 Starting LIVE TRANSLATOR Simulation...")

    // 1️⃣ Fake sentences (simulate successful STT results)
    val fakeSentences = listOf(
        "Hello, how are you?",
        "I am going to the market.",
        "This place looks beautiful.",
        "Can you help me with this?",
        "What is the time now?"
    )

    // 2️⃣ Simulate STT -> Translation -> TTS
    for (sentence in fakeSentences) {
        Log.d(TAG, "🔊 Simulating speech input: $sentence")

        // 2a. Mock STT result
        val sttOutput = sentence
        Log.d(TAG, "🎙 STT Mock Output: $sttOutput")

        // 2b. Translate (English -> Telugu example)
        // Note: Using "English" and "Telugu" as expected by TranslationTestManager mapping
        val translated = manager.testTranslation("English", "Telugu", sttOutput)
        Log.d(TAG, "🌐 Translated: $translated")

        // 2c. TTS output
        manager.testTTS(translated, "Telugu")

        // Simulate delay between user speech (Wait for TTS to likely finish)
        delay(4000) 
    }

    Log.i(TAG, "✅ LIVE TRANSLATOR Simulation Complete")
}


