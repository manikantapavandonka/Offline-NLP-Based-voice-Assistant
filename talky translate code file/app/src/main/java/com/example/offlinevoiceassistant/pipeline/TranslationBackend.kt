package com.example.offlinevoiceassistant.pipeline

import android.content.Context
import android.util.Log
import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.model.*
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import com.example.offlinevoiceassistant.ui.BackendStatus
import com.example.offlinevoiceassistant.ui.SessionEntry
import com.example.offlinevoiceassistant.ui.SystemHealth

interface TranslationBackend {
    val transcript: StateFlow<String>
    val translation: StateFlow<String>
    val isPartial: StateFlow<Boolean>
    val amplitude: StateFlow<Float>
    val waveformAmplitude: StateFlow<Float>
    val currentWordRange: StateFlow<Pair<Int, Int>?>
    val errors: SharedFlow<String>
    val status: StateFlow<BackendStatus>
    val isSpeaking: StateFlow<Boolean>
    val currentSpeakingSpeaker: StateFlow<String> // SIDE_A, SIDE_B or empty
    val currentSessionEntries: Flow<List<SessionEntry>>
    val health: StateFlow<SystemHealth>
    val latencyMs: StateFlow<Long>
    val isListening: StateFlow<Boolean>
    val isClipping: StateFlow<Boolean>

    suspend fun startSession(source: String, target: String, isTwoWay: Boolean = false)
    suspend fun updateLanguages(source: String, target: String)
    suspend fun stopSession()
    suspend fun restartSession()
    suspend fun processText(text: String, source: String, target: String)
    fun setRoutingMode(mode: com.example.offlinevoiceassistant.audio.AudioMode)

    fun isReady(): Boolean
    fun release()
    fun resetLatestTexts()
    suspend fun clearAllHistory()
    suspend fun preWarm()
    suspend fun translateOneShot(text: String, source: String, target: String): String
}

