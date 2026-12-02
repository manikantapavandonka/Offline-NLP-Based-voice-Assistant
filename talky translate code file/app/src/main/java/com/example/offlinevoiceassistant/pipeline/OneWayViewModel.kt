package com.example.offlinevoiceassistant.pipeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinevoiceassistant.BuildConfig
import com.example.offlinevoiceassistant.audio.AudioCaptureManager
import com.example.offlinevoiceassistant.model.ModelDownloadManager
import com.example.offlinevoiceassistant.tts.TTSManager
import com.example.offlinevoiceassistant.ui.BackendStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.offlinevoiceassistant.data.SessionRepository
import android.util.Log
import com.example.offlinevoiceassistant.stt.WhisperEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import javax.inject.Inject
import javax.inject.Singleton

data class OneWayState(
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val isReady: Boolean = false,
    val partialTranscribedText: String = "",
    val partialTranslatedText: String = "",
    val transcribedText: String = "",
    val translatedText: String = ""
)

@HiltViewModel
class OneWayViewModel @Inject constructor(
    private val modelDownloadManager: ModelDownloadManager,
    private val backend: TranslationBackend,
    private val sessionRepo: SessionRepository,
    private val whisperEngine: WhisperEngine,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(OneWayState())
    val state: StateFlow<OneWayState> = _state.asStateFlow()

    val sessionState: StateFlow<SessionState> = backend.status.map { status ->
        when (status) {
            BackendStatus.RUNNING -> SessionState.Listening
            BackendStatus.IDLE -> SessionState.Idle
            BackendStatus.ERROR -> SessionState.Stopped
            BackendStatus.LOADING -> SessionState.Starting
            else -> SessionState.Idle
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionState.Idle)

    val amplitude: StateFlow<Float> = backend.amplitude

    private var downloadJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            backend.transcript.collect { text ->
                _state.update { it.copy(
                    partialTranscribedText = if (backend.isPartial.value) text else "", 
                    transcribedText = if (!backend.isPartial.value) text else it.transcribedText
                ) }
            }
        }

        viewModelScope.launch {
            backend.translation.collect { text ->
                _state.update { it.copy(
                    partialTranslatedText = if (backend.isPartial.value) text else "", 
                    translatedText = if (!backend.isPartial.value) text else it.translatedText
                ) }
            }
        }

        viewModelScope.launch {
            backend.errors.collect { error ->
                if (error.isNotBlank()) {
                     Log.e("APP_DEBUG", "ViewModel: Received Backend Error: $error")
                }
            }
        }
    }

    fun ensureModel(modelName: String) {
        if (modelDownloadManager.isDownloaded(modelName)) {
            if (!whisperEngine.isInitialized()) {
                _state.update { it.copy(isDownloading = true, downloadProgress = 99) }
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        val path = com.example.offlinevoiceassistant.model.WhisperModelManager.getModelPath(context)
                        if (whisperEngine.init(path) == 0) {
                            whisperEngine.warmup()
                        }
                    } catch (e: Exception) {
                         Log.e("APP_DEBUG", "Background whisper load failed", e)
                    } finally {
                        _state.update { it.copy(isReady = true, downloadProgress = 100, isDownloading = false) }
                    }
                }
            } else {
                _state.update { it.copy(isReady = true, downloadProgress = 100, isDownloading = false) }
            }
            return
        }
        
        _state.update { it.copy(isDownloading = true) }
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            val progressJob = launch {
                modelDownloadManager.downloadProgress.collect { progress ->
                    val displayProgress = if (progress >= 100) 99 else progress
                    _state.update { it.copy(downloadProgress = displayProgress) }
                }
            }
            
            modelDownloadManager.downloadModel(BuildConfig.WHISPER_MODEL_URL)
            progressJob.cancel()
            
            if (modelDownloadManager.isDownloaded(modelName)) {
                 _state.update { it.copy(downloadProgress = 99) }
                 if (!whisperEngine.isInitialized()) {
                     withContext(Dispatchers.IO) {
                         try {
                             val path = com.example.offlinevoiceassistant.model.WhisperModelManager.getModelPath(context)
                             val res = whisperEngine.init(path)
                             if (res == 0) whisperEngine.warmup()
                         } catch(e: Exception) {
                             Log.e("APP_DEBUG", "Model extraction/loading failed", e)
                         }
                     }
                 }
                 _state.update { it.copy(isReady = true, isDownloading = false, downloadProgress = 100) }
            } else {
                 _state.update { it.copy(isReady = false, isDownloading = false) }
            }
        }
    }

    fun startTranslation(modelName: String, targetLang: String) {
        if (!_state.value.isReady) return
        
        viewModelScope.launch {
            backend.startSession(modelName, targetLang, isTwoWay = false)
        }
    }

    fun stopTranslation() {
        viewModelScope.launch {
            backend.stopSession()
        }
    }

    fun deleteModel(modelName: String) {
        modelDownloadManager.deleteModel(modelName)
        _state.update { it.copy(isReady = false, downloadProgress = 0, isDownloading = false) }
    }

    override fun onCleared() {
        super.onCleared()
        stopTranslation()
    }
}
