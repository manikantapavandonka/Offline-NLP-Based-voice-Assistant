package com.example.offlinevoiceassistant.model

import android.content.Context
import android.util.Log
import com.example.offlinevoiceassistant.BuildConfig
import com.example.offlinevoiceassistant.data.PreferencesManager
import com.example.offlinevoiceassistant.translation.MLKitTranslator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import com.example.offlinevoiceassistant.stt.WhisperEngine

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(
        val model: String,
        val progress: Float
    ) : DownloadState()
    object Preparing : DownloadState()
    object Ready : DownloadState()
    data class Error(val message: String) : DownloadState()
}

@Singleton
class MasterDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val whisperDownloader: ModelDownloadManager,
    private val mlkitDownloader: MLKitTranslator,
    private val prefs: PreferencesManager,
    private val whisperEngine: WhisperEngine
) {
    private val TAG = "MasterDownloadManager"
    private val mutex = Mutex()

    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            checkIfModelsReady()
        }
    }

    private suspend fun checkIfModelsReady() {
        val whisperReady = whisperDownloader.isDownloaded(WhisperModelManager.MODEL_NAME)
        val mlkitModels = listOf("Hindi", "Telugu")
        var mlkitReady = true
        for (lang in mlkitModels) {
            if (!mlkitDownloader.isModelDownloaded(lang)) {
                mlkitReady = false
                break
            }
        }

        if (whisperReady && mlkitReady) {
            _state.value = DownloadState.Preparing
            // 🚀 EAGER LOAD TO RAM: Prevent lag when session starts
            if (!whisperEngine.isInitialized()) {
                try {
                    val path = WhisperModelManager.getModelPath(context)
                    val res = whisperEngine.init(path)
                    if (res == 0) {
                        whisperEngine.warmup()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Whisper background load failed", e)
                }
            }
            _state.value = DownloadState.Ready
        } else {
            _state.value = DownloadState.Idle
        }
    }

    suspend fun downloadAllModels(targetLanguages: List<String> = listOf("Hindi", "Telugu")) {
        mutex.withLock {
            if (_state.value is DownloadState.Ready) return

            try {
                // Step 1 -> Whisper
                if (!whisperDownloader.isDownloaded(WhisperModelManager.MODEL_NAME)) {
                    val url = BuildConfig.WHISPER_MODEL_URL
                    
                    val progressJob = CoroutineScope(Dispatchers.Default).launch {
                        whisperDownloader.downloadProgress.collect { p ->
                            // Emit state instantly
                            _state.value = DownloadState.Downloading("Speech Model (Whisper)", p.toFloat())
                        }
                    }

                    whisperDownloader.downloadModel(url)
                    progressJob.cancel()
                    
                    if (!whisperDownloader.isDownloaded(WhisperModelManager.MODEL_NAME)) {
                        throw Exception("Whisper speech model download failed.")
                    }
                }

                // Step 2 -> MLKit Models (Sequential)
                _state.value = DownloadState.Preparing
                
                for (lang in targetLanguages) {
                    if (!mlkitDownloader.isModelDownloaded(lang)) {
                        _state.value = DownloadState.Downloading("Language Model ($lang)", 0f)
                        
                        var success = false
                        var attempts = 0
                        while (attempts < 3 && !success) {
                            attempts++
                            val progressJob = CoroutineScope(Dispatchers.Default).launch {
                                mlkitDownloader.modelDownloadProgress.collect { map ->
                                    val p = map[lang]
                                    if (p != null) {
                                        _state.value = DownloadState.Downloading("Language Model ($lang)", p * 100f)
                                    }
                                }
                            }

                            success = mlkitDownloader.downloadModelsSequentially(listOf(lang))
                            progressJob.cancel()
                            
                            if (!success && attempts < 3) {
                                kotlinx.coroutines.delay(2000)
                            }
                        }

                        if (!success) {
                            throw Exception("Failed to download Translation Model: $lang after 3 attempts")
                        }
                    }
                }

                _state.value = DownloadState.Preparing
                
                // 🚀 FINAL EXTRACTION AND RAM LOAD: Done during download phase!
                if (!whisperEngine.isInitialized()) {
                     // Keep UI in Downloading state to signify it's still extracting/loading to RAM
                     _state.value = DownloadState.Downloading("Extracting & Loading Model to RAM...", 99f)
                     try {
                         val path = WhisperModelManager.getModelPath(context)
                         val res = whisperEngine.init(path)
                         if (res == 0) whisperEngine.warmup()
                     } catch(e: Exception) {
                         Log.e(TAG, "Whisper extract/load failed", e)
                     }
                }
                
                // Final verification
                _state.value = DownloadState.Ready
                
            } catch (e: Exception) {
                Log.e(TAG, "Master Download Orchestration failed: ${e.message}")
                _state.value = DownloadState.Error(e.message ?: "Unknown download failure")
            }
        }
    }

    fun resetState() {
        CoroutineScope(Dispatchers.IO).launch {
            checkIfModelsReady()
        }
    }
}
