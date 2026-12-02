package com.example.offlinevoiceassistant.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import javax.inject.Inject

private const val TAG = "LiveTranslatorVM"

@OptIn(FlowPreview::class)
@HiltViewModel
class LiveTranslatorViewModel @Inject constructor(
    private val modelManager: ModelManager,
    private val backend: TranslationBackend,
    private val audioCapture: AudioCaptureManager,
    private val tts: TTSManager
) : ViewModel() {

    val sttText: StateFlow<String> = backend.transcript
    val translatedText: StateFlow<String> = backend.translation

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    // Map BackendStatus to a simulated SessionState for UI compatibility
    val sessionState: StateFlow<SessionState> = backend.status.map { status ->
        when (status) {
            BackendStatus.RUNNING -> SessionState.Listening
            BackendStatus.IDLE -> SessionState.Idle
            BackendStatus.ERROR -> SessionState.Stopped
            else -> SessionState.Idle
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionState.Idle)

    val waveformAmplitude: StateFlow<Float> = backend.waveformAmplitude
    val isTtsSpeaking: StateFlow<Boolean> = tts.isSpeaking
    val isClipping: StateFlow<Boolean> = backend.isClipping
    
    val backendStatus: StateFlow<BackendStatus> = backend.status

    val isStartEnabled: StateFlow<Boolean> = modelManager.status
        .map { it == ModelStatus.READY }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val modelStatus: StateFlow<ModelStatus> = modelManager.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ModelStatus.MISSING)

    fun prepareAndStartSession(sourceLang: String = "English", targetLang: String = "Telugu") {
        if (_isRecording.value) return
        
        viewModelScope.launch {
            _isRecording.value = true
            
            // 🛠️ Ensure engine is ready
            if (modelManager.status.value != ModelStatus.READY) {
                val healthy = modelManager.verifyModelHealth()
                if (!healthy) {
                    _isRecording.value = false
                    return@launch
                }
            }

            Log.i(TAG, "🚀 STARTING HARDENED BACKEND SESSION")
            backend.startSession(sourceLang, targetLang, isTwoWay = true)
        }
    }

    fun stopSession() {
        Log.d(TAG, "Stopping session via backend")
        _isRecording.value = false
        viewModelScope.launch {
            backend.stopSession()
        }
    }

    fun resetPipeline() {
        viewModelScope.launch {
            backend.restartSession()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSession()
    }
}



